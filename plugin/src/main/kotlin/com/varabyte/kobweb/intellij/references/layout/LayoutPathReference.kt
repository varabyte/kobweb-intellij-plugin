package com.varabyte.kobweb.intellij.references.layout

import com.intellij.codeInsight.completion.CompletionUtil
import com.intellij.codeInsight.completion.InsertHandler
import com.intellij.codeInsight.completion.InsertionContext
import com.intellij.codeInsight.lookup.LookupElement
import com.intellij.codeInsight.lookup.LookupElementBuilder
import com.intellij.openapi.util.TextRange
import com.intellij.psi.ElementManipulator
import com.intellij.psi.ElementManipulators
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiReferenceBase
import com.varabyte.kobweb.intellij.util.kobweb.PackageShortcuts
import com.varabyte.kobweb.intellij.util.kobweb.layout.LayoutDefinition
import com.varabyte.kobweb.intellij.util.kobweb.layout.findLayout
import com.varabyte.kobweb.intellij.util.kobweb.layout.findLayouts
import com.varabyte.kobweb.intellij.util.kobweb.layout.kobwebGroup
import org.jetbrains.kotlin.asJava.unwrapped
import org.jetbrains.kotlin.idea.KotlinIcons
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.psiUtil.getStrictParentOfType
import org.jetbrains.kotlin.psi.psiUtil.parentsWithSelf

/**
 * The range of the layout's name inside a layout path, i.e. the part of the path after its last period.
 */
private val PsiElement.layoutNameRange: TextRange
    get() {
        val pathRange = ElementManipulators.getValueTextRange(this)
        val path = ElementManipulators.getValueText(this)
        return TextRange(pathRange.startOffset + path.lastIndexOf('.') + 1, pathRange.endOffset)
    }

/**
 * Returns every dot-separated suffix of this path, e.g. ".a.b.C" -> [".a.b.C", "a.b.C", "b.C", "C"].
 */
private fun String.dottedSuffixes(): List<String> {
    return listOf(this) + indices.filter { this[it] == '.' }.map { substring(it + 1) }
}

/**
 * A reference from a layout path to the layout function it points at.
 *
 * For example, `@Layout(".components.layouts.PageLayout")` points at `fun PageLayout` in the
 * `com.example.components.layouts` package (assuming the project's group is "com.example"). Also,
 * `layout: .components.layouts.PageLayout` in Markdown front matter.
 *
 * The path must be [element]'s whole value, as we read and edit it through its [ElementManipulator].
 *
 * Note that the reference itself only covers the layout's name (e.g. `PageLayout`), as that's the only part a rename
 * changes. (Notably, renaming in place edits exactly the range of each reference.) Use [path] for the whole path.
 */
class LayoutPathReference(element: PsiElement) : PsiReferenceBase<PsiElement>(
    element,
    element.layoutNameRange,
    // Soft, as we handle reporting invalid paths ourselves
    /* soft = */ true,
) {
    companion object {
        /**
         * Returns the layout path reference that [element] is part of, e.g. for the leaf under the caret.
         */
        fun findAt(element: PsiElement): LayoutPathReference? {
            return element.parentsWithSelf
                .takeWhile { it !is PsiFile }
                .filter { ElementManipulators.getManipulator(it) != null }
                .firstNotNullOfOrNull { it.references.filterIsInstance<LayoutPathReference>().firstOrNull() }
        }
    }

    init {
        // A missing manipulator usually means the reference was put on the wrong element, e.g. a token inside a string
        // literal instead of the literal itself. Pass the element that holds the whole path, or register an
        // ElementManipulator for its class.
        require(ElementManipulators.getManipulator(element) != null) {
            "The element passed into LayoutPathReference (a ${element.javaClass.name}) does not have an " +
                "ElementManipulator, meaning the caller probably passed in the wrong element."
        }
    }

    /**
     * The whole path, e.g. ".components.layouts.PageLayout".
     */
    val path: String get() = ElementManipulators.getValueText(element)

    /**
     * The range of the whole path within [element] (e.g. without its quotes).
     *
     * This is in contrast to [rangeInElement], which only covers the layout's name.
     */
    val pathRange: TextRange get() = ElementManipulators.getValueTextRange(element)

    /**
     * Returns the layout this path points at, or null if it doesn't point at one.
     *
     * Prefer this over [resolve] to check whether a path is valid, as a library can advertise a layout that we can't
     * find a declaration for (in which case this returns a layout but [resolve] returns null).
     */
    fun resolveLayout(): LayoutDefinition? {
        val fqn = PackageShortcuts(element.kobwebGroup).resolve(path) ?: return null
        return element.findLayout(fqn.asString())
    }

    override fun resolve(): PsiElement? = resolveLayout()?.function

    /**
     * Points this path at [element] (e.g. after a layout is moved to another package), keeping its style: a relative
     * path stays relative, as long as the layout still lives under the project's group.
     */
    override fun bindToElement(element: PsiElement): PsiElement {
        // Refactorings may hand us a light (Java) wrapper around the layout function, so unwrap it
        val layout = element.unwrapped as? KtNamedFunction ?: return this.element
        val layoutFqn = layout.fqName ?: return this.element
        val newPath = if (path.startsWith('.')) {
            PackageShortcuts(this.element.kobwebGroup).relativize(layoutFqn)
        } else {
            layoutFqn.asString()
        }
        return ElementManipulators.handleContentChange(this.element, pathRange, newPath)
    }

    override fun getVariants(): Array<Any> {
        // During completion, `element` lives in a temporary copy of the file (with a dummy identifier inserted at the
        // caret). Map it back to the real file, so we can compare it against PSI from the project (e.g. to exclude the
        // layout we're inside) and look up which Kobweb project it belongs to.
        val originalElement = CompletionUtil.getOriginalOrSelf(element)
        val shortcuts = PackageShortcuts(originalElement.kobwebGroup)
        // A layout can't be its own parent
        val annotatedFunction = originalElement.getStrictParentOfType<KtNamedFunction>()

        return originalElement.findLayouts()
            .filter { layout -> layout.function == null || layout.function != annotatedFunction }
            .map { layout ->
                val path = shortcuts.relativize(FqName(layout.fqn))
                LookupElementBuilder.create(layout.function ?: layout.fqn, path)
                    // Completion only matches against what's typed after the last period (since that's where this
                    // reference starts), so match each part of the path, e.g. typing ".components.lay" matches
                    // "layouts.PageLayout", and typing "PageLa" matches "PageLayout"
                    .withLookupStrings(path.dottedSuffixes() + layout.fqn.dottedSuffixes())
                    .withPresentableText(layout.shortName)
                    .withTailText(" (${layout.fqn.substringBeforeLast('.', "<root>")})", true)
                    .withIcon(KotlinIcons.FUNCTION)
                    .withInsertHandler(ReplaceWholePathInsertHandler)
            }
            .toTypedArray()
    }
}

/**
 * Makes a completed path replace the whole path, rather than just the part after its last period.
 *
 * Completion only replaces the reference's range, which is just the layout's name, so anything typed before it (e.g.
 * the ".components." in ".components.PageLa") would otherwise stay in front of the inserted path.
 */
private object ReplaceWholePathInsertHandler : InsertHandler<LookupElement> {
    override fun handleInsert(context: InsertionContext, item: LookupElement) {
        PsiDocumentManager.getInstance(context.project).commitDocument(context.document)
        val leaf = context.file.findElementAt(context.startOffset) ?: return
        val reference = LayoutPathReference.findAt(leaf) ?: return
        val pathStart = reference.element.textRange.startOffset + reference.pathRange.startOffset
        if (pathStart < context.startOffset) context.document.deleteString(pathStart, context.startOffset)
    }
}
