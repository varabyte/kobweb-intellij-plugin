package com.varabyte.kobweb.intellij.util.kobweb.route

import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.psi.KtStringTemplateExpression

/** A Kotlin string that may hold a route, e.g. the `"/blog"` in `Link("/blog")`. */
class KotlinRouteCandidate private constructor(
    private val stringExpr: KtStringTemplateExpression,
    path: LinkPath,
) : RouteCandidate(stringExpr, stringExpr.linkPathRange(), path) {
    companion object {
        /** Returns the candidate for [stringExpr], or null if its path can't hold a route (see [LinkPath.parse]). */
        fun parse(stringExpr: KtStringTemplateExpression): KotlinRouteCandidate? {
            val path = stringExpr.parseLinkPath() ?: return null
            return KotlinRouteCandidate(stringExpr, path)
        }
    }

    /**
     * Note that this opens its own `analyze` block, as it's called from references and inspections, which are entry
     * points that don't hold a Kotlin analysis session.
     */
    override fun findTarget(): RoutePathTarget? = analyze(stringExpr) { stringExpr.findRoutePathTarget() }
}
