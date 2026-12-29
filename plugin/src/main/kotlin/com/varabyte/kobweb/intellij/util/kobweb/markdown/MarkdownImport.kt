package com.varabyte.kobweb.intellij.util.kobweb.markdown

import com.intellij.openapi.util.TextRange
import com.varabyte.kobweb.intellij.util.kobweb.QualifiedPath

/**
 * An entry of Kobweb's Markdown `imports`, which Kobweb adds to the page it generates as an import directive.
 *
 * An entry is a fully qualified name or a package followed by `.*` (i.e. a wildcard import). If it is not a wildcard
 * import, the package can optionally be followed by an `as` alias. Entries that start with a period are relative to the
 * project's group.
 *
 * For example, `.components.widgets.Button as Btn` will result in the final page importing
 * `com.example.site.components.widgets.Button as Btn`.
 */
class MarkdownImport(val text: String) {
    private val pathText: String

    /** The name this import is given in the generated page, e.g. `Btn` for `.components.widgets.Button as Btn`. */
    val alias: String?

    init {
        val textParts = text.split(" as ", limit = 2)
        pathText = textParts[0]
        alias = textParts.getOrNull(1)
    }

    /** Whether this imports everything inside a package or class, e.g. `.components.widgets.*`. */
    val isWildcard: Boolean = pathText.endsWith("*")

    /**
     * The package or declaration this imports.
     *
     * For a wildcard import (e.g. `.components.widgets.*`), this is what the `*` is inside of.
     */
    val path: QualifiedPath

    /** The range of each of [path]'s segments within [text]. */
    val segmentRanges: List<TextRange>

    init {
        val qualifiedName = if (isWildcard) pathText.removeSuffix("*").removeSuffix(".") else pathText
        val isRelative = qualifiedName.startsWith('.') || (isWildcard && qualifiedName.isEmpty())

        val start = if (qualifiedName.startsWith('.')) 1 else 0
        val segments = if (start == qualifiedName.length && isWildcard) {
            emptyList()
        } else {
            qualifiedName.substring(start).split('.')
        }
        path = QualifiedPath(segments, isRelative)

        var segmentStart = start
        segmentRanges = segments.map { segment ->
            TextRange.from(segmentStart, segment.length).also { segmentStart += segment.length + 1 }
        }
    }
}
