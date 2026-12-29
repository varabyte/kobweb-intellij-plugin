package com.varabyte.kobweb.intellij.findUsages.markdown

import com.intellij.openapi.application.QueryExecutorBase
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiNamedElement
import com.intellij.psi.PsiReference
import com.intellij.psi.search.PsiSearchScopeUtil
import com.intellij.psi.search.RequestResultProcessor
import com.intellij.psi.search.UsageSearchContext
import com.intellij.psi.search.searches.ReferencesSearch
import com.intellij.util.Processor
import com.varabyte.kobweb.intellij.references.markdown.MarkdownKobwebCallReference
import org.intellij.plugins.markdown.lang.MarkdownFileType

/**
 * Finds the Kobweb calls in Markdown pages that refer to a package or declaration, e.g. so that renaming a function
 * also updates `{{{ .components.widgets.Button }}}`.
 */
// IntelliJ only asks the elements around a word occurrence for references, and Markdown paragraphs don't have any (see
// MarkdownKobwebCallGotoDeclarationHandler), so without this, searches never see Kobweb calls
class MarkdownKobwebCallReferencesSearcher :
    QueryExecutorBase<PsiReference, ReferencesSearch.SearchParameters>(/* requireReadAction = */ true) {
    override fun processQuery(parameters: ReferencesSearch.SearchParameters, consumer: Processor<in PsiReference>) {
        val target = parameters.elementToSearch
        val name = (target as? PsiNamedElement)?.name?.takeIf { it.isNotEmpty() } ?: return
        val scope = PsiSearchScopeUtil.restrictScopeTo(parameters.effectiveSearchScope, MarkdownFileType.INSTANCE)
        parameters.optimizer.searchWord(
            name,
            scope,
            UsageSearchContext.ANY,
            /* caseSensitive = */ true,
            target,
            KobwebCallResultProcessor(target),
        )
    }
}

private class KobwebCallResultProcessor(private val target: PsiElement) : RequestResultProcessor(target) {
    override fun processTextOccurrence(
        element: PsiElement,
        offsetInElement: Int,
        consumer: Processor<in PsiReference>,
    ): Boolean {
        val offset = element.textRange.startOffset + offsetInElement
        val reference = MarkdownKobwebCallReference.findAt(element, offset) ?: return true
        return !reference.isReferenceTo(target) || consumer.process(reference)
    }
}
