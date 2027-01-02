package com.varabyte.kobweb.intellij.findUsages.markdown

import com.intellij.openapi.application.QueryExecutorBase
import com.intellij.openapi.module.ModuleManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiNamedElement
import com.intellij.psi.PsiReference
import com.intellij.psi.search.PsiSearchScopeUtil
import com.intellij.psi.search.RequestResultProcessor
import com.intellij.psi.search.UsageSearchContext
import com.intellij.psi.search.searches.ReferencesSearch
import com.intellij.util.Processor
import com.varabyte.kobweb.intellij.references.markdown.MarkdownKobwebCallReference
import com.varabyte.kobweb.intellij.util.kobweb.markdown.MarkdownImport
import com.varabyte.kobweb.intellij.util.kobweb.markdown.readFrontMatter
import com.varabyte.kobweb.intellij.util.kobweb.project.findKobwebProject
import org.intellij.plugins.markdown.lang.MarkdownFileType
import java.util.concurrent.ConcurrentHashMap

/**
 * Finds the Kobweb calls in Markdown pages that refer to a package or declaration, e.g. so that renaming a function
 * also updates `{{{ .components.widgets.Button }}}`.
 *
 * This includes calls through an import alias, e.g. `{{{ Btn }}}` with the import `.components.widgets.Button as Btn`.
 */
// IntelliJ only asks the elements around a word occurrence for references, and Markdown paragraphs don't have any (see
// MarkdownKobwebCallGotoDeclarationHandler), so without this, searches never see Kobweb calls
class MarkdownKobwebCallReferencesSearcher :
    QueryExecutorBase<PsiReference, ReferencesSearch.SearchParameters>(/* requireReadAction = */ true) {
    override fun processQuery(parameters: ReferencesSearch.SearchParameters, consumer: Processor<in PsiReference>) {
        val target = parameters.elementToSearch
        val name = (target as? PsiNamedElement)?.name?.takeIf { it.isNotEmpty() } ?: return
        val scope = PsiSearchScopeUtil.restrictScopeTo(parameters.effectiveSearchScope, MarkdownFileType.INSTANCE)

        val processor = KobwebCallResultProcessor(target, name)
        fun searchWord(word: String) {
            parameters.optimizer.searchWord(
                word,
                scope,
                UsageSearchContext.ANY,
                /* caseSensitive = */ true,
                target,
                processor,
            )
        }

        searchWord(name)
        ModuleManager.getInstance(target.project).modules
            .flatMap { module -> module.findKobwebProject()?.markdown?.imports.orEmpty() }
            .map(::MarkdownImport)
            .findAliasesOf(name)
            .forEach(::searchWord)
    }
}

private class KobwebCallResultProcessor(private val target: PsiElement, private val name: String) :
    RequestResultProcessor(target) {
    private val filesSearchedForAliases = ConcurrentHashMap.newKeySet<PsiFile>()

    override fun processTextOccurrence(
        element: PsiElement,
        offsetInElement: Int,
        consumer: Processor<in PsiReference>,
    ): Boolean {
        val offset = element.textRange.startOffset + offsetInElement
        if (!processReferenceAt(element, offset, consumer)) return false

        val file = element.containingFile
        if (!filesSearchedForAliases.add(file)) return true
        val aliases = file.readFrontMatter()?.imports.orEmpty().map(::MarkdownImport).findAliasesOf(name)
        val text = file.viewProvider.contents
        for (alias in aliases) {
            var aliasOffset = text.indexOf(alias)
            while (aliasOffset >= 0) {
                val aliasElement = file.findElementAt(aliasOffset)
                if (aliasElement != null && !processReferenceAt(aliasElement, aliasOffset, consumer)) return false
                aliasOffset = text.indexOf(alias, aliasOffset + alias.length)
            }
        }
        return true
    }

    /** Passes on the reference to [target] that starts at [offset], if there's one. */
    private fun processReferenceAt(element: PsiElement, offset: Int, consumer: Processor<in PsiReference>): Boolean {
        val reference = MarkdownKobwebCallReference.findAt(element, offset) ?: return true
        // Some callers search plain text, so [offset] can land partway into a name.
        val referenceStart = reference.element.textRange.startOffset + reference.rangeInElement.startOffset
        if (referenceStart != offset) return true
        return !reference.isReferenceTo(target) || consumer.process(reference)
    }
}

private fun List<MarkdownImport>.findAliasesOf(name: String): List<String> =
    filter { !it.isWildcard && it.path.segments.lastOrNull() == name }.mapNotNull { it.alias }.distinct()
