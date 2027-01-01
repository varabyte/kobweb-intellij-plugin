@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.inspections.markdown

import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase

class RedundantLineBreakInMarkdownKobwebCallInspectionTest : KobwebApplicationTestCase() {
    private fun runInspectionTest(test: () -> Unit) =
        runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
            myFixture.enableInspections(RedundantLineBreakInMarkdownKobwebCallInspection())
            test()
        }

    fun testMultilineCallWithoutContentIsFlagged() = runInspectionTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            {{{ .components.widgets.Button("Hi")

            <weak_warning descr="This call wraps no content, so it can be a single-line call.">}}}</weak_warning>
            """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun testClosingOnNextLineIsFlagged() = runInspectionTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            {{{ .components.widgets.Button("Hi")
            <weak_warning descr="This call wraps no content, so it can be a single-line call.">}}}</weak_warning>
            """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun testMultilineCallWithContentIsOk() = runInspectionTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            {{{ .components.widgets.Card

            Some *content*

            }}}
            """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun testSingleLineCallIsOk() = runInspectionTest {
        myFixture.addAndOpenResource("markdown/Index.md", """{{{ .components.widgets.Button("Hi") }}}""")
        myFixture.checkHighlighting()
    }

    fun testUnclosedCallIsOk() = runInspectionTest {
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ .components.widgets.Button(\"Hi\")\n\n")
        myFixture.checkHighlighting()
    }

    fun testNestedCallWithoutContentIsFlagged() = runInspectionTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            {{{ .components.widgets.Card
            {{{ .components.widgets.Button("Hi")
            <weak_warning descr="This call wraps no content, so it can be a single-line call.">}}}</weak_warning>
            }}}
            """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun testJoiningCall() = runInspectionTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            {{{ .components.widgets.Button("Hi")

            }}<caret>}

            More text
            """.trimIndent()
        )

        myFixture.launchAction(myFixture.findSingleIntention("Join into a single-line call"))

        myFixture.checkResult(
            """
            {{{ .components.widgets.Button("Hi") }}}

            More text
            """.trimIndent()
        )
    }
}
