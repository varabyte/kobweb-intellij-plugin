package com.varabyte.kobweb.intellij.references.markdown.yaml

import com.intellij.codeInsight.completion.CompletionUtil
import com.intellij.codeInsight.lookup.LookupElementBuilder
import com.intellij.psi.ElementManipulators
import com.intellij.psi.JavaPsiFacade
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementResolveResult
import com.intellij.psi.PsiNamedElement
import com.intellij.psi.PsiPolyVariantReferenceBase
import com.intellij.psi.ResolveResult
import com.intellij.psi.impl.source.resolve.ResolveCache
import com.varabyte.kobweb.intellij.util.kobweb.QualifiedPath
import com.varabyte.kobweb.intellij.util.kobweb.findImportableMembers
import com.varabyte.kobweb.intellij.util.kobweb.layout.kobwebGroup
import com.varabyte.kobweb.intellij.util.kobweb.markdown.MarkdownImport
import com.varabyte.kobweb.intellij.util.kobweb.markdown.yaml.markdownModule
import com.varabyte.kobweb.intellij.util.kobweb.resolve
import com.varabyte.kobweb.intellij.util.kobweb.segmentRanges
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.symbols.KaPackageSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSymbol
import org.jetbrains.kotlin.analysis.api.symbols.markers.KaNamedSymbol
import org.jetbrains.kotlin.idea.base.projectStructure.toKaSourceModuleForProduction
import org.jetbrains.yaml.psi.YAMLFile

/**
 * A reference from one segment of a Markdown import (see [QualifiedPath.segments]) to the packages or declarations it
 * points at.
 *
 * Like in a Kotlin import directive, each segment gets its own reference. For example, in `.components.widgets.Button`,
 * `widgets` points at a package and `Button` at a function (or at each of its overloads).
 *
 * The import must be [element]'s whole value, as we read and edit it through its manipulator.
 */
class MarkdownImportReference(
    element: PsiElement,
    val import: MarkdownImport,
    private val segmentIndex: Int,
) : PsiPolyVariantReferenceBase<PsiElement>(
    element,
    import.path.segmentRanges[segmentIndex].shiftRight(ElementManipulators.getValueTextRange(element).startOffset),
    // Soft, as we handle reporting unresolved imports ourselves
    /* soft = */ true,
) {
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
        val targets = element.analyzeFrontMatterModule {
            import.path.take(segmentIndex + 1).resolve(group).mapNotNull { it.toPsi() }
        }.orEmpty()
        return PsiElementResolveResult.createResults(targets)
    }

    override fun getVariants(): Array<Any> {
        // During completion, `element` lives in a temporary copy of the file, which doesn't belong to any module or
        // project, so look those up through the real file
        val originalElement = CompletionUtil.getOriginalOrSelf(element)
        val group = originalElement.kobwebGroup
        return originalElement.analyzeFrontMatterModule {
            // An import brings in everything with its name (e.g. all overloads of a function), so list each name once
            val candidates = import.path.take(segmentIndex).findImportableMembers(group)
            candidates.distinctBy { it.importName }.map { candidate ->
                val target = candidate.toPsi()
                val name = candidate.importName
                if (target is PsiNamedElement && target.name == name) {
                    LookupElementBuilder.createWithIcon(target)
                } else {
                    LookupElementBuilder.create(name)
                }
            }
        }.orEmpty().toTypedArray()
    }
}

/**
 * Runs [block] for the module of the Markdown file whose front matter this element is in, or returns null if there is
 * no such module.
 */
private fun <R> PsiElement.analyzeFrontMatterModule(block: KaSession.() -> R): R? {
    val module = (containingFile as? YAMLFile)?.markdownModule?.toKaSourceModuleForProduction() ?: return null
    return analyze(module, block)
}

private val KaSymbol.importName: String
    get() = when (this) {
        is KaPackageSymbol -> fqName.shortName().asString()
        is KaNamedSymbol -> name.asString()
        else -> ""
    }

context(kaSession: KaSession)
private fun KaSymbol.toPsi(): PsiElement? {
    if (this !is KaPackageSymbol) return psi
    return psi ?: JavaPsiFacade.getInstance(kaSession.useSiteModule.project).findPackage(fqName.asString())
}
