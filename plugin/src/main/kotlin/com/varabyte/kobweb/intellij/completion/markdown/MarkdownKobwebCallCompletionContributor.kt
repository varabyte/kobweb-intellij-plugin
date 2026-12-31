package com.varabyte.kobweb.intellij.completion.markdown

import com.intellij.codeInsight.completion.CompletionContributor
import com.intellij.codeInsight.completion.CompletionParameters
import com.intellij.codeInsight.completion.CompletionResultSet
import com.intellij.codeInsight.lookup.LookupElement
import com.varabyte.kobweb.intellij.references.markdown.MarkdownKobwebCallReference

/**
 * Suggests the packages and declarations that each segment of a Kobweb call's name can point at.
 */
class MarkdownKobwebCallCompletionContributor : CompletionContributor() {
    override fun fillCompletionVariants(parameters: CompletionParameters, result: CompletionResultSet) {
        // Not the completion copy, because the Markdown plugin's placeholder ends in a line break, which would cut an
        // inline call like `${Button}` in two
        val file = parameters.originalFile
        val offset = parameters.offset
        // Look before the caret, as at the end of a line, the element at the caret is a line break outside the paragraph
        val element = file.findElementAt(offset - 1) ?: file.findElementAt(offset) ?: return
        val reference = MarkdownKobwebCallReference.findAt(element, offset) ?: return
        val segmentStart = reference.element.textRange.startOffset + reference.rangeInElement.startOffset
        val prefixedResult = result.withPrefixMatcher(file.text.substring(segmentStart, offset))
        // Markdown paragraphs don't host contributed references, so the platform never asks for these variants itself
        reference.variants.filterIsInstance<LookupElement>().forEach(prefixedResult::addElement)
    }
}
