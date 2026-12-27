package com.varabyte.kobweb.intellij.inspections.markdown

import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElementVisitor
import com.varabyte.kobweb.intellij.util.kobweb.isInWritableKobwebProject
import com.varabyte.kobweb.intellij.util.kobweb.markdown.MarkdownRouteCandidate
import com.varabyte.kobweb.intellij.util.kobweb.route.DisallowedRouteDestination
import com.varabyte.kobweb.intellij.util.kobweb.route.findDisallowedDestination
import com.varabyte.kobweb.intellij.util.ux.UxGlobals
import org.intellij.plugins.markdown.lang.psi.MarkdownElementVisitor
import org.intellij.plugins.markdown.lang.psi.impl.MarkdownLinkDestination

/**
 * Reports links in Markdown pages that lead to something they aren't allowed to.
 *
 * For example, a page route in an image link, like `![About](/about)`.
 */
class DisallowedMarkdownRouteDestinationInspection : LocalInspectionTool() {
    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        if (!holder.file.isInWritableKobwebProject()) return PsiElementVisitor.EMPTY_VISITOR

        return object : MarkdownElementVisitor() {
            override fun visitLinkDestination(linkDestination: MarkdownLinkDestination) {
                val candidate = MarkdownRouteCandidate.parse(linkDestination) ?: return
                val messageKey = when (candidate.findDisallowedDestination() ?: return) {
                    DisallowedRouteDestination.PAGE -> "inspection.disallowed.route.destination.page.display.text"
                    DisallowedRouteDestination.RESOURCE ->
                        "inspection.disallowed.route.destination.resource.display.text"
                }
                holder.registerProblem(linkDestination, candidate.pathRange, UxGlobals.textBundle.message(messageKey))
            }
        }
    }
}
