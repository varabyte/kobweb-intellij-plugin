package com.varabyte.kobweb.intellij.inspections.markdown

import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemHighlightType
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElementVisitor
import com.intellij.psi.util.parentOfType
import com.varabyte.kobweb.intellij.quickfixes.markdown.JoinMarkdownKobwebCallQuickFix
import com.varabyte.kobweb.intellij.util.kobweb.isInWritableKobwebProject
import com.varabyte.kobweb.intellij.util.kobweb.markdown.MarkdownKobwebCallParser
import com.varabyte.kobweb.intellij.util.kobweb.markdown.findKobwebCallOccurrences
import com.varabyte.kobweb.intellij.util.ux.UxGlobals
import org.intellij.plugins.markdown.lang.psi.MarkdownElementVisitor
import org.intellij.plugins.markdown.lang.psi.impl.MarkdownParagraph

/**
 * Reports multi-line Kobweb calls in Markdown that wrap no content and so can be single-line calls.
 */
class RedundantLineBreakInMarkdownKobwebCallInspection : LocalInspectionTool() {
    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        if (!holder.file.isInWritableKobwebProject()) return PsiElementVisitor.EMPTY_VISITOR
        val fileText = holder.file.viewProvider.contents

        return object : MarkdownElementVisitor() {
            override fun visitParagraph(paragraph: MarkdownParagraph) {
                for (occurrence in paragraph.findKobwebCallOccurrences()) {
                    if (!occurrence.call.isMultiline) continue
                    val openingOffset = paragraph.textRange.startOffset + occurrence.openingRange.startOffset
                    val closingRange = MarkdownKobwebCallParser.findEmptyBlockClosing(fileText, openingOffset)
                        ?: continue
                    val closingParagraph = holder.file.findElementAt(closingRange.startOffset)
                        ?.parentOfType<MarkdownParagraph>(withSelf = true)
                        ?: continue
                    holder.registerProblem(
                        closingParagraph,
                        UxGlobals.textBundle.message(
                            "inspection.redundant.line.break.markdown.kobweb.call.display.text",
                        ),
                        ProblemHighlightType.LIKE_UNUSED_SYMBOL,
                        closingRange.shiftLeft(closingParagraph.textRange.startOffset),
                        JoinMarkdownKobwebCallQuickFix(),
                    )
                }
            }
        }
    }
}
