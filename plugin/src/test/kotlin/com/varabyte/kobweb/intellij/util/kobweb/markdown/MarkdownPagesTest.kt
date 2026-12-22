@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.util.kobweb.markdown

import com.intellij.psi.PsiFile
import com.intellij.testFramework.fixtures.CodeInsightTestFixture
import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase
import com.varabyte.kobweb.intellij.util.kobweb.route.findPages
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*

class MarkdownPagesTest : KobwebApplicationTestCase() {
    override val supportsMarkdown = true

    /** Returns each page's route, followed by the name of the Markdown file it comes from (if any), e.g. "/about About.md". */
    private fun CodeInsightTestFixture.findPages(): List<String> {
        val file = addFileToProject("Dummy.kt", "")
        return file.findPages().map { page -> "${page.route} ${(page.sourceElement as? PsiFile)?.name}" }
    }

    fun testMarkdownFilesArePages() {
        myFixture.addResourceToProject("markdown/About.md", "# About")
        myFixture.addResourceToProject("markdown/blog/MyPost.md", "# My Post")

        assertThat(myFixture.findPages()).containsExactly(
            "/about About.md",
            "/blog/my-post MyPost.md",
        )
    }

    fun testIndexFilesAreServedAtTheirFolder() {
        myFixture.addResourceToProject("markdown/index.md", "# Home")
        myFixture.addResourceToProject("markdown/blog/Index.md", "# Blog")

        assertThat(myFixture.findPages()).containsExactly(
            "/ index.md",
            "/blog/ Index.md",
        )
    }

    fun testFolderNamesAreUsedAsTheyAre() {
        // Unlike the packages of Kotlin pages, these aren't converted to kebab-case. This is because Kotlin packages
        // can't contain hyphens, but resource folders can. However, we may revisit this decision soon.
        myFixture.addResourceToProject("markdown/ourTeam/AboutUs.md", "# About us")

        assertThat(myFixture.findPages()).containsExactly("/ourTeam/about-us AboutUs.md")
    }

    fun testMarkdownFilesAreNotPagesWithoutTheMarkdownPlugin() {
        registerKobwebProject(markdown = null)
        myFixture.addResourceToProject("markdown/About.md", "# About")

        assertThat(myFixture.findPages()).isEmpty()
    }

    fun testCustomMarkdownPathIsUsed() {
        registerKobwebProject(markdown = MarkdownBlock(markdownPath = "docs"))
        myFixture.addResourceToProject("docs/About.md", "# About")
        myFixture.addResourceToProject("markdown/Old.md", "# Old")

        assertThat(myFixture.findPages()).containsExactly("/about About.md")
    }

    fun testMarkdownPackageUnderThePagesPackageExtendsTheRoute() {
        registerKobwebProject(markdown = MarkdownBlock(defaultPackage = ".pages.articles"))
        myFixture.addResourceToProject("markdown/About.md", "# About")

        assertThat(myFixture.findPages()).containsExactly("/articles/about About.md")
    }

    fun testMarkdownFilesOutsideThePagesPackageAreNotPages() {
        registerKobwebProject(markdown = MarkdownBlock(defaultPackage = ".components.widgets"))
        myFixture.addResourceToProject("markdown/Banner.md", "# Banner")

        assertThat(myFixture.findPages()).isEmpty()
    }

    fun testCodeGeneratedFromMarkdownFilesIsReplacedByThem() {
        myFixture.addResourceToProject("markdown/blog/MyPost.md", "# My Post")
        // What Kobweb generates for the file above, which is part of the project after a build
        myFixture.addFileToProject(
            "generated/pages/blog/MyPost.kt",
            // language=kotlin
            """
            package $TEST_GROUP.pages.blog

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            @Page("/blog/my-post")
            @Composable
            fun MyPostPage() {
            }
            """.trimIndent()
        )

        assertThat(myFixture.findPages()).containsExactly("/blog/my-post MyPost.md")
    }
}
