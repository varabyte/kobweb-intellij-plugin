package com.varabyte.kobweb.intellij.util.kobweb.route

/**
 * Something a link leads to that the place it's used in doesn't allow (see [RoutePathTarget.Destination]).
 *
 * @see RouteCandidate.findDisallowedDestination
 */
enum class DisallowedRouteDestination {
    /** A page where only resources are allowed, e.g. `Image("/about")`. */
    PAGE,

    /** A resource where only pages are allowed, e.g. `router.tryRoutingTo("/resume.pdf")`. */
    RESOURCE,
}

/**
 * Returns what this link leads to that the place it's used in doesn't allow, or null if there's no such problem.
 */
fun RouteCandidate.findDisallowedDestination(): DisallowedRouteDestination? {
    val redirects = element.findRouteRedirects()
    val redirectedPath = path.redirectedBy(redirects)
    val leadsToPage = element.findPages().findLedToBy(path, redirects) != null

    // Where only resources are allowed, the browser loads the path from the server, which serves resources without ever
    // routing to pages, so a path that might lead to one is fine, even if it matches a page's route too (e.g. a
    // catch-all)
    val mayBeDisallowedPage = leadsToPage && !element.mightLeadToPublicResource(redirectedPath)
    // Where only pages are allowed, Kobweb's router shows a page if one matches, so only paths that don't lead to a
    // page but do lead to a resource are a problem. Paths with segments that aren't known until runtime might lead to a
    // page, so they aren't checked.
    val mayBeDisallowedResource = !leadsToPage && !path.hasUnknownSegments && (
        // Pages can't live under "/api", which Kobweb reserves for API endpoints
        path.segments.first().text == "api" || element.findPublicResource(redirectedPath) != null
    )
    if (!mayBeDisallowedPage && !mayBeDisallowedResource) return null

    // Checked last, as it's the most expensive check
    val target = findTarget() ?: return null
    return when {
        mayBeDisallowedPage && !target.allowsPages -> DisallowedRouteDestination.PAGE
        mayBeDisallowedResource && !target.allowsResources -> DisallowedRouteDestination.RESOURCE
        else -> null
    }
}
