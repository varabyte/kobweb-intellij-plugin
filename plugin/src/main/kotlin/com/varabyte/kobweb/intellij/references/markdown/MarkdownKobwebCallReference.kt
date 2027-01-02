package com.varabyte.kobweb.intellij.references.markdown

import com.intellij.openapi.module.ModuleUtilCore
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementResolveResult
import com.intellij.psi.PsiPolyVariantReferenceBase
import com.intellij.psi.ResolveResult
import com.intellij.psi.impl.source.resolve.ResolveCache
import com.intellij.psi.impl.source.tree.LeafPsiElement
import com.intellij.psi.util.parentOfType
import com.intellij.util.IncorrectOperationException
import com.varabyte.kobweb.intellij.util.compose.COMPOSABLE_CLASS_ID
import com.varabyte.kobweb.intellij.util.kobweb.createMemberLookupElements
import com.varabyte.kobweb.intellij.util.kobweb.layout.kobwebGroup
import com.varabyte.kobweb.intellij.util.kobweb.markdown.MarkdownKobwebCallOccurrence
import com.varabyte.kobweb.intellij.util.kobweb.markdown.createShortNameLookupElements
import com.varabyte.kobweb.intellij.util.kobweb.markdown.findKobwebCallOccurrences
import com.varabyte.kobweb.intellij.util.kobweb.markdown.findMarkdownImports
import com.varabyte.kobweb.intellij.util.kobweb.markdown.qualifyWith
import com.varabyte.kobweb.intellij.util.kobweb.markdown.segmentRanges
import com.varabyte.kobweb.intellij.util.kobweb.resolve
import org.intellij.plugins.markdown.lang.psi.impl.MarkdownParagraph
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.symbols.KaClassSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaNamedFunctionSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaPackageSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSymbol
import org.jetbrains.kotlin.idea.base.projectStructure.toKaSourceModuleForProduction

/**
 * A reference from one segment of a Kobweb call's name to the packages or declarations it points at.
 *
 * Like in a Kotlin import directive, each segment gets its own reference. For example, in `.components.widgets.Button`,
 * `widgets` points at a package and `Button` at a function (or at each of its overloads).
 */
class MarkdownKobwebCallReference(
    paragraph: MarkdownParagraph,
    val occurrence: MarkdownKobwebCallOccurrence,
    private val segmentIndex: Int,
) : PsiPolyVariantReferenceBase<MarkdownParagraph>(
    paragraph,
    occurrence.segmentRanges[segmentIndex],
    // Soft, as we handle reporting unresolved calls ourselves
    /* soft = */ true,
) {
    companion object {
        /** Returns the reference at [offset] in the file, if [element] is part of a Kobweb call there. */
        fun findAt(element: PsiElement, offset: Int): MarkdownKobwebCallReference? {
            val paragraph = element.parentOfType<MarkdownParagraph>(withSelf = true) ?: return null
            val offsetInParagraph = offset - paragraph.textRange.startOffset
            for (occurrence in paragraph.findKobwebCallOccurrences()) {
                val segmentIndex = occurrence.segmentRanges.indexOfFirst { it.containsOffset(offsetInParagraph) }
                if (segmentIndex >= 0) return MarkdownKobwebCallReference(paragraph, occurrence, segmentIndex)
            }
            return null
        }
    }

    override fun multiResolve(incompleteCode: Boolean): Array<ResolveResult> {
        return ResolveCache.getInstance(element.project).resolveWithCaching(
            this,
            { reference, _ -> reference.doMultiResolve() },
            /* needToPreventRecursion = */ false,
            incompleteCode,
        )
    }

    private fun doMultiResolve(): Array<ResolveResult> {
        val group = element.kobwebGroup
        val module = ModuleUtilCore.findModuleForPsiElement(element)?.toKaSourceModuleForProduction()
            ?: return ResolveResult.EMPTY_ARRAY
        val imports = element.containingFile.findMarkdownImports()
        val targets = analyze(module) {
            occurrence.call.path.take(segmentIndex + 1).qualifyWith(imports, group)?.resolve(group).orEmpty().mapNotNull { it.psi }
        }
        return PsiElementResolveResult.createResults(targets)
    }

    override fun getVariants(): Array<Any> {
        val group = element.kobwebGroup
        val module = ModuleUtilCore.findModuleForPsiElement(element)?.toKaSourceModuleForProduction()
            ?: return emptyArray()
        val imports = element.containingFile.findMarkdownImports()
        val path = occurrence.call.path
        val isShortNamePosition = segmentIndex == 0 && !path.isRelative
        return analyze(module) {
            val shortNameEntries = if (isShortNamePosition) {
                imports.createShortNameLookupElements(group) { it.shouldBeSuggestedInCall() }
            } else {
                emptyList()
            }
            val memberEntries = path.take(segmentIndex).qualifyWith(imports, group)?.createMemberLookupElements(group) {
                // At the start of a name, only imports bring in classes and functions, as suggesting every declaration
                // in the root package would bury them
                it is KaPackageSymbol || (!isShortNamePosition && it.shouldBeSuggestedInCall())
            }.orEmpty()
            (shortNameEntries + memberEntries).distinctBy { it.lookupString }
        }.toTypedArray()
    }

    // Markdown paragraphs have no element manipulator, so edit the leaf holding this segment directly.
    //
    // A segment is a plain identifier, so it normally sits inside a single leaf.
    override fun handleElementRename(newElementName: String): PsiElement {
        if (isAlias()) return element

        val range = rangeInElement.shiftRight(element.textRange.startOffset)
        val leaf = element.containingFile.findElementAt(range.startOffset) as? LeafPsiElement
        if (leaf == null || !leaf.textRange.contains(range)) {
            throw IncorrectOperationException("Can't rename a Kobweb call split across Markdown elements")
        }
        leaf.replaceWithText(range.shiftLeft(leaf.textRange.startOffset).replace(leaf.text, newElementName))
        return element
    }

    private fun isAlias(): Boolean {
        val path = occurrence.call.path
        if (segmentIndex != 0 || path.isRelative) return false
        val segment = path.segments.first()
        return element.containingFile.findMarkdownImports().any { !it.isWildcard && it.alias == segment }
    }
}

/** Whether completion should suggest this declaration in a Kobweb call's name. */
private fun KaSymbol.shouldBeSuggestedInCall(): Boolean = when (this) {
    is KaClassSymbol -> true
    is KaNamedFunctionSymbol -> COMPOSABLE_CLASS_ID in annotations
    else -> false
}
