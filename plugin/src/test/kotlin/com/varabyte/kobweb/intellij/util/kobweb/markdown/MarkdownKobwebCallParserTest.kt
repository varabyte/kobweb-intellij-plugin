package com.varabyte.kobweb.intellij.util.kobweb.markdown

import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*
import org.junit.Test

class MarkdownKobwebCallParserTest {
    private fun findOccurrencesIn(text: String): List<MarkdownKobwebCallOccurrence> {
        val parser = MarkdownKobwebCallParser(text)
        return generateSequence { parser.findNext() }.toList()
    }

    private fun findNamesIn(text: String): List<String> {
        return findOccurrencesIn(text).map { occurrence ->
            text.substring(occurrence.pathOffset, occurrence.segmentRanges.last().endOffset)
        }
    }

    @Test
    fun blockCallNameStopsBeforeArguments() {
        assertThat(findNamesIn("{{{ .components.widgets.Button(\"Hi, there\") }}}"))
            .containsExactly(".components.widgets.Button")
        assertThat(findNamesIn("{{{ Picker<String> }}}")).containsExactly("Picker")
        assertThat(findNamesIn("{{{ Card { } }}}")).containsExactly("Card")
    }

    @Test
    fun blockCallWithoutClosingBracesIsMultiline() {
        val occurrences = findOccurrencesIn("{{{ .components.Card\n\nInner text\n\n}}}")
        assertThat(occurrences.map { it.call.isMultiline }).containsExactly(true)
        assertThat(findOccurrencesIn("{{{ .components.Card }}}").map { it.call.isMultiline })
            .containsExactly(false)
    }

    @Test
    fun blockCallMustStartItsLine() {
        assertThat(findNamesIn("Text {{{ Button }}}")).isEmpty()
        assertThat(findNamesIn("Text\n  {{{ Button }}}")).containsExactly("Button")
    }

    @Test
    fun inlineCallsAreFoundAnywhereInText() {
        assertThat(findNamesIn($$"Some ${.components.Foo} and ${Bar(\"x\")} inline."))
            .containsExactly(".components.Foo", "Bar").inOrder()
        assertThat(findNamesIn($$"${Foo}")).containsExactly("Foo")
        assertThat(findNamesIn($$"${Bar(\"x y\", 2)}")).containsExactly("Bar")
        assertThat(findNamesIn($$"Tab\t${Foo}")).containsExactly("Foo")
    }

    @Test
    fun inlineCallsNeedSpaceBeforeDollarAndNoWhitespaceJustInsideBraces() {
        assertThat(findNamesIn($$"x${Foo}")).isEmpty()
        assertThat(findNamesIn($$"${ Foo}")).isEmpty()
        assertThat(findNamesIn($$"${Foo }")).isEmpty()
        assertThat(findNamesIn($$"${{Foo}}")).isEmpty()
    }

    @Test
    fun callsAreFoundInOrderAcrossLines() {
        assertThat(findNamesIn($$"{{{ A }}}\n{{{ B\nText ${C} and ${D}\n${E}"))
            .containsExactly("A", "B", "C", "D", "E").inOrder()
    }

    @Test
    fun segmentRangesPointIntoTheText() {
        val text = "Intro\n{{{ .components.Button }}}"
        val occurrence = findOccurrencesIn(text).single()
        assertThat(occurrence.segmentRanges.map { it.substring(text) })
            .containsExactly("components", "Button").inOrder()
    }

    @Test
    fun emptyNameGoesAfterOpening() {
        assertThat(findOccurrencesIn("{{{  }}}").map { it.pathOffset }).containsExactly(4)
        assertThat(findOccurrencesIn("{{{ ").map { it.pathOffset }).containsExactly(4)
        assertThat(findOccurrencesIn("{{{").map { it.pathOffset }).containsExactly(3)
        assertThat(findOccurrencesIn($$"Press ${}").map { it.pathOffset }).containsExactly(8)
        assertThat(findOccurrencesIn("Text {{{ ")).isEmpty()
    }
}
