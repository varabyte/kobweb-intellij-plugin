@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.util.kobweb.markdown

import com.intellij.openapi.util.Disposer
import com.intellij.psi.PsiFile
import com.intellij.testFramework.PsiTestUtil
import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase
import com.varabyte.kobweb.intellij.util.kobweb.route.findPages
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*
import org.jetbrains.jps.model.java.JavaResourceRootType

class MarkdownPagesTest : KobwebApplicationTestCase() {
    override val supportsMarkdown = true

    /** Marks `resources/` as a resources root, so that the files in `resources/markdown/` become pages. */
    private fun addResourcesRoot() {
        val resourcesRoot = myFixture.tempDirFixture.findOrCreateDir("resources")
        PsiTestUtil.addSourceRoot(module, resourcesRoot, JavaResourceRootType.RESOURCE)
        Disposer.register(testRootDisposable) { PsiTestUtil.removeSourceRoot(module, resourcesRoot) }
    }

    /** Returns each page's route, followed by the name of the Markdown file it comes from (if any), e.g. "/about About.md". */
    private fun findPages(): List<String> {
        val file = myFixture.addFileToProject("Dummy.kt", "")
        return file.findPages().map { page -> "${page.route} ${(page.sourceElement as? PsiFile)?.name}" }
    }

    fun testMarkdownFilesArePages() {
        addResourcesRoot()
        myFixture.addFileToProject("resources/markdown/About.md", "# About")
        myFixture.addFileToProject("resources/markdown/blog/MyPost.md", "# My Post")

        assertThat(findPages()).containsExactly(
            "/about About.md",
            "/blog/my-post MyPost.md",
        )
    }

    fun testIndexFilesAreServedAtTheirFolder() {
        addResourcesRoot()
        myFixture.addFileToProject("resources/markdown/index.md", "# Home")
        myFixture.addFileToProject("resources/markdown/blog/Index.md", "# Blog")

        assertThat(findPages()).containsExactly(
            "/ index.md",
            "/blog/ Index.md",
        )
    }

    fun testFolderNamesAreUsedAsTheyAre() {
        addResourcesRoot()
        // Unlike the packages of Kotlin pages, these aren't converted to kebab-case
        myFixture.addFileToProject("resources/markdown/ourTeam/AboutUs.md", "# About us")

        assertThat(findPages()).containsExactly("/ourTeam/about-us AboutUs.md")
    }

    fun testMarkdownFilesAreNotPagesWithoutTheMarkdownPlugin() {
        registerKobwebProject(markdown = null)
        addResourcesRoot()
        myFixture.addFileToProject("resources/markdown/About.md", "# About")

        assertThat(findPages()).isEmpty()
    }

    fun testCustomMarkdownPathIsUsed() {
        registerKobwebProject(markdown = MarkdownBlock(markdownPath = "docs"))
        addResourcesRoot()
        myFixture.addFileToProject("resources/docs/About.md", "# About")
        myFixture.addFileToProject("resources/markdown/Old.md", "# Old")

        assertThat(findPages()).containsExactly("/about About.md")
    }

    fun testMarkdownPackageUnderThePagesPackageExtendsTheRoute() {
        registerKobwebProject(markdown = MarkdownBlock(defaultPackage = ".pages.articles"))
        addResourcesRoot()
        myFixture.addFileToProject("resources/markdown/About.md", "# About")

        assertThat(findPages()).containsExactly("/articles/about About.md")
    }

    fun testMarkdownFilesOutsideThePagesPackageAreNotPages() {
        registerKobwebProject(markdown = MarkdownBlock(defaultPackage = ".components.widgets"))
        addResourcesRoot()
        myFixture.addFileToProject("resources/markdown/Banner.md", "# Banner")

        assertThat(findPages()).isEmpty()
    }

    fun testCodeGeneratedFromMarkdownFilesIsReplacedByThem() {
        addResourcesRoot()
        myFixture.addFileToProject("resources/markdown/blog/MyPost.md", "# My Post")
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

        assertThat(findPages()).containsExactly("/blog/my-post MyPost.md")
    }
}
