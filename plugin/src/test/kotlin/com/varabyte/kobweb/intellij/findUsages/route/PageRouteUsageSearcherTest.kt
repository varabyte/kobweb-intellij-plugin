package com.varabyte.kobweb.intellij.findUsages.route

import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase
import com.varabyte.kobweb.intellij.test.util.findUsages
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.psiUtil.findDescendantOfType

class PageRouteUsageSearcherTest : KobwebApplicationTestCase() {
    private lateinit var homePage: KtNamedFunction
    private lateinit var blogPostPage: KtNamedFunction
    private lateinit var postPage: KtNamedFunction

    override fun onProjectCreated() {
        super.onProjectCreated()

        homePage = myFixture.addFileToProject(
            "pages/Index.kt",
            // language=kotlin
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            @Page
            @Composable
            fun HomePage() {
            }
            """.trimIndent()
        ).findDescendantOfType<KtNamedFunction>()!!

        blogPostPage = myFixture.addFileToProject(
            "pages/blog/Post.kt",
            // language=kotlin
            """
            package $TEST_GROUP.pages.blog

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            @Page
            @Composable
            fun BlogPostPage() {
            }
            """.trimIndent()
        ).findDescendantOfType<KtNamedFunction>()!!

        postPage = myFixture.addFileToProject(
            "pages/posts/Post.kt",
            // language=kotlin
            """
            package $TEST_GROUP.pages.posts

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            @Page("{}")
            @Composable
            fun PostPage() {
            }
            """.trimIndent()
        ).findDescendantOfType<KtNamedFunction>()!!

        myFixture.addFileToProject(
            "components/Nav.kt",
            // language=kotlin
            $$"""
            package $$TEST_GROUP.components

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.rememberPageContext
            import com.varabyte.kobweb.navigation.Anchor
            import com.varabyte.kobweb.silk.components.navigation.Link

            @Composable
            fun Nav(id: String) {
                Link("/")
                Link("/blog/post")
                Anchor("/blog/post#comments")
                Link("/posts/123")
                Link("/posts/$id")
                rememberPageContext().router.navigateTo("/posts/new")

                // Not routes
                println("/blog/post")
                Link("https://example.com/blog/post")
            }
            """.trimIndent()
        )
    }

    fun testStaticPageUsages() = runProjectTest {
        assertThat(project.findUsages(blogPostPage)).containsExactly(
            "Nav.kt: Anchor(\"[/blog/post]#comments\")",
            "Nav.kt: Link(\"[/blog/post]\")",
        )
    }

    fun testDynamicPageUsages() = runProjectTest {
        assertThat(project.findUsages(postPage)).containsExactly(
            "Nav.kt: Link(\"[/posts/123]\")",
            $$"Nav.kt: Link(\"[/posts/$id]\")",
            "Nav.kt: rememberPageContext().router.navigateTo(\"[/posts/new]\")",
        )
    }

    fun testRouteWithSeveralWordsInOneSegmentUsages() = runProjectTest {
        // IntelliJ indexes "release-notes" as two words, "release" and "notes", rather than as one
        val releaseNotesPage = myFixture.addFileToProject(
            "pages/ReleaseNotes.kt",
            // language=kotlin
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            @Page
            @Composable
            fun ReleaseNotesPage() {
            }
            """.trimIndent()
        ).findDescendantOfType<KtNamedFunction>()!!

        myFixture.addFileToProject(
            "components/Footer.kt",
            // language=kotlin
            """
            package $TEST_GROUP.components

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.silk.components.navigation.Link

            @Composable
            fun Footer() {
                Link("/release-notes")
            }
            """.trimIndent()
        )

        assertThat(project.findUsages(releaseNotesPage)).containsExactly(
            "Footer.kt: Link(\"[/release-notes]\")",
        )
    }

    fun testRouteWithoutWordsUsages() = runProjectTest {
        // "/" has no static segments to look up, so every string has to be checked
        assertThat(project.findUsages(homePage)).containsExactly(
            "Nav.kt: Link(\"[/]\")",
        )
    }

    fun testMarkdownLinkUsages() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        myFixture.addResource(
            "markdown/blog/Archive.md",
            """
            [Post](/blog/post)
            [Home](/)
            [Not a link to the post](/blog/post-2)
            """.trimIndent()
        )

        assertThat(project.findUsages(blogPostPage)).containsExactly(
            "Archive.md: [Post]([/blog/post])",
            "Nav.kt: Anchor(\"[/blog/post]#comments\")",
            "Nav.kt: Link(\"[/blog/post]\")",
        )
        assertThat(project.findUsages(homePage)).containsExactly(
            "Archive.md: [Home]([/])",
            "Nav.kt: Link(\"[/]\")",
        )
    }

    fun testMarkdownPageUsages() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        val aboutPage = myFixture.addResource("markdown/About.md", "# About")
        myFixture.addResource("markdown/Contact.md", "[About](/about)")
        myFixture.addFileToProject(
            "components/Footer.kt",
            // language=kotlin
            """
            package $TEST_GROUP.components

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.silk.components.navigation.Link

            @Composable
            fun Footer() {
                Link("/about")
            }
            """.trimIndent()
        )

        assertThat(project.findUsages(aboutPage)).containsExactly(
            "Contact.md: [About]([/about])",
            "Footer.kt: Link(\"[/about]\")",
        )
    }
}
