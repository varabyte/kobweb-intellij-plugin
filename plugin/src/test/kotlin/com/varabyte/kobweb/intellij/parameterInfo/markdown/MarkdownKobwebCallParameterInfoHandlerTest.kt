@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.parameterInfo.markdown

import com.intellij.openapi.actionSystem.IdeActions
import com.intellij.openapi.application.impl.NonBlockingReadActionImpl
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.util.parentOfType
import com.intellij.testFramework.AutoPopupParameterInfoTestUtil
import com.intellij.testFramework.fixtures.EditorHintFixture
import com.intellij.testFramework.utils.parameterInfo.MockCreateParameterInfoContext
import com.intellij.testFramework.utils.parameterInfo.MockParameterInfoUIContext
import com.intellij.testFramework.utils.parameterInfo.MockUpdateParameterInfoContext
import com.intellij.util.ui.UIUtil
import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase
import com.varabyte.kobweb.intellij.test.util.runOffEdtAndWait
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*
import org.intellij.plugins.markdown.lang.psi.impl.MarkdownParagraph

class MarkdownKobwebCallParameterInfoHandlerTest : KobwebApplicationTestCase() {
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
            fun Card(title: String, count: Int = 1, size: Int = 2, content: @Composable () -> Unit = {}) {}

            @Composable
            fun Section(content: @Composable () -> Unit) {}
            """.trimIndent()
        )
    }

    private val handler = MarkdownKobwebCallParameterInfoHandler()

    /** Opens the popup at the caret and returns its overloads, or null if there's no popup. */
    private fun openParameterInfo(): Array<Any>? {
        val createContext = MockCreateParameterInfoContext(myFixture.editor, myFixture.file)
        // Like in the IDE, where the popup looks up what to show in the background
        runOffEdtAndWait { handler.findElementForParameterInfo(createContext) } ?: return null
        return createContext.itemsToShow
    }

    /**
     * Updates an open popup for the caret's position and returns each row, with the highlighted parameter in brackets.
     */
    private fun updateParameterInfo(overloads: Array<Any>): List<String> {
        val paragraph = myFixture.file.findElementAt(myFixture.caretOffset - 1)!!.parentOfType<MarkdownParagraph>()!!
        val updateContext = MockUpdateParameterInfoContext(myFixture.editor, myFixture.file, overloads)
        handler.updateParameterInfo(paragraph, updateContext)

        return overloads.map { overload ->
            overload as MarkdownKobwebCallParameterInfoHandler.Overload
            val uiContext = MockParameterInfoUIContext<MarkdownParagraph>(paragraph)
            handler.updateUI(overload, uiContext)
            val text = uiContext.text
            if (uiContext.highlightStart < 0) {
                text
            } else {
                text.substring(0, uiContext.highlightStart) +
                    "[" + text.substring(uiContext.highlightStart, uiContext.highlightEnd) + "]" +
                    text.substring(uiContext.highlightEnd)
            }
        }
    }

    /** Returns each row of a popup opened at the caret, or null if there's no popup. */
    private fun findParameterInfoRows(): List<String>? = openParameterInfo()?.let(::updateParameterInfo)

    fun testListsEachOverload() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ .components.widgets.Button(<caret>) }}}")

        assertThat(findParameterInfoRows()!!).containsExactly("<no parameters>", "[label: String]")
    }

    fun testHighlightsParameterAtCaret() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ .components.widgets.Card(\"Hi\", <caret>) }}}")

        assertThat(findParameterInfoRows()!!)
            .containsExactly("title: String, [count: Int = 1], size: Int = 2, content: @Composable (() -> Unit) = {}")
    }

    fun testCommasInsideArgumentsDoNotCount() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            "{{{ .components.widgets.Card(\"a, b\", listOf(1, 2).size, <caret>) }}}",
        )

        assertThat(findParameterInfoRows()!!)
            .containsExactly("title: String, count: Int = 1, [size: Int = 2], content: @Composable (() -> Unit) = {}")
    }

    fun testTrailingComposableLambdaIsHiddenForMultilineCall() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders),
    ) {
        addWidgets()
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            {{{ .components.widgets.Section(<caret>

            Some *content*

            }}}
            """.trimIndent()
        )

        assertThat(findParameterInfoRows()!!).containsExactly("<no parameters>")
    }

    fun testTrailingComposableLambdaIsShownForSingleLineCall() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders),
    ) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ .components.widgets.Section(<caret>) }}}")

        assertThat(findParameterInfoRows()!!).containsExactly("[content: @Composable (() -> Unit)]")
    }

    fun testTrailingComposableLambdaAppearsOnceLineIsClosed() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders),
    ) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ .components.widgets.Section(<caret>")
        val overloads = openParameterInfo()!!
        assertThat(updateParameterInfo(overloads)).containsExactly("<no parameters>")

        val caret = myFixture.caretOffset
        myFixture.type(") }}}")
        myFixture.editor.caretModel.moveToOffset(caret)
        // Like the IDE, which updates the popup once the document is committed
        PsiDocumentManager.getInstance(project).commitAllDocuments()

        assertThat(updateParameterInfo(overloads)).containsExactly("[content: @Composable (() -> Unit)]")
    }

    fun testHighlightsNamedArgument() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ .components.widgets.Card(count = <caret>) }}}")

        assertThat(findParameterInfoRows()!!)
            .containsExactly("title: String, [count: Int = 1], size: Int = 2, content: @Composable (() -> Unit) = {}")
    }

    fun testInlineCall() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", $$"Press ${.components.widgets.Button(<caret>)} to continue.")

        assertThat(findParameterInfoRows()!!).containsExactly("<no parameters>", "[label: String]")
    }

    fun testShortName() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders, imports = listOf(".components.widgets.*")),
    ) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ Card(<caret>) }}}")

        assertThat(findParameterInfoRows()!!)
            .containsExactly("[title: String], count: Int = 1, size: Int = 2, content: @Composable (() -> Unit) = {}")
    }

    fun testNoParameterInfoAfterArguments() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ .components.widgets.Button(\"Hi\")<caret> }}}")

        assertThat(findParameterInfoRows()).isNull()
    }

    fun testNoParameterInfoForUnresolvedCall() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ .components.widgets.Missing(<caret>) }}}")

        assertThat(findParameterInfoRows()).isNull()
    }

    fun testPopupStaysOpenWhileTyping() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", $$"Press ${.components.widgets.Card(<caret>} now")
        val hints = EditorHintFixture(testRootDisposable)
        fun waitForPopup() {
            // The popup only updates once the typed text is committed, which tests need to do themselves
            PsiDocumentManager.getInstance(project).commitAllDocuments()
            AutoPopupParameterInfoTestUtil.waitForParameterInfoUpdate(myFixture.editor)
            // The popup is updated through a chain of background tasks, each of which schedules the next one
            repeat(5) {
                UIUtil.dispatchAllInvocationEvents()
                NonBlockingReadActionImpl.waitForAsyncTaskCompletion()
            }
        }

        myFixture.performEditorAction(IdeActions.ACTION_EDITOR_SHOW_PARAMETER_INFO)
        waitForPopup()
        for (c in "\"Hi\", ") {
            myFixture.type(c)
            waitForPopup()
        }

        assertThat(hints.currentHintText).isEqualTo(
            "<html>title: String, <b>count: Int = 1</b>, size: Int = 2, content: @Composable (() -&gt; Unit) = {}</html>"
        )
    }
}
