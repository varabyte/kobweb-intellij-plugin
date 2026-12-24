@file:Suppress("FunctionName", "JetBrainsInternalApiUsage") // Internal API is test only

package com.varabyte.kobweb.intellij.references.markdown

import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*
import org.intellij.plugins.markdown.lang.references.paths.MarkdownUnresolvedFileReferenceInspection

class MarkdownFolderReferenceHelperTest : KobwebApplicationTestCase() {
    private fun checkUnresolvedLinks() {
        myFixture.enableInspections(MarkdownUnresolvedFileReferenceInspection())
        myFixture.checkHighlighting()
    }

    fun testLinkWithLeadingSlashLeadsToFileInMarkdownFolder() = runProjectTest(
        markdownFolders = defaultMarkdownFolders
    ) {
        val post = myFixture.addResourceToProject("markdown/blog/Post.md", "# Post")
        myFixture.addAndOpenResource("markdown/docs/Guide.md", "[Post](/blog/Po<caret>st.md)")

        assertThat(myFixture.getReferenceAtCaretPosition()?.resolve()).isEqualTo(post)
    }

    fun testOnlyLinksToMissingFilesAreUnresolved() = runProjectTest(markdownFolders = defaultMarkdownFolders) {
        myFixture.addResourceToProject("markdown/About.md", "# About")
        myFixture.addResourceToProject("markdown/blog/Post.md", "# Post")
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

        checkUnresolvedLinks()
    }

    fun testSubfolderSharedByTwoMarkdownFoldersIsResolved() = runProjectTest(
        markdownFolders = listOf(
            myFixture.findOrCreateMarkdownFolder("markdown", targetPackage = ".pages"),
            myFixture.findOrCreateMarkdownFolder("articles", targetPackage = ".pages.articles"),
        )
    ) {
        myFixture.addResourceToProject("markdown/blog/Post.md", "# Post")
        myFixture.addResourceToProject("articles/blog/Post.md", "# Article")
        myFixture.addAndOpenResource("markdown/Index.md", "[Post](/blog/Post.md)")

        checkUnresolvedLinks()
    }

    fun testLinksOutsideOfMarkdownFoldersAreLeftAlone() = runProjectTest(markdownFolders = defaultMarkdownFolders) {
        myFixture.addResourceToProject("markdown/About.md", "# About")
        myFixture.addAndOpenResource(
            "notes/Ideas.md",
            """[About](/<warning descr="Cannot resolve file 'About.md'">About.md</warning>)"""
        )

        checkUnresolvedLinks()
    }

    fun testRenamingFileUpdatesLinks() = runProjectTest(markdownFolders = defaultMarkdownFolders) {
        val post = myFixture.addResourceToProject("markdown/blog/Post.md", "# Post")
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

    fun testMovingFileUpdatesLinks() = runProjectTest(markdownFolders = defaultMarkdownFolders) {
        myFixture.addResourceToProject("markdown/blog/Post.md", "# Post")
        myFixture.findOrCreateResourceDir("markdown/archive")
        val index = myFixture.addResourceToProject(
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
