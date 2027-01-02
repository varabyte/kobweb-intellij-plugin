package com.varabyte.kobweb.intellij.util.kobweb.markdown

import com.intellij.openapi.module.ModuleUtilCore
import com.varabyte.kobweb.intellij.util.kobweb.project.findKobwebProject
import org.intellij.plugins.markdown.lang.MarkdownElementTypes
import org.intellij.plugins.markdown.lang.psi.impl.MarkdownParagraph

/**
 * Finds the Kobweb calls in this paragraph, or none if it isn't part of a Markdown page that Kobweb converts or its
 * project turns calls off.
 *
 * @param allowIncomplete See [MarkdownKobwebCallParser].
 */
fun MarkdownParagraph.findKobwebCallOccurrences(
    allowIncomplete: Boolean = false,
): List<MarkdownKobwebCallOccurrence> {
    if (findKobwebProject()?.markdown?.features?.kobwebCall != true) return emptyList()
    val file = containingFile.originalFile.virtualFile ?: return emptyList()
    val module = ModuleUtilCore.findModuleForPsiElement(this) ?: return emptyList()
    if (module.findMarkdownFolderContaining(file) == null) return emptyList()

    // Markdown doesn't parse anything inside a code span, so neither does Kobweb
    val codeSpanRanges = children
        .filter { it.node.elementType == MarkdownElementTypes.CODE_SPAN }
        .map { it.textRangeInParent }
    val parser = MarkdownKobwebCallParser(text, allowIncomplete)
    return generateSequence { parser.findNext() }
        .filter { occurrence -> codeSpanRanges.none { it.contains(occurrence.pathOffset) } }
        .toList()
}
