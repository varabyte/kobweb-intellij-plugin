package com.varabyte.kobweb.intellij.inspections.markdown

import com.intellij.codeInspection.InspectionSuppressor
import com.intellij.codeInspection.SuppressQuickFix
import com.intellij.psi.PsiElement
import com.varabyte.kobweb.intellij.util.kobweb.markdown.MarkdownRouteCandidate
import org.intellij.plugins.markdown.lang.psi.impl.MarkdownLinkDestination

/**
 * Hides the Markdown plugin's "Cannot resolve file" warning on links in Markdown pages that hold a valid route, e.g.
 * `[About](/about)`, which Kobweb can find because it searched special root folders.
 *
 * Instead, we defer to our own plugin code to find those references, and we provide [UnknownMarkdownRouteInspection]
 * for Kobweb-specific warning reporting.
 */
class MarkdownRouteLinkInspectionSuppressor : InspectionSuppressor {
    companion object {
        /** The short name of the Markdown plugin's `MarkdownUnresolvedFileReferenceInspection`. */
        private const val UNRESOLVED_FILE_REFERENCE_TOOL_ID = "MarkdownUnresolvedFileReference"
    }

    override fun isSuppressedFor(element: PsiElement, toolId: String): Boolean {
        if (toolId != UNRESOLVED_FILE_REFERENCE_TOOL_ID) return false
        val destination = element as? MarkdownLinkDestination ?: return false
        return MarkdownRouteCandidate.parse(destination) != null
    }

    override fun getSuppressActions(element: PsiElement?, toolId: String): Array<SuppressQuickFix> =
        SuppressQuickFix.EMPTY_ARRAY
}
