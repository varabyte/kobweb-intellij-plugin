@file:Suppress("FunctionName", "JetBrainsInternalApiUsage") // Internal APIs in tests should be fine

package com.varabyte.kobweb.intellij.inspections.markdown

import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.model.MarkdownFolder
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase
import org.intellij.plugins.markdown.lang.references.paths.MarkdownUnresolvedFileReferenceInspection

class UnknownMarkdownRouteInspectionTest : KobwebApplicationTestCase() {
    // Tests are expected to open a Markdown file with inspection messages embedded in it, which this method then checks.
    // The Markdown plugin's unresolved file inspection is enabled too, to check which of its warnings get suppressed.
    private fun runInspectionTest(markdownFolders: List<MarkdownFolder>, test: () -> Unit) =
        runProjectTest(markdown = MarkdownBlock(markdownFolders)) {
            myFixture.enableInspections(UnknownMarkdownRouteInspection(), MarkdownUnresolvedFileReferenceInspection())
            test()
            myFixture.checkHighlighting()
        }

    fun testLinksToPagesAreValid() = runInspectionTest(markdownFolders = defaultMarkdownFolders) {
        myFixture.addFileToProject(
            "pages/Contact.kt",
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            @Page
            @Composable
            fun ContactPage() {
            }
            """.trimIndent()
        )
        myFixture.addResource("markdown/About.md", "# About")
        myFixture.addResource("markdown/blog/Post.md", "# Post")
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            [About](/about)
            [About](</about>)
            [Post](/blog/post#intro)
            [Contact](/contact?ref=index)
            [Missing](<warning descr="This route doesn't lead to any known page or public file.">/missing</warning>)
            """.trimIndent()
        )
    }

    fun testLinksAndImagesToPublicFilesAreValid() = runInspectionTest(markdownFolders = defaultMarkdownFolders) {
        myFixture.addResource("public/images/logo.png", "")
        myFixture.addResource("public/resume.pdf", "")
        myFixture.addAndOpenResource(
            "markdown/About.md",
            """
            ![Logo](/images/logo.png)
            [Resume](/resume.pdf)
            [Missing](<warning descr="This route doesn't lead to any known page or public file.">/missing.pdf</warning>)
            ![Missing](<warning descr="This route doesn't lead to any known page or public file.">/images/missing.png</warning>)
            """.trimIndent()
        )
    }

    fun testOtherLinksAreLeftToOtherInspections() = runInspectionTest(markdownFolders = defaultMarkdownFolders) {
        myFixture.addResource("markdown/blog/Post.md", "# Post")
        myFixture.addAndOpenResource(
            "markdown/blog/Index.md",
            """
            [Post](Post.md)
            [Post](/blog/Post.md)
            [Missing](/blog/<warning descr="Cannot resolve file 'Missing.md'">Missing.md</warning>)
            [Other site](https://example.com/missing)
            [API](/api/users)
            """.trimIndent()
        )
    }

    fun testLinksOutsideOfMarkdownFoldersAreLeftAlone() = runInspectionTest(markdownFolders = defaultMarkdownFolders) {
        myFixture.addAndOpenResource(
            "notes/Ideas.md",
            """[Missing](/<warning descr="Cannot resolve file 'missing'">missing</warning>)"""
        )
    }
}
