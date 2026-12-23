@file:Suppress("FunctionName", "LocalVariableName")

package com.varabyte.kobweb.intellij.inlay

import org.intellij.lang.annotations.Language

class KobwebPageRouteInlayHintsProviderTest : KobwebInlayHintsTestBase() {
    override fun produceInlayProvider() = KobwebPageRouteInlayHintsProvider()

    private fun doTest(fileName: String, @Language("kotlin") code: String) {
        doTest(code, fileName = fileName)
    }

    fun testPageShowsRouteFromPackageAndFileName() = runProjectTest {
        doTest(
            "BlogPost.kt",
            """
            package $TEST_GROUP.pages.blog

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            @Page/*<# /blog/blog-post #>*/
            @Composable
            fun BlogPostPage() {
            }
            """.trimIndent()
        )
    }

    fun testIndexPageShowsParentRoute() = runProjectTest {
        doTest(
            "Index.kt",
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            @Page/*<# / #>*/
            @Composable
            fun HomePage() {
            }
            """.trimIndent()
        )
    }

    fun testPageShowsRouteWithOverride() = runProjectTest {
        doTest(
            "Post.kt",
            """
            package $TEST_GROUP.pages.posts

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            @Page("{}")/*<# /posts/{post} #>*/
            @Composable
            fun PostPage() {
            }
            """.trimIndent()
        )
    }

    fun testPageShowsRouteWithPackageMapping() = runProjectTest {
        myFixture.addFileToProject(
            "pages/users/PackageMapping.kt",
            // language=kotlin
            """
            @file:PackageMapping("{}")

            package $TEST_GROUP.pages.users

            import com.varabyte.kobweb.core.PackageMapping
            """.trimIndent()
        )

        doTest(
            "Posts.kt",
            """
            package $TEST_GROUP.pages.users

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            @Page/*<# /{users}/posts #>*/
            @Composable
            fun UserPostsPage() {
            }
            """.trimIndent()
        )
    }

    fun testInvalidPackageMappingsAreIgnored() = runProjectTest {
        myFixture.addFileToProject(
            "pages/team/PackageMapping.kt",
            // language=kotlin
            """
            @file:PackageMapping("our team")

            package $TEST_GROUP.pages.team

            import com.varabyte.kobweb.core.PackageMapping
            """.trimIndent()
        )

        doTest(
            "Members.kt",
            """
            package $TEST_GROUP.pages.team

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            @Page/*<# /team/members #>*/
            @Composable
            fun MembersPage() {
            }
            """.trimIndent()
        )
    }

    fun testLongRoutesAreNotTruncated() = runProjectTest {
        // IntelliJ truncates long inline hints, so this checks we use a position where it doesn't
        doTest(
            "ReleaseNotes.kt",
            """
            package $TEST_GROUP.pages.docs.guides.advanced

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            @Page("{}")/*<# /docs/guides/advanced/{release-notes} #>*/
            @Composable
            fun ReleaseNotesPage() {
            }
            """.trimIndent()
        )
    }

    fun testEscapeSequencesInRouteOverrideAreDecoded() = runProjectTest {
        doTest(
            "Team.kt",
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            @Page("our\u002Dteam")/*<# /our-team #>*/
            @Composable
            fun TeamPage() {
            }
            """.trimIndent()
        )
    }

    fun testHintIsShownAtEndOfLineWhenPageAnnotationSharesItsLine() = runProjectTest {
        doTest(
            "About.kt",
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            @Page @Composable/*<# /about #>*/
            fun AboutPage() {
            }
            """.trimIndent()
        )
    }

    fun testNoHintWhenOverrideIsTheFullRoute() = runProjectTest {
        doTest(
            "About.kt",
            """
            package $TEST_GROUP.pages.company

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            @Page("/about")
            @Composable
            fun AboutPage() {
            }
            """.trimIndent()
        )
    }

    fun testNoHintForPagesKobwebSkips() = runProjectTest {
        doTest(
            "Widget.kt",
            """
            package $TEST_GROUP.components

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            // Outside the pages package, without an absolute route override
            @Page
            @Composable
            fun WidgetPage() {
            }

            // Inferred dynamic segments are only allowed at the end
            @Page("/users/{}/posts")
            @Composable
            fun UserPostsPage() {
            }
            """.trimIndent()
        )
    }

    fun testNoHintWhenRouteOverrideIsNotALiteral() = runProjectTest {
        doTest(
            "Post.kt",
            """
            package $TEST_GROUP.pages.posts

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            const val POST_ROUTE = "{}"

            @Page(POST_ROUTE)
            @Composable
            fun PostPage() {
            }
            """.trimIndent()
        )
    }

    fun testNoHintForFunctionsThatAreNotPages() = runProjectTest {
        doTest(
            "About.kt",
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable

            @Composable
            fun AboutWidget() {
            }
            """.trimIndent()
        )
    }
}
