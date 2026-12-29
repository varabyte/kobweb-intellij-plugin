@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.inspections.markdown.yaml

import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase

class IgnoredFrontMatterRootInspectionTest : KobwebApplicationTestCase() {
    private fun runHighlightingTest(markdown: MarkdownBlock = MarkdownBlock(defaultMarkdownFolders), test: () -> Unit) =
        runProjectTest(markdown = markdown) {
            myFixture.enableInspections(IgnoredFrontMatterRootInspection())
            test()
            myFixture.checkHighlighting()
        }

    fun testRootWithLayoutIsFlagged() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            <warning descr="This `root` is ignored because `layout` is also set.">root: .components.sections.PageRoot</warning>
            layout: .components.layouts.PageLayout
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testRootWithBuildScriptDefaultLayoutIsFlagged() = runHighlightingTest(
        MarkdownBlock(defaultMarkdownFolders, defaultLayout = ".components.layouts.PageLayout"),
    ) {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            <warning descr="This `root` is ignored because the page gets a layout from `markdown.defaultLayout` in the build script.">root: .components.sections.PageRoot</warning>
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testRootWithoutLayoutIsNotFlagged() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            root: .components.sections.PageRoot
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testBlankRootIsNotFlagged() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            root:
            layout: .components.layouts.PageLayout
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testNestedRootIsNotFlagged() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            layout: .components.layouts.PageLayout
            data:
              root: .components.sections.PageRoot
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testIgnoredRootCanBeRemoved() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        myFixture.enableInspections(IgnoredFrontMatterRootInspection())
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            title: Home
            ro<caret>ot: .components.sections.PageRoot
            layout: .components.layouts.PageLayout
            ---
            # Index
            """.trimIndent()
        )

        myFixture.launchAction(myFixture.findSingleIntention("Remove redundant `root`"))

        myFixture.checkResult(
            """
            ---
            title: Home
            layout: .components.layouts.PageLayout
            ---
            # Index
            """.trimIndent()
        )
    }
}
