package com.varabyte.kobweb.intellij.quickfixes.markdown

import com.intellij.codeInspection.ProblemDescriptor
import com.intellij.modcommand.ModCommand
import com.intellij.modcommand.ModCommandQuickFix
import com.intellij.openapi.project.Project
import com.varabyte.kobweb.intellij.util.ux.UxGlobals

/**
 * Moves the closing delimiters of a multi-line Kobweb call in Markdown up onto its opening line, turning it into a
 * single-line call.
 *
 * Expects the problem to be registered on the closing delimiters, with only blank lines between them and the opening
 * line.
 */
class JoinMarkdownKobwebCallQuickFix : ModCommandQuickFix() {
    override fun getFamilyName() = UxGlobals.textBundle.message("quickfixes.join_markdown_kobweb_call.name")

    override fun perform(project: Project, descriptor: ProblemDescriptor): ModCommand {
        // Not a PsiUpdateModCommandQuickFix, which only passes on the element and not where the delimiters are in it
        val closingRange = descriptor.textRangeInElement
        return ModCommand.psiUpdate(descriptor.startElement) { element, _ ->
            val document = element.containingFile.viewProvider.document
            val closingStart = element.textRange.startOffset + closingRange.startOffset
            val text = document.charsSequence
            var joinStart = closingStart
            while (joinStart > 0 && text[joinStart - 1].isWhitespace()) joinStart--
            document.replaceString(joinStart, closingStart, " ")
        }
    }
}
