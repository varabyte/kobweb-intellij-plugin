@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.inspections.markdown.yaml

import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase

class InvalidFrontMatterFunNameInspectionTest : KobwebApplicationTestCase() {
    private fun runHighlightingTest(test: () -> Unit) =
        runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
            myFixture.enableInspections(InvalidFrontMatterFunNameInspection())
            test()
            myFixture.checkHighlighting()
        }

    fun testValidNameIsNotFlagged() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            funName: BlogPostPage
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testSoftKeywordIsNotFlagged() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            funName: data
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testNameWithHyphenIsError() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            funName: <error descr="`blog-post` is not a valid Kotlin function name.">blog-post</error>
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testNameStartingWithDigitIsError() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            funName: <error descr="`2048Page` is not a valid Kotlin function name.">"2048Page"</error>
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testKeywordIsError() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            funName: <error descr="`object` is not a valid Kotlin function name.">object</error>
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testBacktickedNameIsError() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            funName: <error descr="``My Page`` is not a valid Kotlin function name.">"`My Page`"</error>
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testEmptyNameIsError() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            <error descr="`funName` can't be empty.">funName:</error>
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testNestedFunNameIsIgnored() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            data:
              funName: blog-post
            ---
            # Index
            """.trimIndent()
        )
    }
}
