@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.util.kobweb.markdown

import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.util.Disposer
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiFile
import com.intellij.testFramework.PsiTestUtil
import com.intellij.testFramework.VfsTestUtil
import com.intellij.testFramework.fixtures.CodeInsightTestFixture
import com.varabyte.kobweb.intellij.model.MarkdownFolder
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase
import com.varabyte.kobweb.intellij.util.kobweb.route.findPages
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*

class MarkdownPagesTest : KobwebApplicationTestCase() {
    private fun runMarkdownTest(test: () -> Unit) = runProjectTest(markdownFolders = defaultMarkdownFolders) { test() }

    /** Returns each page's route, followed by the name of the Markdown file it comes from (if any), e.g. "/about About.md". */
    private fun CodeInsightTestFixture.findPages(): List<String> {
        val file = addFileToProject("Dummy.kt", "")
        return file.findPages().map { page -> "${page.route} ${(page.sourceElement as? PsiFile)?.name}" }
    }

    fun testMarkdownFilesArePages() = runMarkdownTest {
        myFixture.addResourceToProject("markdown/About.md", "# About")
        myFixture.addResourceToProject("markdown/blog/MyPost.md", "# My Post")

        assertThat(myFixture.findPages()).containsExactly(
            "/about About.md",
            "/blog/my-post MyPost.md",
        )
    }

    fun testIndexFilesAreServedAtTheirFolder() = runMarkdownTest {
        myFixture.addResourceToProject("markdown/index.md", "# Home")
        myFixture.addResourceToProject("markdown/blog/Index.md", "# Blog")

        assertThat(myFixture.findPages()).containsExactly(
            "/ index.md",
            "/blog/ Index.md",
        )
    }

    fun testFolderNamesAreUsedAsTheyAre() = runMarkdownTest {
        // Unlike the packages of Kotlin pages, these aren't converted to kebab-case. (Users are expected to name the
        // folder to exactly what they want, while Kotlin package names are much more limited to what they can express.)
        myFixture.addResourceToProject("markdown/ourTeam/AboutUs.md", "# About us")
        myFixture.addResourceToProject("markdown/hello_there/2024/MyPost.md", "# My Post")
        myFixture.addResourceToProject("markdown/blog-posts/MyPost.md", "# My Post")
        myFixture.addResourceToProject(
            "markdown/ourTeam/Contact.md",
            """
            ---
            routeOverride: info
            ---
            """.trimIndent()
        )

        assertThat(myFixture.findPages()).containsExactly(
            "/ourTeam/about-us AboutUs.md",
            "/hello_there/2024/my-post MyPost.md",
            "/blog-posts/my-post MyPost.md",
            "/ourTeam/info Contact.md",
        )
    }

    fun testMarkdownFilesAreNotPagesWithoutTheMarkdownPlugin() = runProjectTest(markdownFolders = null) {
        myFixture.addResourceToProject("markdown/About.md", "# About")

        assertThat(myFixture.findPages()).isEmpty()
    }

    fun testMarkdownFilesOutsideOfMarkdownFoldersAreNotPages() = runProjectTest(
        markdownFolders = listOf(myFixture.findOrCreateMarkdownFolder("docs", targetPackage = ".pages"))
    ) {
        myFixture.addResourceToProject("docs/About.md", "# About")
        myFixture.addResourceToProject("markdown/Old.md", "# Old")

        assertThat(myFixture.findPages()).containsExactly("/about About.md")
    }

    fun testTargetPackageUnderThePagesPackageExtendsTheRoute() = runProjectTest(
        markdownFolders = listOf(myFixture.findOrCreateMarkdownFolder("markdown", targetPackage = ".pages.articles"))
    ) {
        myFixture.addResourceToProject("markdown/About.md", "# About")

        assertThat(myFixture.findPages()).containsExactly("/articles/about About.md")
    }

    fun testMarkdownFilesOutsideThePagesPackageAreNotPages() = runProjectTest(
        markdownFolders = listOf(myFixture.findOrCreateMarkdownFolder("markdown", targetPackage = ".components.widgets"))
    ) {
        myFixture.addResourceToProject("markdown/Banner.md", "# Banner")

        assertThat(myFixture.findPages()).isEmpty()
    }

    fun testFoldersInsideTheTargetPackageCanLeadToThePagesPackage() = runProjectTest(
        markdownFolders = listOf(myFixture.findOrCreateMarkdownFolder("markdown-src", targetPackage = "."))
    ) {
        myFixture.addResourceToProject("markdown-src/pages/blog/MyPost.md", "# My Post")
        myFixture.addResourceToProject("markdown-src/components/Banner.md", "# Banner")

        assertThat(myFixture.findPages()).containsExactly("/blog/my-post MyPost.md")
    }

    fun testEachMarkdownFolderUsesItsOwnTargetPackage() = runProjectTest(
        markdownFolders = listOf(
            myFixture.findOrCreateMarkdownFolder("markdown", targetPackage = ".pages"),
            myFixture.findOrCreateMarkdownFolder("articles", targetPackage = ".pages.articles"),
        )
    ) {
        myFixture.addResourceToProject("markdown/About.md", "# About")
        myFixture.addResourceToProject("articles/First.md", "# First")

        assertThat(myFixture.findPages()).containsExactly(
            "/about About.md",
            "/articles/first First.md",
        )
    }

    fun testGeneratedMarkdownFilesInExcludedFoldersArePages() = runProjectTest(
        markdownFolders = listOf(
            MarkdownFolder("${myFixture.tempDirFixture.findOrCreateDir("build").url}/generated/markdown", ".pages")
        )
    ) {
        val buildDir = myFixture.tempDirFixture.findOrCreateDir("build")
        PsiTestUtil.addExcludedRoot(module, buildDir)
        Disposer.register(testRootDisposable) { PsiTestUtil.removeExcludedRoot(module, buildDir) }
        // Reused for both checks, since adding a file would refresh the pages by itself
        val kotlinFile = myFixture.addFileToProject("Dummy.kt", "")
        assertThat(kotlinFile.findPages()).isEmpty()

        // Simulate a build, which creates the folder and its files
        VfsTestUtil.createFile(
            buildDir,
            "generated/markdown/Listing.md",
            """
            ---
            routeOverride: /all-posts
            ---
            """.trimIndent()
        )

        assertThat(kotlinFile.findPages().map { it.route.toString() }).containsExactly("/all-posts")
    }

    fun testMarkdownFilesArePrioritizedOverTheirGeneratedCode() = runMarkdownTest {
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

    fun testMarkdownFilesArePrioritizedOverTheirGeneratedCodeIfTheirNamesAreNotValidInKotlin() = runMarkdownTest {
        myFixture.addResourceToProject("markdown/blog/my-post.md", "# My Post")
        myFixture.addResourceToProject("markdown/blog/2024-recap.md", "# 2024 Recap")
        // What Kobweb generates for the files above, which are part of the project after a build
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
        myFixture.addFileToProject(
            "generated/pages/blog/_2024Recap.kt",
            // language=kotlin
            """
            package $TEST_GROUP.pages.blog

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            @Page("/blog/2024-recap")
            @Composable
            fun _2024RecapPage() {
            }
            """.trimIndent()
        )

        assertThat(myFixture.findPages()).containsExactly(
            "/blog/my-post my-post.md",
            "/blog/2024-recap 2024-recap.md",
        )
    }

    fun testAbsoluteRouteOverrideReplacesTheWholeRoute() = runMarkdownTest {
        myFixture.addResourceToProject(
            "markdown/blog/MyPost.md",
            """
            ---
            title: My Post
            routeOverride: /articles/first
            ---

            # My Post
            """.trimIndent()
        )

        assertThat(myFixture.findPages()).containsExactly("/articles/first MyPost.md")
    }

    fun testRelativeRouteOverrideKeepsTheFolder() = runMarkdownTest {
        myFixture.addResourceToProject(
            "markdown/blog/MyPost.md",
            """
            ---
            routeOverride: "first"
            ---
            """.trimIndent()
        )

        assertThat(myFixture.findPages()).containsExactly("/blog/first MyPost.md")
    }

    fun testRouteOverrideEndingWithSlashKeepsTheSlug() = runMarkdownTest {
        myFixture.addResourceToProject(
            "markdown/blog/MyPost.md",
            """
            ---
            routeOverride: /articles/
            ---
            """.trimIndent()
        )
        myFixture.addResourceToProject(
            "markdown/blog/OtherPost.md",
            """
            ---
            routeOverride: drafts/
            ---
            """.trimIndent()
        )

        assertThat(myFixture.findPages()).containsExactly(
            "/articles/my-post MyPost.md",
            "/blog/drafts/other-post OtherPost.md",
        )
    }

    fun testIndexRouteOverrideIsServedAtTheFolder() = runMarkdownTest {
        myFixture.addResourceToProject(
            "markdown/blog/MyPost.md",
            """
            ---
            routeOverride: index
            ---
            """.trimIndent()
        )

        assertThat(myFixture.findPages()).containsExactly("/blog/ MyPost.md")
    }

    fun testDynamicRouteOverrideIsNamedAfterTheFile() = runMarkdownTest {
        myFixture.addResourceToProject(
            "markdown/blog/Post.md",
            """
            ---
            routeOverride: "{}"
            ---
            """.trimIndent()
        )

        assertThat(myFixture.findPages()).containsExactly("/blog/{post} Post.md")
    }

    fun testBlankRouteOverrideIsIgnored() = runMarkdownTest {
        myFixture.addResourceToProject(
            "markdown/blog/MyPost.md",
            """
            ---
            routeOverride:
            ---
            """.trimIndent()
        )

        assertThat(myFixture.findPages()).containsExactly("/blog/my-post MyPost.md")
    }

    fun testRouteOverrideOutsideOfFrontMatterIsIgnored() = runMarkdownTest {
        myFixture.addResourceToProject(
            "markdown/NotAtTheStart.md",
            """
            # Front matter example

            ---
            routeOverride: /ignored
            ---
            """.trimIndent()
        )
        myFixture.addResourceToProject(
            "markdown/NotClosed.md",
            """
            ---
            routeOverride: /ignored
            """.trimIndent()
        )

        assertThat(myFixture.findPages()).containsExactly(
            "/not-at-the-start NotAtTheStart.md",
            "/not-closed NotClosed.md",
        )
    }

    fun testEditingFrontMatterUpdatesTheRoute() = runMarkdownTest {
        val markdownFile = myFixture.addResourceToProject(
            "markdown/About.md",
            """
            ---
            routeOverride: /old
            ---
            """.trimIndent()
        )
        // Reused for both checks, since adding a file would refresh the pages by itself
        val kotlinFile = myFixture.addFileToProject("Dummy.kt", "")
        assertThat(kotlinFile.findPages().map { it.route.toString() }).containsExactly("/old")

        val document = myFixture.getDocument(markdownFile)
        WriteCommandAction.runWriteCommandAction(project) {
            document.setText(
                """
                ---
                routeOverride: /new
                ---
                """.trimIndent()
            )
            PsiDocumentManager.getInstance(project).commitDocument(document)
        }

        assertThat(kotlinFile.findPages().map { it.route.toString() }).containsExactly("/new")
    }

    fun testMarkdownFilesArePrioritizedOverTheirGeneratedCodeWithCustomFunctionName() = runMarkdownTest {
        myFixture.addResourceToProject(
            "markdown/blog/MyPost.md",
            """
            ---
            funName: FirstPostPage
            ---
            """.trimIndent()
        )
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
            fun FirstPostPage() {
            }
            """.trimIndent()
        )

        assertThat(myFixture.findPages()).containsExactly("/blog/my-post MyPost.md")
    }
}
