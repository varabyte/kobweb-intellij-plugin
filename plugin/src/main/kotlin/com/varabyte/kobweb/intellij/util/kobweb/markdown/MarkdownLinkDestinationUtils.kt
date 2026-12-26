package com.varabyte.kobweb.intellij.util.kobweb.markdown

import com.intellij.openapi.util.TextRange
import org.intellij.plugins.markdown.lang.psi.impl.MarkdownLinkDestination

/**
 * Where the path is in this link destination, without any angle brackets around it or query parameters and fragment
 * after it.
 *
 * For example, the path of `</blog/Post.md#intro>` is `/blog/Post.md`.
 */
val MarkdownLinkDestination.pathRange: TextRange
    get() {
        val text = text
        val destinationRange = if (text.startsWith('<') && text.endsWith('>')) {
            TextRange(1, text.length - 1)
        } else {
            TextRange.allOf(text)
        }
        val destination = destinationRange.substring(text)
        val pathLength = destination.indexOfAny(charArrayOf('?', '#')).takeIf { it >= 0 } ?: destination.length
        return TextRange.from(destinationRange.startOffset, pathLength)
    }
