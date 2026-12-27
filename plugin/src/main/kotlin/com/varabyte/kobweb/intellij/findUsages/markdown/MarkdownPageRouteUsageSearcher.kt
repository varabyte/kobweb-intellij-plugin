package com.varabyte.kobweb.intellij.findUsages.markdown

import com.varabyte.kobweb.intellij.findUsages.route.PageRouteUsageSearcher
import org.intellij.plugins.markdown.lang.MarkdownFileType
import org.intellij.plugins.markdown.lang.psi.impl.MarkdownLinkDestination

/**
 * When finding usages of a page, include the links and images in Markdown pages that lead to it, e.g.
 * `[Post](/blog/post)`.
 */
class MarkdownPageRouteUsageSearcher : PageRouteUsageSearcher<MarkdownLinkDestination>(
    MarkdownFileType.INSTANCE,
    MarkdownLinkDestination::class.java,
)
