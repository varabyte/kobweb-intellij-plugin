@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.inspections.markdown

import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase

class InvalidMarkdownKobwebCallInspectionTest : KobwebApplicationTestCase() {
    override fun onProjectCreated() {
        super.onProjectCreated()
        myFixture.addFileToProject(
            "Widgets.kt",
            // language=kotlin
            """
            package $TEST_GROUP.components.widgets

            import androidx.compose.runtime.Composable

            @Composable
            fun Button(label: String = "") {}

            @Composable
            fun Card(content: @Composable () -> Unit) {}

            @Composable
            fun Section(title: String) {}

            @Composable
            fun Section(title: String, content: @Composable () -> Unit) {}

            interface RowScope

            @Composable
            fun Row(content: @Composable RowScope.() -> Unit) {}

            @Composable
            fun Clickable(onClick: () -> Unit) {}
            """.trimIndent()
        )
    }

    private fun runHighlightingTest(group: String? = TEST_GROUP, test: () -> Unit) =
        runProjectTest(group = group, markdown = MarkdownBlock(defaultMarkdownFolders)) {
            myFixture.enableInspections(InvalidMarkdownKobwebCallInspection())
            test()
            myFixture.checkHighlighting()
        }

    fun testValidCalls() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            $$"""
            {{{ .components.widgets.Button("Hi") }}}

            {{{ $$TEST_GROUP.components.widgets.Card

            Some *content*

            }}}

            Press ${.components.widgets.Button} to continue.
            """.trimIndent()
        )
    }

    fun testMissingDeclarationIsError() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """{{{ .components.widgets.<error descr="Unresolved reference `MissingButton`.">MissingButton</error>("Hi") }}}""",
        )
    }

    fun testInlineMissingDeclarationIsError() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            $$"""Press ${.components.widgets.<error descr="Unresolved reference `Missing`.">Missing</error>} to continue.""",
        )
    }

    fun testOnlyFirstMissingNameIsError() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """{{{ $TEST_GROUP.<error descr="Unresolved reference `filesystem`.">filesystem</error>.Folders }}}""",
        )
    }

    fun testEmptyNameIsError() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """{{{ <error descr="`.components..Button` is not a valid name.">.components..Button</error> }}}""",
        )
    }

    fun testCallWithoutNameIsError() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            $$"""
            <error descr="An empty call is a no-op and should be named or removed.">{{{</error> }}}

            Press <error descr="An empty call is a no-op and should be named or removed.">${</error>} to continue.
            """.trimIndent()
        )
    }

    fun testWrappingContentWithoutContentParameterIsError() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            {{{ .components.widgets.<error descr="`Button` can't support a multi-line call, as its last parameter isn't a composable lambda.">Button</error>("Hi")

            Some *content*

            }}}
            """.trimIndent()
        )
    }

    fun testWrappingContentWithNonComposableLambdaIsError() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            {{{ .components.widgets.<error descr="`Clickable` can't support a multi-line call, as its last parameter isn't a composable lambda.">Clickable</error>
            Some *content*
            }}}
            """.trimIndent()
        )
    }

    fun testUnclosedCallWrapsRestOfFile() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            {{{ .components.widgets.<error descr="`Button` can't support a multi-line call, as its last parameter isn't a composable lambda.">Button</error>

            Some *content*
            """.trimIndent()
        )
    }

    fun testMultilineCallWithoutContentIsOk() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            {{{ .components.widgets.Button("Hi")

            }}}
            """.trimIndent()
        )
    }

    fun testUnclosedCallAtEndOfFileIsOk() = runHighlightingTest {
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ .components.widgets.Button(\"Hi\")\n")
    }

    fun testWrappingContentIsOkIfAnyOverloadTakesIt() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            {{{ .components.widgets.Section("Title")
            Some *content*
            }}}
            """.trimIndent()
        )
    }

    fun testWrappingContentIsOkForLambdaWithReceiver() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            {{{ .components.widgets.Row
            Some *content*
            }}}
            """.trimIndent()
        )
    }

    fun testNestedCallWithoutContentIsOk() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            {{{ .components.widgets.Card
            {{{ .components.widgets.Button("Hi")
            }}}
            }}}
            """.trimIndent()
        )
    }

    fun testShortNamesResolveThroughImports() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders, imports = listOf(".components.widgets.Card")),
    ) {
        myFixture.enableInspections(InvalidMarkdownKobwebCallInspection())
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            imports:
              - .components.widgets.Button as Btn
            ---
            {{{ Btn("Hi") }}}

            {{{ Card

            Some *content*

            }}}
            """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun testUnknownShortNameIsError() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """{{{ <error descr="Unresolved reference `Folders`.">Folders</error> }}}""",
        )
    }

    fun testUnknownFirstSegmentIsError() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """{{{ <error descr="Unresolved reference `cmo`.">cmo</error>.example.Button }}}""",
        )
    }

    fun testRelativeCallIsIgnoredWithoutGroup() = runHighlightingTest(group = null) {
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ .components.widgets.MissingButton }}}")
    }
}
