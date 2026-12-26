package com.varabyte.kobweb.intellij.util.kobweb.route

import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiElement

/**
 * A link whose path may hold a route.
 *
 * Whether it really is one is only known once [findTarget] is called. That can be expensive, so check everything else
 * first.
 *
 * Each language parses its own links into these (e.g. [KotlinRouteCandidate.parse]), and route references and
 * inspections work with links through this, so the same rules apply to them in every language.
 *
 * @property element The element that the link is written in.
 * @property pathRange Where the link's path is in [element], without any query parameters or fragment.
 */
abstract class RouteCandidate protected constructor(
    val element: PsiElement,
    val pathRange: TextRange,
    val path: LinkPath,
) {
    /**
     * Returns what the link is used for, or null if it isn't used as a route.
     *
     * This can be expensive (e.g. subclasses may need to run K2 analysis).
     */
    abstract fun findTarget(): RoutePathTarget?
}
