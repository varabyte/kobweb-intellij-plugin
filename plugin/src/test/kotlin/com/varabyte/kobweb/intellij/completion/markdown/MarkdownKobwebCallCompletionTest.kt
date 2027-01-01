@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.completion.markdown

import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.model.MarkdownFeatures
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*

class MarkdownKobwebCallCompletionTest : KobwebApplicationTestCase() {
    private fun addWidgets() {
        myFixture.addFileToProject(
            "Widgets.kt",
            // language=kotlin
            """
            package $TEST_GROUP.components.widgets

            import androidx.compose.runtime.Composable

            @Composable
            fun Button() {}

            @Composable
            fun Button(label: String) {}

            @Composable
            fun Badge() {}
            """.trimIndent()
        )
    }

    fun testBlockCallListsMembers() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ .components.widgets.<caret> }}}")

        myFixture.completeBasic()

        assertThat(myFixture.lookupElementStrings!!).containsExactly("Badge", "Button")
    }

    fun testCompletingPackageSegment() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ .components.wid<caret> }}}")

        myFixture.completeBasic()

        myFixture.checkResult("{{{ .components.widgets<caret> }}}")
    }

    fun testCompletingAtEndOfMultilineCallLine() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            {{{ .components.widgets.<caret>

            Some *content*

            }}}
            """.trimIndent()
        )

        myFixture.completeBasic()

        assertThat(myFixture.lookupElementStrings!!).containsExactly("Badge", "Button")
    }

    fun testCompletingAfterShortName() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders, imports = listOf(".components.widgets.Icons")),
    ) {
        myFixture.addFileToProject(
            "Icons.kt",
            // language=kotlin
            """
            package $TEST_GROUP.components.widgets

            import androidx.compose.runtime.Composable

            object Icons {
                @Composable
                fun Home() {}
            }
            """.trimIndent()
        )
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ Icons.Ho<caret> }}}")

        myFixture.completeBasic()

        myFixture.checkResult("{{{ Icons.Home<caret> }}}")
    }

    fun testCompletingInlineCall() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", $$"Press ${.components.widgets.Bu<caret>} to continue.")

        myFixture.completeBasic()

        myFixture.checkResult($$"Press ${.components.widgets.Button<caret>} to continue.")
    }

    fun testCompletingSegmentBeforeArguments() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ .components.widgets.Ba<caret>(\"Hi\") }}}")

        myFixture.completeBasic()

        myFixture.checkResult("{{{ .components.widgets.Badge<caret>(\"Hi\") }}}")
    }

    fun testNoCompletionInCode() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", $$"Write `${.components.widgets.<caret>}` for a widget.")

        myFixture.completeBasic()

        assertThat(myFixture.lookupElementStrings.orEmpty()).isEmpty()
    }

    fun testNoCompletionWhenFeatureIsOff() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders, features = MarkdownFeatures(kobwebCall = false))
    ) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ .components.widgets.<caret> }}}")

        myFixture.completeBasic()

        assertThat(myFixture.lookupElementStrings.orEmpty()).isEmpty()
    }
}
