package com.varabyte.kobweb.intellij.util.kobweb.markdown

import com.intellij.openapi.module.ModuleUtilCore
import com.intellij.openapi.util.TextRange
import com.intellij.psi.util.parentOfType
import com.varabyte.kobweb.intellij.util.kobweb.route.LinkPath
import com.varabyte.kobweb.intellij.util.kobweb.route.RouteCandidate
import com.varabyte.kobweb.intellij.util.kobweb.route.RoutePathTarget
import org.intellij.plugins.markdown.lang.psi.impl.MarkdownImage
import org.intellij.plugins.markdown.lang.psi.impl.MarkdownLinkDestination

/**
 * The destination of a link or image in a Markdown page, e.g. the `/about` in `[About](/about)`.
 *
 * Links to Markdown files (e.g. `[Post](/blog/Post.md)`) don't count, as Kobweb replaces them with the route of the
 * page they lead to (see `visit(link)` in Kobweb's `KotlinRenderer`).
 *
 * This class uses the Markdown plugin's PSI, so only code that's loaded with the Markdown plugin may use it.
 */
class MarkdownRouteCandidate private constructor(
    private val destination: MarkdownLinkDestination,
    pathRange: TextRange,
    path: LinkPath,
) : RouteCandidate(destination, pathRange, path) {
    companion object {
        fun parse(destination: MarkdownLinkDestination): MarkdownRouteCandidate? {
            val file = destination.containingFile.virtualFile ?: return null
            val module = ModuleUtilCore.findModuleForFile(file, destination.project) ?: return null
            module.findMarkdownFolderContaining(file) ?: return null

            val range = destination.pathRange
            val pathText = range.substring(destination.text)
            if (pathText.endsWith(".md")) return null
            val path = LinkPath.parse(listOf(LinkPath.Part(pathText, range.startOffset until range.endOffset)))
                ?: return null
            return MarkdownRouteCandidate(destination, range, path)
        }
    }

    override fun findTarget(): RoutePathTarget {
        val isImage = destination.parentOfType<MarkdownImage>() != null
        return RoutePathTarget(
            RoutePathTarget.Type.URL,
            mustExist = true,
            // The browser loads an image from the server, which serves public files without ever routing to pages
            destination = if (isImage) {
                RoutePathTarget.Destination.RESOURCES_ONLY
            } else {
                RoutePathTarget.Destination.PAGES_AND_RESOURCES
            },
        )
    }
}
