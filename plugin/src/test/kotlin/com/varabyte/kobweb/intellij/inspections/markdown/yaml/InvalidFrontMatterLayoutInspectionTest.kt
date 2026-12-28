@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.inspections.markdown.yaml

import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase

class InvalidFrontMatterLayoutInspectionTest : KobwebApplicationTestCase() {
    override fun onProjectCreated() {
        super.onProjectCreated()
        myFixture.addFileToProject(
            "PageLayout.kt",
            // language=kotlin
            """
            package $TEST_GROUP.components.layouts

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.layout.Layout

            @Layout
            @Composable
            fun PageLayout(content: @Composable () -> Unit) {
                content()
            }
            """.trimIndent()
        )
    }

    private fun runHighlightingTest(group: String? = TEST_GROUP, test: () -> Unit) =
        runProjectTest(group = group, markdown = MarkdownBlock(defaultMarkdownFolders)) {
            myFixture.enableInspections(InvalidFrontMatterLayoutInspection())
            test()
            myFixture.checkHighlighting()
        }

    fun testRelativePathToLayoutIsValid() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            layout: .components.layouts.PageLayout
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testFullyQualifiedPathToLayoutIsValid() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            layout: "$TEST_GROUP.components.layouts.PageLayout"
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testEmptyLayoutIsValid() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            layout: ""
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testMissingLayoutIsError() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            layout: <error descr="No layout method found at `.components.layouts.MissingLayout`.">.components.layouts.MissingLayout</error>
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testMissingQuotedLayoutHighlightsOnlyPath() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            layout: "<error descr="No layout method found at `.components.layouts.MissingLayout`.">.components.layouts.MissingLayout</error>"
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testNonLayoutKeysAreIgnored() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            author: .components.layouts.MissingLayout
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testFilesOutsideMarkdownFoldersAreIgnored() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "other/Index.md",
            """
            ---
            layout: .components.layouts.MissingLayout
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testRelativePathIsIgnoredWithoutGroup() = runHighlightingTest(group = null) {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            layout: .components.layouts.MissingLayout
            ---
            # Index
            """.trimIndent()
        )
    }
}
