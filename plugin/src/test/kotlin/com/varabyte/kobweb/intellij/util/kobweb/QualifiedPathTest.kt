package com.varabyte.kobweb.intellij.util.kobweb

import com.intellij.openapi.util.TextRange
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*
import org.junit.Test

class QualifiedPathTest {
    @Test
    fun leadingPeriodMakesPathRelative() {
        val path = QualifiedPath.parse(".components.widgets.Button")
        assertThat(path.isRelative).isTrue()
        assertThat(path.segments).containsExactly("components", "widgets", "Button").inOrder()
    }

    @Test
    fun pathWithoutLeadingPeriodIsAbsolute() {
        val path = QualifiedPath.parse("com.example.Button")
        assertThat(path.isRelative).isFalse()
        assertThat(path.segments).containsExactly("com", "example", "Button").inOrder()
    }

    @Test
    fun emptySegmentsAreKept() {
        assertThat(QualifiedPath.parse(".components..Button").segments)
            .containsExactly("components", "", "Button").inOrder()
    }

    @Test
    fun segmentRangesSayWhereEachSegmentWasWritten() {
        assertThat(QualifiedPath.parse(".components.Button").segmentRanges)
            .containsExactly(TextRange(1, 11), TextRange(12, 18)).inOrder()
        assertThat(QualifiedPath.parse("com.Button").segmentRanges)
            .containsExactly(TextRange(0, 3), TextRange(4, 10)).inOrder()
    }
}
