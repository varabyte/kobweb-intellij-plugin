@file:Suppress("FunctionName", "JetBrainsInternalApiUsage") // Internal API is test only

package com.varabyte.kobweb.intellij.references.markdown

import com.intellij.refactoring.move.moveFilesOrDirectories.MoveFilesOrDirectoriesProcessor
import com.varabyte.kobweb.intellij.model.MarkdownFolder
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*
import org.intellij.plugins.markdown.lang.references.paths.MarkdownUnresolvedFileReferenceInspection

class MarkdownLinkReferenceHelperTest : KobwebApplicationTestCase() {
    private fun runMarkdownTest(test: () -> Unit) = runProjectTest(markdownFolders = defaultMarkdownFolders) { test() }

    // Tests are expected to open a Markdown file with the Markdown plugin's unresolved file warnings embedded in it,
    // which this method then checks
    private fun runLinkReferenceTest(markdownFolders: List<MarkdownFolder>, test: () -> Unit) =
        runProjectTest(markdownFolders = markdownFolders) {
            myFixture.enableInspections(MarkdownUnresolvedFileReferenceInspection())
            test()
            myFixture.checkHighlighting()
        }

    fun testLinkWithLeadingSlashLeadsToFileInMarkdownFolder() = runMarkdownTest {
        val post = myFixture.addResource("markdown/blog/Post.md", "# Post")
        myFixture.addAndOpenResource("markdown/docs/Guide.md", "[Post](/blog/Po<caret>st.md)")

        assertThat(myFixture.getReferenceAtCaretPosition()?.resolve()).isEqualTo(post)
    }

    fun testOnlyLinksToMissingFilesAreUnresolved() = runLinkReferenceTest(markdownFolders = defaultMarkdownFolders) {
        myFixture.addResource("markdown/About.md", "# About")
        myFixture.addResource("markdown/blog/Post.md", "# Post")
        myFixture.addAndOpenResource(
            "markdown/blog/Index.md",
            """
            [Post](Post.md)
            [About](../About.md)
            [Post](/blog/Post.md)
            [Post](/blog/Post.md#intro)
            [Missing](/blog/<warning descr="Cannot resolve file 'Missing.md'">Missing.md</warning>)
            """.trimIndent()
        )
    }

    fun testLinksAndImagesWithLeadingSlashLeadToPublicFiles() = runLinkReferenceTest(
        markdownFolders = defaultMarkdownFolders
    ) {
        myFixture.addResource("public/images/logo.png", "")
        myFixture.addResource("public/resume.pdf", "")
        myFixture.addAndOpenResource(
            "markdown/About.md",
            """
            ![Logo](/images/logo.png)
            [Resume](/resume.pdf)
            [Missing](/<warning descr="Cannot resolve file 'missing.pdf'">missing.pdf</warning>)
            """.trimIndent()
        )
    }

    fun testRenamingAndMovingPublicFileUpdatesLinks() = runMarkdownTest {
        val logo = myFixture.addResource("public/images/logo.png", "")
        val iconsFolder = myFixture.psiManager.findDirectory(myFixture.findOrCreateResourceDir("public/icons"))!!
        val about = myFixture.addResource("markdown/About.md", "![Logo](/images/logo.png)")

        myFixture.renameElement(logo, "brand.png")
        // Moved directly, as `myFixture.moveFile` would try to open the image in an editor
        MoveFilesOrDirectoriesProcessor(project, arrayOf(logo), iconsFolder, false, false, null, null).run()

        assertThat(about.text).isEqualTo("![Logo](/icons/brand.png)")
    }

    fun testMovingPublicFolderUpdatesLinks() = runMarkdownTest {
        myFixture.addResource("public/docs/diagram.png", "")
        val docsFolder = myFixture.psiManager.findDirectory(myFixture.findOrCreateResourceDir("public/docs"))!!
        val archiveFolder = myFixture.psiManager.findDirectory(myFixture.findOrCreateResourceDir("public/archive"))!!
        val about = myFixture.addResource("markdown/About.md", "[Docs](/docs)")

        MoveFilesOrDirectoriesProcessor(project, arrayOf(docsFolder), archiveFolder, false, false, null, null).run()

        assertThat(about.text).isEqualTo("[Docs](/archive/docs)")
    }

    fun testSubfolderSharedByTwoMarkdownFoldersIsResolved() = runLinkReferenceTest(
        markdownFolders = listOf(
            myFixture.findOrCreateMarkdownFolder("markdown", targetPackage = ".pages"),
            myFixture.findOrCreateMarkdownFolder("articles", targetPackage = ".pages.articles"),
        )
    ) {
        myFixture.addResource("markdown/blog/Post.md", "# Post")
        myFixture.addResource("articles/blog/Post.md", "# Article")
        myFixture.addAndOpenResource("markdown/Index.md", "[Post](/blog/Post.md)")
    }

    fun testLinksOutsideOfMarkdownFoldersAreLeftAlone() = runLinkReferenceTest(
        markdownFolders = defaultMarkdownFolders
    ) {
        myFixture.addResource("markdown/About.md", "# About")
        myFixture.addAndOpenResource(
            "notes/Ideas.md",
            """[About](/<warning descr="Cannot resolve file 'About.md'">About.md</warning>)"""
        )
    }

    fun testRenamingFileUpdatesLinks() = runMarkdownTest {
        val post = myFixture.addResource("markdown/blog/Post.md", "# Post")
        myFixture.addAndOpenResource(
            "markdown/blog/Index.md",
            """
            [Post](Post.md)
            [Post](Post.md#intro)
            [Post](/blog/Post.md)
            [Post](/blog/Post.md#intro)
            """.trimIndent()
        )

        myFixture.renameElement(post, "FirstPost.md")

        myFixture.checkResult(
            """
            [Post](FirstPost.md)
            [Post](FirstPost.md#intro)
            [Post](/blog/FirstPost.md)
            [Post](/blog/FirstPost.md#intro)
            """.trimIndent()
        )
    }

    fun testMovingFileUpdatesLinks() = runMarkdownTest {
        myFixture.addResource("markdown/blog/Post.md", "# Post")
        myFixture.findOrCreateResourceDir("markdown/archive")
        val index = myFixture.addResource(
            "markdown/blog/Index.md",
            """
            [Post](Post.md)
            [Post](/blog/Post.md#intro)
            """.trimIndent()
        )

        myFixture.moveFile("resources/markdown/blog/Post.md", "resources/markdown/archive")

        assertThat(index.text).isEqualTo(
            """
            [Post](../archive/Post.md)
            [Post](/archive/Post.md#intro)
            """.trimIndent()
        )
    }
}
