package com.varabyte.kobweb.intellij.util.kobweb.markdown

import com.intellij.openapi.util.TextRange
import com.varabyte.kobweb.intellij.util.kobweb.QualifiedPath
import com.varabyte.kobweb.intellij.util.kobweb.segmentRanges

/**
 * A [MarkdownKobwebCall] as it appears in the text given to a [MarkdownKobwebCallParser].
 *
 * @property openingRange Where the call's opening `{{{` or `${` is within the text.
 * @property pathOffset Where the call's path starts within the text.
 */
class MarkdownKobwebCallOccurrence(val call: MarkdownKobwebCall, val openingRange: TextRange, val pathOffset: Int)

/** The range of each of the call's path segments within the text. */
val MarkdownKobwebCallOccurrence.segmentRanges: List<TextRange>
    get() = call.path.segmentRanges.map { it.shiftRight(pathOffset) }

/**
 * Finds the Kobweb calls in some Markdown text, one at a time, in order.
 */
class MarkdownKobwebCallParser(private val text: String) {
    companion object {
        private const val BLOCK_OPENING = "{{{"
        private const val BLOCK_CLOSING = "}}}"
        private const val INLINE_OPENING = $$"${"

        /**
         * Returns whether the multi-line block call whose opening line holds [offset] in [text] wraps anything besides
         * blank lines.
         */
        fun hasBlockContent(text: CharSequence, offset: Int): Boolean {
            val start = text.findFirstNonBlankAfterLine(offset) ?: return false
            return !text.startsWith(BLOCK_CLOSING, start)
        }

        /**
         * Returns where the closing `}}}` is for the multi-line block call whose opening line holds [offset] in [text],
         * if only blank lines come before it.
         */
        fun findEmptyBlockClosing(text: CharSequence, offset: Int): TextRange? {
            val start = text.findFirstNonBlankAfterLine(offset) ?: return null
            return TextRange.from(start, BLOCK_CLOSING.length).takeIf { text.startsWith(BLOCK_CLOSING, start) }
        }

        // Only this first non-blank character matters to a call's content, as it either starts the closing line or the
        // content itself (even if that's a nested call)
        private fun CharSequence.findFirstNonBlankAfterLine(offset: Int): Int? {
            val lineEnd = indexOf('\n', offset).takeIf { it >= 0 } ?: return null
            return (lineEnd + 1..<length).firstOrNull { !this[it].isWhitespace() }
        }
    }

    private var position = 0

    /** Returns the next call after the last one found, or null if there are no more. */
    fun findNext(): MarkdownKobwebCallOccurrence? {
        while (position < text.length) {
            val lineEnd = text.indexOf('\n', position).takeIf { it >= 0 } ?: text.length
            if (position == 0 || text[position - 1] == '\n') {
                val blockCall = findBlockCall(lineEnd)
                if (blockCall != null) {
                    position = lineEnd + 1
                    return blockCall
                }
            }
            findInlineCall(lineEnd)?.let { return it }
            position = lineEnd + 1
        }
        return null
    }

    /** Returns the block call taking up the line that starts at [position], if there is one. */
    private fun findBlockCall(lineEnd: Int): MarkdownKobwebCallOccurrence? {
        var start = position
        while (start < lineEnd && text[start].isWhitespace()) start++
        if (!text.startsWith(BLOCK_OPENING, start)) return null

        val content = text.substring(start + BLOCK_OPENING.length, lineEnd).trimEnd()
        val isSingleLine = content.endsWith(BLOCK_CLOSING)
        val callText = content.removeSuffix(BLOCK_CLOSING)
        val openingRange = TextRange.from(start, BLOCK_OPENING.length)
        val openingEnd = openingRange.endOffset
        val callStart = callText.indexOfFirst { !it.isWhitespace() }
        if (callStart < 0) {
            // If here, the call currently has no name, so just pass in where it would go
            val nameStart = if (openingEnd < lineEnd && text[openingEnd].isWhitespace()) openingEnd + 1 else openingEnd
            return createOccurrence("", openingRange, nameStart, isMultiline = !isSingleLine)
        }
        return createOccurrence(
            callText.substring(callStart),
            openingRange,
            openingEnd + callStart,
            isMultiline = !isSingleLine,
        )
    }

    /** Returns the next inline call before [lineEnd], moving [position] past it. */
    private fun findInlineCall(lineEnd: Int): MarkdownKobwebCallOccurrence? {
        while (true) {
            val dollar = text.indexOf(INLINE_OPENING, position).takeIf { it in 0..<lineEnd } ?: return null
            position = dollar + 1

            if (dollar > 0 && !text[dollar - 1].isWhitespace()) continue
            val callStart = dollar + INLINE_OPENING.length
            val callEnd = text.indexOf('}', callStart).takeIf { it in 0..<lineEnd } ?: return null
            val callText = text.substring(callStart, callEnd)
            if (callText.isNotEmpty() && (callText.first().isWhitespace() || callText.last().isWhitespace())) continue
            if ('{' in callText) continue
            if (text.getOrNull(callEnd + 1) == '}') continue

            position = callEnd + 1
            val openingRange = TextRange.from(dollar, INLINE_OPENING.length)
            return createOccurrence(callText, openingRange, callStart, isMultiline = false)
        }
    }

    private fun createOccurrence(
        callText: String,
        openingRange: TextRange,
        offset: Int,
        isMultiline: Boolean,
    ): MarkdownKobwebCallOccurrence {
        // Like Kobweb, treat everything after the name (e.g. arguments) as code to copy over as is
        val name = callText.takeWhile { it != '(' && it != '{' && it != '<' && !it.isWhitespace() }
        val call = MarkdownKobwebCall(QualifiedPath.parse(name), isMultiline)
        return MarkdownKobwebCallOccurrence(call, openingRange, offset)
    }
}
