@file:Suppress("FunctionName", "LocalVariableName")

package com.varabyte.kobweb.intellij.inspections.route

import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.io.FileUtil
import com.intellij.testFramework.PsiTestUtil
import com.varabyte.kobweb.intellij.inspections.KobwebInspectionTestBase
import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.util.kobweb.KOBWEB_METADATA_MODULE
import org.jetbrains.jps.model.java.JavaResourceRootType

class UnknownRouteInspectionTest : KobwebInspectionTestBase() {
    override fun produceInspection() = UnknownRouteInspection()

    override fun setUp() {
        super.setUp()

        myFixture.addFileToProject(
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
        )

        myFixture.addFileToProject(
            "pages/posts/New.kt",
            // language=kotlin
            """
            package $TEST_GROUP.pages.posts

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            @Page
            @Composable
            fun NewPostPage() {
            }
            """.trimIndent()
        )
    }

    fun testRoutesThatLeadToNoPageAreFlagged() {
        doTest(
            """
            package $TEST_GROUP.components

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.navigation.Router
            import com.varabyte.kobweb.silk.components.navigation.Link

            @Composable
            fun Nav(router: Router) {
                Link("/blog/post")
                Link("/blog/post/")
                Link("<warning descr="This route doesn't correspond to any known page or public resource.">/blog/pots</warning>")
                router.navigateTo("<warning>/about</warning>?ref=nav")
            }
            """.trimIndent(),
        )
    }

    fun testRoutesWithUnknownSegmentsAreOnlyFlaggedIfNothingCouldMatch() {
        doTest(
            $$"""
            package $$TEST_GROUP.components

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.silk.components.navigation.Link

            @Composable
            fun Nav(id: String) {
                // "id" could be "new"
                Link("/posts/$id")
                Link("<warning>/pots/$id</warning>")
            }
            """.trimIndent(),
        )
    }

    fun testRoutesWithUnknownSegmentsMightLeadToPublicFiles() {
        val resourcesRoot = myFixture.addFileToProject("resources/public/images/cat.png", "")
            .virtualFile.parent.parent.parent
        PsiTestUtil.addSourceRoot(module, resourcesRoot, JavaResourceRootType.RESOURCE)
        Disposer.register(testRootDisposable) { PsiTestUtil.removeSourceRoot(module, resourcesRoot) }

        doTest(
            $$"""
            package $$TEST_GROUP.components

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.silk.components.graphics.Image

            @Composable
            fun Pictures(name: String) {
                // Could be a file in the "images" folder
                Image("/images/$name")
                Image("/images/$name.png")
                // Could be any file
                Image("/$name")
                Image("<warning>/imgs/$name</warning>")
            }
            """.trimIndent(),
        )
    }

    fun testCssUrlsAreChecked() {
        val resourcesRoot = myFixture.addFileToProject("resources/public/images/cat.png", "")
            .virtualFile.parent.parent.parent
        PsiTestUtil.addSourceRoot(module, resourcesRoot, JavaResourceRootType.RESOURCE)
        Disposer.register(testRootDisposable) { PsiTestUtil.removeSourceRoot(module, resourcesRoot) }

        doTest(
            """
            package $TEST_GROUP.components

            import com.varabyte.kobweb.compose.css.functions.url
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.backgroundImage

            val CatModifier = Modifier.backgroundImage(url("/images/cat.png"))
            val DogModifier = Modifier.backgroundImage(url("<warning>/images/dog.png</warning>"))

            // Not routes
            val SvgFilterUrl = url("#blur")
            val DataUrl = url("data:image/png;base64,AAAA")
            """.trimIndent(),
        )
    }

    fun testRoutesPassedThroughBasePathAreCheckedWhereTheResultIsUsed() {
        val resourcesRoot = myFixture.addFileToProject("resources/public/images/cat.png", "")
            .virtualFile.parent.parent.parent
        PsiTestUtil.addSourceRoot(module, resourcesRoot, JavaResourceRootType.RESOURCE)
        Disposer.register(testRootDisposable) { PsiTestUtil.removeSourceRoot(module, resourcesRoot) }

        doTest(
            """
            package $TEST_GROUP.components

            import com.varabyte.kobweb.compose.css.functions.url
            import com.varabyte.kobweb.navigation.BasePath
            import com.varabyte.kobweb.navigation.prependIf

            val CatUrl = url(BasePath.prependTo("/images/cat.png"))
            val DogUrl = url(BasePath.prependTo("<warning>/images/dog.png</warning>"))
            fun dogUrl(prepend: Boolean) = url(BasePath.prependIf(prepend, "<warning>/images/dog.png</warning>"))

            // BasePath doesn't care whether the route exists
            val DogPath = BasePath.prependTo("/images/dog.png")
            """.trimIndent(),
        )
    }

    fun testRoutesForwardedToRoutePathsAreChecked() {
        doTest(
            """
            package $TEST_GROUP.components

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.silk.components.navigation.Link

            @Composable
            private fun NavLink(path: String, text: String) {
                Link(path, text)
            }

            private fun log(message: String) {
                println(message)
            }

            @Composable
            fun Nav() {
                NavLink("/blog/post", "Post")
                NavLink("<warning>/blog/pots</warning>", "Typo")

                // Not a route
                log("/blog/pots")
            }
            """.trimIndent(),
        )
    }

    fun testRoutesForwardedThroughSeveralFunctionsAreChecked() {
        doTest(
            """
            package $TEST_GROUP.components

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.navigation.BasePath
            import com.varabyte.kobweb.silk.components.navigation.Link

            @Composable
            private fun NavLink(path: String) = Link(BasePath.prependTo(path))

            @Composable
            private fun FooterLink(path: String) {
                NavLink(path)
            }

            @Composable
            fun Footer() {
                FooterLink("/blog/post")
                FooterLink("<warning>/blog/pots</warning>")
            }
            """.trimIndent(),
        )
    }

    fun testRoutesForwardedByRecursiveFunctionsAreChecked() {
        doTest(
            """
            package $TEST_GROUP.components

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.silk.components.navigation.Link

            @Composable
            private fun NestedLink(path: String, depth: Int) {
                if (depth > 0) NestedLink(path, depth - 1) else Link(path)
            }

            @Composable
            fun Nav() {
                NestedLink("/blog/post", 3)
                NestedLink("<warning>/blog/pots</warning>", 3)
            }
            """.trimIndent(),
        )
    }

    fun testRoutesAreCheckedWhereTheirRedirectsLead() {
        myFixture.addFileToProject(
            ".kobweb/conf.yaml",
            // language=yaml
            """
            site:
              title: "Test"
            server:
              redirects:
                - from: "/old-post"
                  to: "/blog/post"
                - from: "/legacy/(.+)"
                  to: "/blog/$1"
                - from: "/gone"
                  to: "/missing"
            """.trimIndent()
        )

        doTest(
            $$"""
            package $$TEST_GROUP.components

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.silk.components.navigation.Link

            @Composable
            fun Nav(id: String) {
                Link("/old-post")
                // Like Kobweb, a trailing slash is removed if that makes the path lead somewhere
                Link("/old-post/")
                Link("/legacy/post")
                Link("<warning>/legacy/pots</warning>")
                Link("<warning>/gone</warning>")
                // "id" could be anything, and the redirect might send it somewhere that exists
                Link("/legacy/$id")
            }
            """.trimIndent(),
        )
    }

    fun testRoutesThatArentCheckedAreNotFlagged() {
        doTest(
            """
            package $TEST_GROUP.components

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.silk.components.navigation.Link

            @Composable
            fun Nav() {
                // Not a route
                Link("https://example.com/missing")
                // Relative route
                Link("missing")
                // API routes are served by the backend
                Link("/api/missing")
                // Not passed to a parameter that takes a route
                println("/missing")
            }
            """.trimIndent(),
        )
    }

    fun testPublicResourcesAreNotFlagged() {
        val resourcesRoot = myFixture.addFileToProject("resources/public/resume.pdf", "")
            .virtualFile.parent.parent
        // Files Kobweb generates are public files too
        myFixture.addFileToProject("resources/public/_kobweb/fonts/font.woff2", "")
        PsiTestUtil.addSourceRoot(module, resourcesRoot, JavaResourceRootType.RESOURCE)
        Disposer.register(testRootDisposable) { PsiTestUtil.removeSourceRoot(module, resourcesRoot) }

        doTest(
            """
            package $TEST_GROUP.components

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.silk.components.navigation.Link

            @Composable
            fun Nav() {
                Link("/resume.pdf")
                Link("/_kobweb/fonts/font.woff2")
                Link("<warning>/missing.pdf</warning>")
            }
            """.trimIndent(),
        )
    }

    fun testRoutesToMarkdownPagesAreNotFlagged() {
        registerKobwebProject(markdown = MarkdownBlock())
        val resourcesRoot = myFixture.addFileToProject("resources/markdown/about.md", "# About")
            .virtualFile.parent.parent
        PsiTestUtil.addSourceRoot(module, resourcesRoot, JavaResourceRootType.RESOURCE)
        Disposer.register(testRootDisposable) { PsiTestUtil.removeSourceRoot(module, resourcesRoot) }

        doTest(
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.silk.components.navigation.Link

            @Page
            @Composable
            fun HomePage() {
                Link("/about")
                Link("<warning>/contact</warning>")
            }
            """.trimIndent(),
        )
    }

    fun testDotSegmentsInPageRoutesAreResolvedLikeBrowsersDo() {
        doTest(
            """
            package $TEST_GROUP.components

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.silk.components.navigation.Link

            @Composable
            fun Nav() {
                Link("/posts/./new")
                Link("/blog/../posts/new")
                Link("/../posts/new")
                Link("<warning>/posts/../new</warning>")
            }
            """.trimIndent(),
        )
    }

    fun testDotSegmentsInPublicResourcesAreResolvedLikeBrowsersDo() {
        val resourcesRoot = myFixture.addFileToProject("resources/public/resume.pdf", "")
            .virtualFile.parent.parent
        myFixture.addFileToProject("resources/secret.txt", "")
        PsiTestUtil.addSourceRoot(module, resourcesRoot, JavaResourceRootType.RESOURCE)
        Disposer.register(testRootDisposable) { PsiTestUtil.removeSourceRoot(module, resourcesRoot) }

        doTest(
            """
            package $TEST_GROUP.components

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.silk.components.navigation.Link

            @Composable
            fun Nav() {
                Link("/./resume.pdf")
                // Browsers drop "missing/.." before requesting the file, so "missing" doesn't need to exist
                Link("/missing/../resume.pdf")
                // Browsers can't go above the root, so this is "/resume.pdf"
                Link("/../resume.pdf")
                // ...and this is "/secret.txt", which isn't in the public folder
                Link("<warning>/../secret.txt</warning>")
            }
            """.trimIndent(),
        )
    }

    fun testCustomPublicPathIsUsed() {
        registerKobwebProject(publicPath = "static")
        val resourcesRoot = myFixture.addFileToProject("resources/static/resume.pdf", "")
            .virtualFile.parent.parent
        myFixture.addFileToProject("resources/public/old.pdf", "")
        PsiTestUtil.addSourceRoot(module, resourcesRoot, JavaResourceRootType.RESOURCE)
        Disposer.register(testRootDisposable) { PsiTestUtil.removeSourceRoot(module, resourcesRoot) }

        doTest(
            """
            package $TEST_GROUP.components

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.silk.components.navigation.Link

            @Composable
            fun Nav() {
                Link("/resume.pdf")
                // Kobweb doesn't serve the default public folder when the project uses a different one
                Link("<warning>/old.pdf</warning>")
            }
            """.trimIndent(),
        )
    }

    fun testPublicFoldersOutsideResourcesAreFlagged() {
        // In a source root, not a resources root, so Kobweb wouldn't serve it
        myFixture.addFileToProject("public/resume.pdf", "")

        doTest(
            """
            package $TEST_GROUP.components

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.silk.components.navigation.Link

            @Composable
            fun Nav() {
                Link("<warning>/resume.pdf</warning>")
            }
            """.trimIndent(),
        )
    }

    fun testPublicResourcesFromKobwebLibrariesAreNotFlagged() {
        val libsDir = FileUtil.createTempDirectory("kobweb-libs", null)
        Disposer.register(testRootDisposable) { FileUtil.delete(libsDir) }
        // Built with a version of Kobweb that doesn't record the public path, so it's Kobweb's default
        libsDir.resolve("kobweb-lib/$KOBWEB_METADATA_MODULE").apply { parentFile.mkdirs() }
            .writeText("""{"kobwebVersion":"0.25.1"}""")
        libsDir.resolve("kobweb-lib/public/fonts/logo.woff2").apply { parentFile.mkdirs() }.writeText("")
        // Kobweb ignores public files in libraries that aren't Kobweb libraries
        libsDir.resolve("other-lib/public/other.woff2").apply { parentFile.mkdirs() }.writeText("")
        PsiTestUtil.addLibrary(testRootDisposable, module, "kobweb-lib", libsDir.path, "kobweb-lib")
        PsiTestUtil.addLibrary(testRootDisposable, module, "other-lib", libsDir.path, "other-lib")

        doTest(
            """
            package $TEST_GROUP.components

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.silk.components.navigation.Link

            @Composable
            fun Nav() {
                Link("/fonts/logo.woff2")
                Link("<warning>/other.woff2</warning>")
            }
            """.trimIndent(),
        )
    }

    fun testPublicResourcesFromKobwebLibrariesUseTheirOwnPublicPath() {
        val libsDir = FileUtil.createTempDirectory("kobweb-libs", null)
        Disposer.register(testRootDisposable) { FileUtil.delete(libsDir) }
        libsDir.resolve("kobweb-lib/$KOBWEB_METADATA_MODULE").apply { parentFile.mkdirs() }
            .writeText("""{"kobwebVersion":"0.26.0","group":"com.example.lib","publicPath":"static"}""")
        libsDir.resolve("kobweb-lib/static/fonts/logo.woff2").apply { parentFile.mkdirs() }.writeText("")
        // Not the library's public path, so Kobweb doesn't copy it into the site
        libsDir.resolve("kobweb-lib/public/fonts/other.woff2").apply { parentFile.mkdirs() }.writeText("")
        PsiTestUtil.addLibrary(testRootDisposable, module, "kobweb-lib", libsDir.path, "kobweb-lib")

        doTest(
            """
            package $TEST_GROUP.components

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.silk.components.navigation.Link

            @Composable
            fun Nav() {
                Link("/fonts/logo.woff2")
                Link("<warning>/fonts/other.woff2</warning>")
            }
            """.trimIndent(),
        )
    }

    fun testRoutePathParametersAreChecked() {
        doTest(
            """
            package $TEST_GROUP.components

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.RoutePath

            @Composable
            fun NavItem(@RoutePath target: String) {
            }

            @Composable
            fun PlannedNavItem(@RoutePath(mustExist = false) target: String) {
            }

            @Composable
            fun Nav() {
                NavItem("<warning>/missing</warning>")
                PlannedNavItem("/missing")
            }
            """.trimIndent(),
        )
    }

    fun testComparisonsAndAssignmentsWithRoutePathPropertiesAreChecked() {
        doTest(
            """
            package $TEST_GROUP.components

            import com.varabyte.kobweb.core.RoutePath

            class Routes {
                @RoutePath
                val knownPath = "/blog/post"

                // The getter describes the value being compared, and the setter the value being assigned
                @get:RoutePath(mustExist = false)
                @set:RoutePath(mustExist = true)
                var currentPath = "/blog/post"
            }

            fun check(routes: Routes) {
                println(routes.knownPath == "/blog/post")
                println(routes.knownPath == "<warning>/missing</warning>")
                println(routes.currentPath == "/missing")
                routes.currentPath = "/blog/post"
                routes.currentPath = "<warning>/missing</warning>"
            }
            """.trimIndent(),
        )
    }

    fun testPathsSetByRouteInterceptorsAreChecked() {
        // The version of Kobweb we test against doesn't annotate `RouteInterceptorScope.path` yet, but we recognize it
        // anyway
        doTest(
            """
            package $TEST_GROUP.components

            import com.varabyte.kobweb.navigation.Router

            fun interceptRoutes(router: Router) {
                router.addRouteInterceptor {
                    // The current path might not lead anywhere, but the one it's redirected to should
                    if (path == "/old/blog/post") {
                        path = "/blog/post"
                    }
                    if (path == "/old/missing") {
                        path = "<warning>/missing</warning>"
                    }
                }
            }
            """.trimIndent(),
        )
    }

    fun testInitialValuesOfRoutePathDeclarationsAreChecked() {
        doTest(
            """
            package $TEST_GROUP.components

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.RoutePath

            @RoutePath
            val blogPath = "/blog/post"

            @RoutePath
            val missingPath = "<warning>/missing</warning>"

            class Routes {
                // The setter describes values written into the property, which includes its initial value
                @get:RoutePath(mustExist = false)
                @set:RoutePath(mustExist = true)
                var currentPath = "<warning>/missing</warning>"
            }

            @Composable
            fun NavItem(@RoutePath target: String = "<warning>/missing</warning>") {
            }

            @Composable
            fun PlannedNavItem(@RoutePath(mustExist = false) target: String = "/missing") {
            }

            class NavEntry(
                @property:RoutePath val target: String = "<warning>/missing</warning>",
                @set:RoutePath var redirect: String = "<warning>/missing</warning>",
                val label: String = "/missing",
            )
            """.trimIndent(),
        )
    }
}
