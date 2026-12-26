package com.varabyte.kobweb.intellij.inspections.markdown

import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElementVisitor
import com.varabyte.kobweb.intellij.inspections.route.UnknownRouteInspection
import com.varabyte.kobweb.intellij.util.kobweb.isInWritableKobwebProject
import com.varabyte.kobweb.intellij.util.kobweb.markdown.MarkdownRouteCandidate
import com.varabyte.kobweb.intellij.util.kobweb.route.RouteDestination
import com.varabyte.kobweb.intellij.util.kobweb.route.findDestination
import com.varabyte.kobweb.intellij.util.ux.UxGlobals
import org.intellij.plugins.markdown.lang.psi.MarkdownElementVisitor
import org.intellij.plugins.markdown.lang.psi.impl.MarkdownLinkDestination

/**
 * Reports links and images in Markdown pages that don't lead to any page or public resource, like
 * [UnknownRouteInspection] does for Kotlin strings.
 */
class UnknownMarkdownRouteInspection : LocalInspectionTool() {
    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        if (!holder.file.isInWritableKobwebProject()) return PsiElementVisitor.EMPTY_VISITOR

        return object : MarkdownElementVisitor() {
            override fun visitLinkDestination(linkDestination: MarkdownLinkDestination) {
                val candidate = MarkdownRouteCandidate.parse(linkDestination) ?: return
                if (candidate.findDestination() != RouteDestination.Nowhere) return
                if (!candidate.findTarget().mustExist) return
                holder.registerProblem(
                    linkDestination,
                    candidate.pathRange,
                    UxGlobals.textBundle.message("inspection.unknown.route.display.text"),
                )
            }
        }
    }
}
