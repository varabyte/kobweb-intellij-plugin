@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.inspections.markdown.yaml

import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase

class ConflictingFrontMatterRouteOverrideInspectionTest : KobwebApplicationTestCase() {
    private fun runHighlightingTest(test: () -> Unit) =
        runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
            myFixture.enableInspections(ConflictingFrontMatterRouteOverrideInspection())
            test()
            myFixture.checkHighlighting()
        }

    fun testOverrideMatchingAnotherMarkdownPageIsError() = runHighlightingTest {
        myFixture.addResource("markdown/About.md", "# About")
        myFixture.addAndOpenResource(
            "markdown/blog/Post.md",
            """
            ---
            routeOverride: <error descr="This page's route (\"/about\") is also used by `About.md`, which will fail the build.">/about</error>
            ---
            # Post
            """.trimIndent()
        )
    }

    fun testOverrideMatchingAKotlinPageIsError() = runHighlightingTest {
        myFixture.addFileToProject(
            "pages/About.kt",
            // language=kotlin
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            @Page
            @Composable
            fun AboutPage() {
            }
            """.trimIndent()
        )
        myFixture.addAndOpenResource(
            "markdown/blog/Post.md",
            """
            ---
            routeOverride: <error descr="This page's route (\"/about\") is also used by `$TEST_GROUP.pages.AboutPage`, which will fail the build.">/about</error>
            ---
            # Post
            """.trimIndent()
        )
    }

    fun testOverrideWithUniqueRouteIsFine() = runHighlightingTest {
        myFixture.addResource("markdown/About.md", "# About")
        myFixture.addAndOpenResource(
            "markdown/blog/Post.md",
            """
            ---
            routeOverride: /articles/post
            ---
            # Post
            """.trimIndent()
        )
    }
}
