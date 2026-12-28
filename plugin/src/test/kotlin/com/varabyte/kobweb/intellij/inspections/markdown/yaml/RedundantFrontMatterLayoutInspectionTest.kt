@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.inspections.markdown.yaml

import com.intellij.testFramework.fixtures.CodeInsightTestFixture
import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase

class RedundantFrontMatterLayoutInspectionTest : KobwebApplicationTestCase() {
    override fun onProjectCreated() {
        super.onProjectCreated()
        myFixture.addFileToProject(
            "components/layouts/Layouts.kt",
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

            @Layout
            @Composable
            fun BlogLayout(content: @Composable () -> Unit) {
                content()
            }
            """.trimIndent()
        )
    }

    private fun CodeInsightTestFixture.addAnnotationToMakeBlogLayoutDefaultUnderBlogPackage() {
        addFileToProject(
            "pages/blog/DefaultLayout.kt",
            // language=kotlin
            """
            @file:Layout(".components.layouts.BlogLayout")

            package $TEST_GROUP.pages.blog

            import com.varabyte.kobweb.core.layout.Layout
            """.trimIndent()
        )
    }

    private fun runHighlightingTest(markdown: MarkdownBlock = MarkdownBlock(defaultMarkdownFolders), test: () -> Unit) =
        runProjectTest(markdown = markdown) {
            myFixture.enableInspections(RedundantFrontMatterLayoutInspection())
            test()
            myFixture.checkHighlighting()
        }

    fun testLayoutMatchingBuildScriptDefaultIsFlagged() = runHighlightingTest(
        MarkdownBlock(defaultMarkdownFolders, defaultLayout = ".components.layouts.BlogLayout"),
    ) {
        myFixture.addAndOpenResource(
            "markdown/blog/FirstPost.md",
            """
            ---
            <weak_warning descr="This page already uses this layout by default (set by `markdown.defaultLayout` in the build script), so this line is redundant.">layout: .components.layouts.BlogLayout</weak_warning>
            ---
            # First post
            """.trimIndent()
        )
    }

    fun testPathsAreComparedAfterResolving() = runHighlightingTest(
        MarkdownBlock(defaultMarkdownFolders, defaultLayout = ".components.layouts.BlogLayout"),
    ) {
        myFixture.addAndOpenResource(
            "markdown/blog/FirstPost.md",
            """
            ---
            <weak_warning>layout: "$TEST_GROUP.components.layouts.BlogLayout"</weak_warning>
            ---
            # First post
            """.trimIndent()
        )
    }

    fun testLayoutDifferentFromBuildScriptDefaultIsNotFlagged() = runHighlightingTest(
        MarkdownBlock(defaultMarkdownFolders, defaultLayout = ".components.layouts.PageLayout"),
    ) {
        myFixture.addAndOpenResource(
            "markdown/blog/FirstPost.md",
            """
            ---
            layout: .components.layouts.BlogLayout
            ---
            # First post
            """.trimIndent()
        )
    }

    fun testLayoutWithEmptyBuildScriptDefaultIsNotFlagged() = runHighlightingTest(
        MarkdownBlock(defaultMarkdownFolders, defaultLayout = ""),
    ) {
        myFixture.addAndOpenResource(
            "markdown/blog/FirstPost.md",
            """
            ---
            layout: .components.layouts.BlogLayout
            ---
            # First post
            """.trimIndent()
        )
    }

    fun testLayoutMatchingPackageDefaultLayoutIsFlagged() = runHighlightingTest {
        myFixture.addAnnotationToMakeBlogLayoutDefaultUnderBlogPackage()
        myFixture.addAndOpenResource(
            "markdown/blog/FirstPost.md",
            """
            ---
            <weak_warning descr="This page already uses this layout by default (set in \"pages/blog/DefaultLayout.kt\"), so this line is redundant.">layout: .components.layouts.BlogLayout</weak_warning>
            ---
            # First post
            """.trimIndent()
        )
    }

    fun testPackageDefaultLayoutOutsidePageIsNotUsed() = runHighlightingTest {
        myFixture.addAnnotationToMakeBlogLayoutDefaultUnderBlogPackage()
        myFixture.addAndOpenResource(
            "markdown/About.md",
            """
            ---
            layout: .components.layouts.BlogLayout
            ---
            # About
            """.trimIndent()
        )
    }

    fun testBuildScriptDefaultWinsOverPackageDefaultLayout() = runHighlightingTest(
        MarkdownBlock(defaultMarkdownFolders, defaultLayout = ".components.layouts.PageLayout"),
    ) {
        // Without the front matter value, the page would get `PageLayout`, so this isn't redundant
        myFixture.addAnnotationToMakeBlogLayoutDefaultUnderBlogPackage()
        myFixture.addAndOpenResource(
            "markdown/blog/FirstPost.md",
            """
            ---
            layout: .components.layouts.BlogLayout
            ---
            # First post
            """.trimIndent()
        )
    }

    fun testFilesOutsideMarkdownFoldersAreIgnored() = runHighlightingTest(
        MarkdownBlock(defaultMarkdownFolders, defaultLayout = ".components.layouts.BlogLayout"),
    ) {
        myFixture.addAndOpenResource(
            "other/FirstPost.md",
            """
            ---
            layout: .components.layouts.BlogLayout
            ---
            # First post
            """.trimIndent()
        )
    }

    fun testRedundantLayoutDueToMarkdownDefaultCanBeRemoved() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders, defaultLayout = ".components.layouts.BlogLayout"),
    ) {
        myFixture.enableInspections(RedundantFrontMatterLayoutInspection())
        myFixture.addAndOpenResource(
            "markdown/blog/FirstPost.md",
            """
            ---
            title: First post
            lay<caret>out: .components.layouts.BlogLayout
            author: Jane
            ---
            # First post
            """.trimIndent()
        )

        myFixture.launchAction(myFixture.findSingleIntention("Remove redundant `layout`"))

        myFixture.checkResult(
            """
            ---
            title: First post
            author: Jane
            ---
            # First post
            """.trimIndent()
        )
    }

    fun testRedundantLayoutDueToAnnotationCanBeRemoved() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders),
    ) {
        myFixture.addAnnotationToMakeBlogLayoutDefaultUnderBlogPackage()

        myFixture.enableInspections(RedundantFrontMatterLayoutInspection())
        myFixture.addAndOpenResource(
            "markdown/blog/FirstPost.md",
            """
            ---
            title: First post
            lay<caret>out: .components.layouts.BlogLayout
            author: Jane
            ---
            # First post
            """.trimIndent()
        )

        myFixture.launchAction(myFixture.findSingleIntention("Remove redundant `layout`"))

        myFixture.checkResult(
            """
            ---
            title: First post
            author: Jane
            ---
            # First post
            """.trimIndent()
        )
    }
}
