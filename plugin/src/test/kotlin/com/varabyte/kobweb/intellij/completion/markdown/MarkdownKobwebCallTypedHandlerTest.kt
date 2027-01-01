@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.completion.markdown

import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.model.MarkdownFeatures
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*

class MarkdownKobwebCallTypedHandlerTest : KobwebApplicationTestCase() {
    fun testTypingInlineOpeningClosesIt() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        myFixture.addAndOpenResource("markdown/Index.md", "Press $<caret> to continue.")

        myFixture.type('{')

        myFixture.checkResult($$"Press ${<caret>} to continue.")
    }

    fun testTypingInlineOpeningAtEndOfLineClosesIt() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        myFixture.addAndOpenResource("markdown/Index.md", "Press $<caret>")

        myFixture.type('{')

        myFixture.checkResult($$"Press ${<caret>}")
    }

    fun testClosedInlineOpeningCompletes() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders, imports = listOf(".components.widgets.*")),
    ) {
        myFixture.addFileToProject(
            "Widgets.kt",
            // language=kotlin
            """
            package $TEST_GROUP.components.widgets

            import androidx.compose.runtime.Composable

            @Composable
            fun Badge() {}

            @Composable
            fun Button() {}
            """.trimIndent()
        )
        myFixture.addAndOpenResource("markdown/Index.md", "Press $<caret>")

        myFixture.type('{')
        myFixture.completeBasic()

        assertThat(myFixture.lookupElementStrings!!).containsAllIn("Badge", "Button")
    }

    fun testNotClosedAfterText() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        myFixture.addAndOpenResource("markdown/Index.md", "Press a$<caret> to continue.")

        myFixture.type('{')

        myFixture.checkResult($$"Press a${<caret> to continue.")
    }

    fun testNotClosedBeforeText() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        myFixture.addAndOpenResource("markdown/Index.md", "Press $<caret>Button} to continue.")

        myFixture.type('{')

        myFixture.checkResult($$"Press ${<caret>Button} to continue.")
    }

    fun testNotClosedInCode() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        myFixture.addAndOpenResource("markdown/Index.md", "Write `$<caret> ` for a widget.")

        myFixture.type('{')

        myFixture.checkResult($$"Write `${<caret> ` for a widget.")
    }

    fun testNotClosedWhenFeatureIsOff() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders, features = MarkdownFeatures(kobwebCall = false))
    ) {
        myFixture.addAndOpenResource("markdown/Index.md", $$"Press $<caret> to continue.")

        myFixture.type('{')

        myFixture.checkResult($$"Press ${<caret> to continue.")
    }
}
