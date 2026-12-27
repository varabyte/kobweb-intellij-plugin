package com.varabyte.kobweb.intellij.inspections.route

import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElementVisitor
import com.varabyte.kobweb.intellij.util.kobweb.isInWritableKobwebProject
import com.varabyte.kobweb.intellij.util.kobweb.route.DisallowedRouteDestination
import com.varabyte.kobweb.intellij.util.kobweb.route.KotlinRouteCandidate
import com.varabyte.kobweb.intellij.util.kobweb.route.RoutePathTarget
import com.varabyte.kobweb.intellij.util.kobweb.route.findDisallowedDestination
import com.varabyte.kobweb.intellij.util.kobweb.route.mayHavePathTarget
import com.varabyte.kobweb.intellij.util.ux.UxGlobals
import org.jetbrains.kotlin.psi.KtStringTemplateExpression
import org.jetbrains.kotlin.psi.KtVisitorVoid

/**
 * Reports routes that lead to something they aren't allowed to (see [RoutePathTarget.Destination]), e.g. a page in
 * `Image("/about")`, or a public file in `router.tryRoutingTo("/resume.pdf")`.
 */
class DisallowedRouteDestinationInspection : LocalInspectionTool() {
    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        if (!holder.file.isInWritableKobwebProject()) return KtVisitorVoid.EMPTY_VISITOR

        return object : KtVisitorVoid() {
            override fun visitStringTemplateExpression(expression: KtStringTemplateExpression) {
                super.visitStringTemplateExpression(expression)
                if (!expression.mayHavePathTarget()) return
                val candidate = KotlinRouteCandidate.parse(expression) ?: return
                val messageKey = when (candidate.findDisallowedDestination() ?: return) {
                    DisallowedRouteDestination.PAGE -> "inspection.disallowed.route.destination.page.display.text"
                    DisallowedRouteDestination.RESOURCE ->
                        "inspection.disallowed.route.destination.resource.display.text"
                }
                holder.registerProblem(expression, candidate.pathRange, UxGlobals.textBundle.message(messageKey))
            }
        }
    }
}
