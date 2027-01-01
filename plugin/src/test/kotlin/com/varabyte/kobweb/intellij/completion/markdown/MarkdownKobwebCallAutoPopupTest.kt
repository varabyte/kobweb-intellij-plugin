@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.completion.markdown

import com.intellij.testFramework.fixtures.CompletionAutoPopupTester
import com.intellij.testFramework.runInEdtAndWait
import com.intellij.util.ThrowableRunnable
import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*

class MarkdownKobwebCallAutoPopupTest : KobwebApplicationTestCase() {
    private val tester by lazy { CompletionAutoPopupTester(myFixture) }

    // Auto-popups are scheduled asynchronously, so the tester needs to wait for them away from the UI thread
    override fun runInDispatchThread() = false

    override fun runTestRunnable(testRunnable: ThrowableRunnable<Throwable>) {
        tester.runWithAutoPopupEnabled(testRunnable)
    }

    private fun addWidgets() {
        runInEdtAndWait {
            myFixture.addFileToProject(
                "Widgets.kt",
                // language=kotlin
                """
                package $TEST_GROUP.components.widgets

                import androidx.compose.runtime.Composable

                @Composable
                fun Button() {}
                """.trimIndent()
            )
        }
    }

    private fun openMarkdown(text: String) {
        runInEdtAndWait { myFixture.addAndOpenResource("markdown/Index.md", text) }
    }

    private val lookupStrings get() = tester.lookup?.items?.map { it.lookupString }

    fun testTypingLetterShowsPopup() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        openMarkdown("{{{ .components.widgets.<caret> }}}")

        tester.typeWithPauses("B")

        assertThat(lookupStrings!!).containsExactly("Button")
    }

    fun testTypingPeriodShowsPopup() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        openMarkdown(
            """
            {{{ .components.widgets<caret>

            Some *content*

            }}}
            """.trimIndent()
        )

        tester.typeWithPauses(".")

        assertThat(lookupStrings!!).containsExactly("Button")
    }

    fun testTypingInlineOpeningShowsPopup() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders, imports = listOf(".components.widgets.*")),
    ) {
        addWidgets()
        openMarkdown("Press $<caret> to continue.")

        tester.typeWithPauses("{")

        assertThat(lookupStrings!!).contains("Button")
    }

    fun testTypingBraceOutsideInlineOpeningShowsNoPopup() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders, imports = listOf(".components.widgets.*")),
    ) {
        addWidgets()
        openMarkdown("Press a$<caret> to continue.")

        tester.typeWithPauses("{")

        assertThat(tester.lookup).isNull()
    }
}
