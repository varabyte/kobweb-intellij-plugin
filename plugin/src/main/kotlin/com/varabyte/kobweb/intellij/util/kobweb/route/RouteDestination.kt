package com.varabyte.kobweb.intellij.util.kobweb.route

import com.intellij.openapi.vfs.VirtualFile
import com.varabyte.kobweb.intellij.util.kobweb.route.LinkPath.UnknownSegmentsStrategy

/**
 * Where a link's path leads on the site, after any redirects.
 *
 * @see RouteCandidate.findDestination
 */
sealed interface RouteDestination {
    /**
     * A page, e.g. `/blog/post` for a page at `pages/blog/Post.kt`.
     *
     * If a public file matches the path too, the page still wins here, as Kobweb's router shows it for links. Where
     * pages aren't allowed (e.g. an image's source), the browser loads the file from the server instead.
     */
    class Page(val page: PageDefinition) : RouteDestination

    /** A public file or folder, e.g. `/images/logo.png` for `resources/public/images/logo.png`. */
    class PublicFile(val file: VirtualFile) : RouteDestination

    /** Somewhere under `/api`, which Kobweb reserves for the backend's API endpoints. */
    data object Api : RouteDestination

    /**
     * Can't be known until runtime, because the path has segments whose values are only known then, and it might or
     * might not lead somewhere depending on them.
     *
     * For example, with a page at `/docs/intro`, `"/$section/intro"` only leads to it if `section` is `"docs"`.
     *
     * Paths that lead somewhere whatever the values are aren't unknown, e.g. `"/posts/$id"` with a page at
     * `/posts/{id}`, and neither are those that can't lead anywhere, e.g. `"/psts/$id"`.
     */
    data object Unknown : RouteDestination

    /** Nothing on the site matches the path. */
    data object Nowhere : RouteDestination
}

/**
 * Returns where this link's path leads on the site.
 *
 * This is where the path would lead if it were used as a route. Whether it really is one (e.g. in `Link("/blog")` but
 * not in `println("/blog")`) is up to [RouteCandidate.findTarget].
 */
fun RouteCandidate.findDestination(): RouteDestination {
    // TODO: Check the path against the API endpoints the project defines (see findApiDefinitions)
    if (path.segments.first().text == "api") return RouteDestination.Api

    val pages = element.findPages()
    val redirects = element.findRouteRedirects()
    pages.findLedToBy(path, redirects)?.let { page -> return RouteDestination.Page(page) }

    if (!path.hasUnknownSegments) {
        val file = element.findPublicResource(path.redirectedBy(redirects)) ?: return RouteDestination.Nowhere
        return RouteDestination.PublicFile(file)
    }

    val mightLeadSomewhere = pages.any { page -> path.leadsTo(page.route, UnknownSegmentsStrategy.MATCH_ANYTHING) } ||
        element.mightLeadToPublicResource(path) ||
        path.mightBeRedirectedBy(redirects)
    return if (mightLeadSomewhere) RouteDestination.Unknown else RouteDestination.Nowhere
}
