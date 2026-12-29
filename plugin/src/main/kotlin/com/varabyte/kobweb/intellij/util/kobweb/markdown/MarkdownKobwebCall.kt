package com.varabyte.kobweb.intellij.util.kobweb.markdown

import com.varabyte.kobweb.intellij.util.kobweb.QualifiedPath

/**
 * A call to a composable function written in Markdown, which Kobweb inserts into the page it generates.
 *
 * A call can take up a whole line (`{{{ .components.widgets.Button }}}`), wrap the Markdown content that follows it, up
 * to a line with the closing delimiters (`{{{ .components.widgets.Card`, then later `}}}`), or sit inside some text
 * (`${.components.widgets.Badge}`).
 *
 * @property path The name of the function being called, without its arguments.
 * @property isMultiline Whether this call wraps the Markdown content that follows it.
 */
class MarkdownKobwebCall(val path: QualifiedPath, val isMultiline: Boolean)
