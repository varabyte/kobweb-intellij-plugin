@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.wizards.module

import com.varabyte.kobweb.intellij.util.kobweb.silk.SilkIconSet
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*

/**
 * Tests for [KobwebModuleWriter.writeApp].
 *
 * The first test writes out every file of an application with all options enabled. The tests after it each check only
 * what changes when one option is turned off.
 */
class KobwebAppWriterTest : KobwebModuleWriterTestCase() {
    fun testAppWithAllOptions() = runWriterTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent

        writeApp(
            rootDir,
            "site",
            KobwebAppOptions(
                group = "com.example.mysite",
                title = "My Site",
                useSilk = true,
                iconSet = SilkIconSet.FONT_AWESOME,
                useServer = true,
                useMarkdown = true,
                generateReadme = true,
                addSampleCode = true,
            ),
        )

        assertThat(textOf("site/build.gradle.kts")).isEqualTo(
            // language=kotlin
            """
            import com.varabyte.kobweb.gradle.application.util.configAsKobwebApplication

            plugins {
                alias(libs.plugins.kotlin.multiplatform)
                alias(libs.plugins.compose.compiler)
                alias(libs.plugins.kobweb.application)
                alias(libs.plugins.kobwebx.markdown)
            }

            group = "com.example.mysite"
            version = "1.0-SNAPSHOT"

            kobweb {
                app {
                    index {
                        description.set("Powered by Kobweb")
                    }
                }
            }

            kotlin {
                configAsKobwebApplication("mysite", includeServer = true)

                sourceSets {
                    commonMain.dependencies {
                        // Add shared dependencies between JS and JVM here
                    }
                    jsMain.dependencies {
                        implementation(libs.compose.runtime)
                        implementation(libs.compose.html.core)
                        implementation(libs.kobweb.core)
                        implementation(libs.kobweb.silk)
                        implementation(libs.silk.icons.fa)
                        implementation(libs.kobwebx.markdown)
                    }
                    jvmMain.dependencies {
                        compileOnly(libs.kobweb.api) // Provided by Kobweb backend at runtime
                    }
                }
            }

            """.trimIndent()
        )
        assertThat(textOf("site/.kobweb/conf.yaml")).isEqualTo(
            // language=yaml
            """
            site:
              title: "My Site"

            server:
              files:
                dev:
                  contentRoot: "build/processedResources/js/main/public"
                  script: "build/kotlin-webpack/js/developmentExecutable/mysite.js"
                  api: "build/libs/mysite.jar"
                prod:
                  script: "build/kotlin-webpack/js/productionExecutable/mysite.js"
                  siteRoot: ".kobweb/site"

              port: 8080

            """.trimIndent()
        )
        assertThat(textOf("site/.gitignore")).isEqualTo(
            """
            # Kobweb ignores
            .kobweb/*
            !.kobweb/conf.yaml

            """.trimIndent()
        )
        assertThat(textOf("site/src/jsMain/kotlin/com/example/mysite/AppEntry.kt")).isEqualTo(
            // language=kotlin
            """
            package com.example.mysite

            import androidx.compose.runtime.*
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.core.App
            import com.varabyte.kobweb.silk.SilkApp
            import com.varabyte.kobweb.silk.components.layout.Surface
            import com.varabyte.kobweb.silk.init.InitSilk
            import com.varabyte.kobweb.silk.init.InitSilkContext
            import com.varabyte.kobweb.silk.init.registerStyleBase
            import com.varabyte.kobweb.silk.style.common.SmoothColorStyle
            import com.varabyte.kobweb.silk.style.toModifier
            import org.jetbrains.compose.web.css.*

            @InitSilk
            fun initStyles(ctx: InitSilkContext) {
                ctx.stylesheet.registerStyleBase("html, body") { Modifier.fillMaxHeight() }
                ctx.stylesheet.registerStyleBase("body") {
                    @Suppress("SpellCheckingInspection")
                    Modifier
                        .fontFamily(
                            "-apple-system", "BlinkMacSystemFont", "Segoe UI", "Roboto", "Oxygen", "Ubuntu",
                            "Cantarell", "Fira Sans", "Droid Sans", "Helvetica Neue", "sans-serif"
                        )
                        .fontSize(18.px)
                        .lineHeight(1.5)
                }
            }

            @App
            @Composable
            fun AppEntry(content: @Composable () -> Unit) {
                SilkApp {
                    Surface(SmoothColorStyle.toModifier().fillMaxHeight()) {
                        content()
                    }
                }
            }

            """.trimIndent()
        )
        assertThat(textOf("site/src/jsMain/kotlin/com/example/mysite/components/layouts/PageLayout.kt")).isEqualTo(
            // language=kotlin
            """
            package com.example.mysite.components.layouts

            import androidx.compose.runtime.*
            import com.varabyte.kobweb.compose.foundation.layout.Column
            import com.varabyte.kobweb.compose.ui.Alignment
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.core.layout.Layout
            import org.jetbrains.compose.web.css.cssRem
            import com.example.mysite.components.sections.Header

            @Layout
            @Composable
            fun PageLayout(content: @Composable () -> Unit) {
                // TODO: Add any other parts that all your pages share, like a footer
                Column(Modifier.fillMaxSize()) {
                    Header()
                    Column(
                        Modifier.fillMaxWidth().padding(2.cssRem),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        content()
                    }
                }
            }

            """.trimIndent()
        )
        assertThat(textOf("site/src/jsMain/kotlin/com/example/mysite/components/sections/Header.kt")).isEqualTo(
            // language=kotlin
            """
            package com.example.mysite.components.sections

            import androidx.compose.runtime.*
            import com.varabyte.kobweb.compose.foundation.layout.Box
            import com.varabyte.kobweb.compose.ui.Alignment
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.core.AppGlobals
            import com.varabyte.kobweb.core.title
            import com.varabyte.kobweb.silk.components.text.SpanText
            import com.varabyte.kobweb.silk.style.CssStyle
            import com.varabyte.kobweb.silk.style.base
            import com.varabyte.kobweb.silk.style.toModifier
            import com.varabyte.kobweb.silk.theme.colors.palette.border
            import com.varabyte.kobweb.silk.theme.colors.palette.toPalette
            import org.jetbrains.compose.web.css.*
            import com.example.mysite.components.widgets.ColorModeButton

            val HeaderStyle = CssStyle.base {
                Modifier
                    .fillMaxWidth()
                    .padding(topBottom = 0.5.cssRem, leftRight = 1.cssRem)
                    .borderBottom(1.px, LineStyle.Solid, colorMode.toPalette().border)
            }

            @Composable
            fun Header() {
                Box(HeaderStyle.toModifier()) {
                    SpanText(AppGlobals.title, Modifier.align(Alignment.Center).fontSize(1.25.cssRem))
                    ColorModeButton(Modifier.align(Alignment.CenterEnd))
                }
            }

            """.trimIndent()
        )
        assertThat(textOf("site/src/jsMain/kotlin/com/example/mysite/components/widgets/ColorModeButton.kt")).isEqualTo(
            // language=kotlin
            """
            package com.example.mysite.components.widgets

            import androidx.compose.runtime.*
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.silk.components.forms.Button
            import com.varabyte.kobweb.silk.components.forms.ButtonSize
            import com.varabyte.kobweb.silk.components.forms.ButtonStyle
            import com.varabyte.kobweb.silk.components.icons.fa.FaMoon
            import com.varabyte.kobweb.silk.components.icons.fa.FaSun
            import com.varabyte.kobweb.silk.style.addVariantBase
            import com.varabyte.kobweb.silk.theme.colors.ColorMode
            import org.jetbrains.compose.web.css.*

            val CircleButtonVariant = ButtonStyle.addVariantBase {
                Modifier.padding(0.px).borderRadius(50.percent)
            }

            @Composable
            fun ColorModeButton(modifier: Modifier = Modifier) {
                var colorMode by ColorMode.currentState
                Button(
                    onClick = { colorMode = colorMode.opposite },
                    modifier,
                    variant = CircleButtonVariant,
                    size = ButtonSize.SM,
                ) {
                    if (colorMode.isLight) FaMoon() else FaSun()
                }
            }

            """.trimIndent()
        )
        assertThat(textOf("site/src/jsMain/kotlin/com/example/mysite/pages/Index.kt")).isEqualTo(
            // language=kotlin
            """
            package com.example.mysite.pages

            import androidx.compose.runtime.*
            import com.varabyte.kobweb.api.api
            import com.varabyte.kobweb.browser.http.bodyAsBytes
            import com.varabyte.kobweb.browser.http.bodyOf
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout
            import com.varabyte.kobweb.silk.components.navigation.Link
            import kotlinx.browser.window
            import org.jetbrains.compose.web.dom.P
            import org.jetbrains.compose.web.dom.Text

            @Page
            @Layout(".components.layouts.PageLayout")
            @Composable
            fun HomePage() {
                LaunchedEffect(Unit) {
                    // TODO: This is provided as a minimal API example. Delete it and `src/jvmMain/.../api/Hello.kt`
                    //  once you're ready to start writing your own endpoints.
                    // Check the console in your browser's dev tools after you visit this page.
                    console.log(window.api.query("hello", bodyOf("Kobweb")).bodyAsBytes().decodeToString())
                }

                // TODO: Replace the following with your own content
                P { Text("THIS PAGE INTENTIONALLY LEFT BLANK") }
                Link("/about", "About")
            }

            """.trimIndent()
        )
        assertThat(textOf("site/src/jvmMain/kotlin/com/example/mysite/api/Hello.kt")).isEqualTo(
            // language=kotlin
            $$"""
            package com.example.mysite.api

            import com.varabyte.kobweb.api.Api
            import com.varabyte.kobweb.api.ApiContext
            import com.varabyte.kobweb.api.http.bodyOf
            import com.varabyte.kobweb.api.http.text

            // TODO: This is provided as a minimal API example. Delete it and its call in `src/jsMain/.../pages/Index.kt`
            //  once you're ready to start writing your own endpoints.

            /**
             * Sends a greeting back to the caller.
             *
             * If the request sends any text in the body, that's used as the name. (A real application should send structured data
             * like JSON instead.)
             */
            @Api
            suspend fun hello(ctx: ApiContext) {
                val name = ctx.req.body?.text() ?: "world"
                ctx.res.body = bodyOf("Hello, $name!")
            }

            """.trimIndent()
        )
        assertThat(textOf("site/src/jsMain/resources/markdown/About.md")).isEqualTo(
            // language=Markdown
            """
            ---
            title: About
            layout: .components.layouts.PageLayout
            ---

            # About

            This page is written in Markdown. Kobweb converts it into a page at `/about`.

            """.trimIndent()
        )
        assertThat(textOf("site/README.md")).isEqualTo(
            // language=Markdown
            """
            # site

            A Kobweb application. To run it, open a terminal in this folder and type

            ```bash
            $ kobweb run
            ```

            and then visit http://localhost:8080.

            (See https://kobweb.varabyte.com/docs/getting-started/getting-kobweb for how to install the `kobweb` command.)

            Its code goes in these places:

            * `src/jsMain/`
              * `kotlin/com/example/mysite/`
                * `components/`: layouts, sections, and widgets
                  (see https://kobweb.varabyte.com/docs/concepts/foundation/project-structure#components-and-pages)
                * `pages/`: pages
                  (see https://kobweb.varabyte.com/docs/concepts/foundation/routing#page)
                * `AppEntry.kt`: the `@App` function that wraps every page
              * `resources/`
                * `public/`: files served as is, like images and the favicon
                * `markdown/`: Markdown files, which get converted into pages
                  (see https://kobweb.varabyte.com/docs/concepts/foundation/markdown)
            * `src/jvmMain/`
              * `kotlin/com/example/mysite/`
                * `api/`: API routes
                  (see https://kobweb.varabyte.com/docs/concepts/server/fullstack#define-api-routes)
            * `.kobweb/conf.yaml`: the site's title and server settings

            """.trimIndent()
        )
        assertThat(exists("site/src/jsMain/resources/public/favicon.ico")).isTrue()
        assertThat(textOf("settings.gradle.kts")).isEqualTo(
            // language=kotlin
            """
            rootProject.name = "mysite"
            include(":site")

            """.trimIndent()
        )
        // Declared at the root so that modules share one copy of the Kotlin Gradle plugin
        assertThat(textOf("build.gradle.kts")).isEqualTo(
            // language=kotlin
            """
            plugins {
                alias(libs.plugins.kotlin.multiplatform) apply false
            }

            """.trimIndent()
        )
    }

    fun testAppWithoutSilk() = runWriterTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent

        writeApp(
            rootDir,
            "site",
            KobwebAppOptions(
                group = "com.example.mysite",
                title = "My Site",
                useSilk = false,
                iconSet = null,
                useServer = true,
                useMarkdown = true,
                generateReadme = true,
                addSampleCode = true,
            ),
        )

        assertThat(textOf("site/build.gradle.kts")).contains("// implementation(libs.kobweb.silk)")
        val kotlinDir = "site/src/jsMain/kotlin/com/example/mysite"
        // Without Silk, these files are written quite differently, so they're spelled out in full
        assertThat(textOf("$kotlinDir/AppEntry.kt")).isEqualTo(
            // language=kotlin
            """
            package com.example.mysite

            import androidx.compose.runtime.*
            import com.varabyte.kobweb.core.App
            import com.varabyte.kobweb.core.KobwebApp
            import org.jetbrains.compose.web.css.*

            object AppStyleSheet : StyleSheet() {
                init {
                    "body" style {
                        @Suppress("SpellCheckingInspection")
                        fontFamily(
                            "-apple-system", "BlinkMacSystemFont", "Segoe UI", "Roboto", "Oxygen", "Ubuntu",
                            "Cantarell", "Fira Sans", "Droid Sans", "Helvetica Neue", "sans-serif"
                        )
                        fontSize(18.px)
                        lineHeight("1.5")
                    }
                }
            }

            @App
            @Composable
            fun AppEntry(content: @Composable () -> Unit) {
                KobwebApp {
                    Style(AppStyleSheet)
                    content()
                }
            }

            """.trimIndent()
        )
        assertThat(textOf("$kotlinDir/components/layouts/PageLayout.kt")).isEqualTo(
            // language=kotlin
            """
            package com.example.mysite.components.layouts

            import androidx.compose.runtime.*
            import com.varabyte.kobweb.core.layout.Layout
            import org.jetbrains.compose.web.css.*
            import org.jetbrains.compose.web.dom.Div
            import com.example.mysite.components.sections.Header

            @Layout
            @Composable
            fun PageLayout(content: @Composable () -> Unit) {
                // TODO: Add any other parts that all your pages share, like a footer
                Div(attrs = {
                    style {
                        display(DisplayStyle.Flex)
                        flexDirection(FlexDirection.Column)
                        minHeight(100.vh)
                    }
                }) {
                    Header()
                    Div(attrs = {
                        style {
                            display(DisplayStyle.Flex)
                            flexDirection(FlexDirection.Column)
                            alignItems(AlignItems.Center)
                            padding(2.cssRem)
                        }
                    }) {
                        content()
                    }
                }
            }

            """.trimIndent()
        )
        assertThat(textOf("$kotlinDir/components/sections/Header.kt")).isEqualTo(
            // language=kotlin
            """
            package com.example.mysite.components.sections

            import androidx.compose.runtime.*
            import com.varabyte.kobweb.core.AppGlobals
            import com.varabyte.kobweb.core.title
            import org.jetbrains.compose.web.css.*
            import org.jetbrains.compose.web.dom.Div
            import org.jetbrains.compose.web.dom.Text

            @Composable
            fun Header() {
                Div(attrs = {
                    style {
                        textAlign("center")
                        fontSize(1.25.cssRem)
                        padding(0.5.cssRem, 1.cssRem)
                        property("border-bottom", "1px solid black")
                    }
                }) {
                    Text(AppGlobals.title)
                }
            }

            """.trimIndent()
        )
        assertThat(exists("$kotlinDir/components/widgets")).isFalse()
        assertThat(textOf("$kotlinDir/pages/Index.kt")).contains("import com.varabyte.kobweb.navigation.Anchor")
        assertThat(textOf("$kotlinDir/pages/Index.kt")).contains("Anchor(\"/about\") { Text(\"About\") }")
        assertThat(textOf("$kotlinDir/pages/Index.kt")).doesNotContain("silk")
    }

    fun testAppWithoutMarkdown() = runWriterTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent

        writeApp(
            rootDir,
            "site",
            KobwebAppOptions(
                group = "com.example.mysite",
                title = "My Site",
                useSilk = true,
                iconSet = null,
                useServer = true,
                useMarkdown = false,
                generateReadme = true,
                addSampleCode = true,
            ),
        )

        assertThat(textOf("site/build.gradle.kts")).contains("// alias(libs.plugins.kobwebx.markdown)")
        assertThat(textOf("site/build.gradle.kts")).contains("// implementation(libs.kobwebx.markdown)")
        assertThat(exists("site/src/jsMain/resources/markdown")).isFalse()
        assertThat(textOf("site/src/jsMain/kotlin/com/example/mysite/pages/Index.kt")).doesNotContain("/about")
        assertThat(textOf("site/README.md")).doesNotContain("markdown/")
    }

    fun testAppWithoutServer() = runWriterTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent

        writeApp(
            rootDir,
            "site",
            KobwebAppOptions(
                group = "com.example.mysite",
                title = "My Site",
                useSilk = true,
                iconSet = null,
                useServer = false,
                useMarkdown = true,
                generateReadme = true,
                addSampleCode = true,
            ),
        )

        assertThat(textOf("site/build.gradle.kts")).contains("configAsKobwebApplication(\"mysite\")")
        assertThat(textOf("site/build.gradle.kts")).doesNotContain("commonMain")
        assertThat(textOf("site/build.gradle.kts")).doesNotContain("jvmMain")
        assertThat(exists("site/src/jvmMain")).isFalse()
        assertThat(textOf("site/src/jsMain/kotlin/com/example/mysite/pages/Index.kt"))
            .doesNotContain("import com.varabyte.kobweb.api")
        assertThat(textOf("site/src/jsMain/kotlin/com/example/mysite/pages/Index.kt")).doesNotContain("LaunchedEffect")
        assertThat(textOf("site/README.md")).doesNotContain("jvmMain")
    }

    fun testAppWithoutSampleCode() = runWriterTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent

        writeApp(
            rootDir,
            "site",
            KobwebAppOptions(
                group = "com.example.mysite",
                title = "My Site",
                useSilk = true,
                iconSet = null,
                useServer = true,
                useMarkdown = true,
                generateReadme = true,
                addSampleCode = false,
            ),
        )

        val kotlinDir = "site/src/jsMain/kotlin/com/example/mysite"
        assertThat(exists("$kotlinDir/AppEntry.kt")).isTrue()
        assertThat(exists("$kotlinDir/components/layouts")).isFalse()
        assertThat(exists("$kotlinDir/components/sections")).isFalse()
        assertThat(exists("$kotlinDir/components/widgets")).isFalse()
        assertThat(exists("$kotlinDir/pages/Index.kt")).isFalse()
        assertThat(exists("site/src/jsMain/resources/markdown/About.md")).isFalse()
        assertThat(exists("site/src/jsMain/resources/public/favicon.ico")).isFalse()
        assertThat(exists("site/src/jvmMain/kotlin/com/example/mysite/api/Hello.kt")).isFalse()
        // The folders are still created, so users can see where each kind of code goes
        assertThat(exists("$kotlinDir/components")).isTrue()
        assertThat(exists("$kotlinDir/pages")).isTrue()
        assertThat(exists("site/src/jsMain/resources/public")).isTrue()
        assertThat(exists("site/src/jsMain/resources/markdown")).isTrue()
        assertThat(exists("site/src/jvmMain/kotlin/com/example/mysite/api")).isTrue()
    }

    fun testAppWithoutReadme() = runWriterTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent

        writeApp(
            rootDir,
            "site",
            KobwebAppOptions(
                group = "com.example.mysite",
                title = "My Site",
                useSilk = true,
                iconSet = null,
                useServer = true,
                useMarkdown = true,
                generateReadme = false,
                addSampleCode = true,
            ),
        )

        assertThat(exists("site/README.md")).isFalse()
    }

    fun testAppColorModeButtonUsesMaterialSymbols() = runWriterTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent

        writeApp(
            rootDir,
            "site",
            KobwebAppOptions(
                group = "com.example.mysite",
                title = "My Site",
                useSilk = true,
                iconSet = SilkIconSet.MATERIAL_SYMBOLS,
                useServer = false,
                useMarkdown = false,
                generateReadme = false,
                addSampleCode = true,
            ),
        )

        val buttonText = textOf("site/src/jsMain/kotlin/com/example/mysite/components/widgets/ColorModeButton.kt")
        assertThat(buttonText).contains(
            // language=kotlin
            """
            import com.varabyte.kobweb.silk.components.icons.ms.MsDarkMode
            import com.varabyte.kobweb.silk.components.icons.ms.MsLightMode
            """.trimIndent()
        )
        assertThat(buttonText).contains("if (colorMode.isLight) MsDarkMode() else MsLightMode()")
    }

    fun testAppColorModeButtonUsesLucide() = runWriterTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent

        writeApp(
            rootDir,
            "site",
            KobwebAppOptions(
                group = "com.example.mysite",
                title = "My Site",
                useSilk = true,
                iconSet = SilkIconSet.LUCIDE,
                useServer = false,
                useMarkdown = false,
                generateReadme = false,
                addSampleCode = true,
            ),
        )

        val buttonText = textOf("site/src/jsMain/kotlin/com/example/mysite/components/widgets/ColorModeButton.kt")
        assertThat(buttonText).contains(
            // language=kotlin
            """
            import com.varabyte.kobweb.silk.components.icons.lucide.LucideMoon
            import com.varabyte.kobweb.silk.components.icons.lucide.LucideSun
            """.trimIndent()
        )
        assertThat(buttonText).contains("if (colorMode.isLight) LucideMoon() else LucideSun()")
    }

    fun testAppColorModeButtonWithoutIconSetUsesSilkIcons() = runWriterTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent

        writeApp(
            rootDir,
            "site",
            KobwebAppOptions(
                group = "com.example.mysite",
                title = "My Site",
                useSilk = true,
                iconSet = null,
                useServer = false,
                useMarkdown = false,
                generateReadme = false,
                addSampleCode = true,
            ),
        )

        val buttonText = textOf("site/src/jsMain/kotlin/com/example/mysite/components/widgets/ColorModeButton.kt")
        assertThat(buttonText).contains(
            // language=kotlin
            """
            import com.varabyte.kobweb.silk.components.icons.MoonIcon
            import com.varabyte.kobweb.silk.components.icons.SunIcon
            """.trimIndent()
        )
        assertThat(buttonText).contains("if (colorMode.isLight) MoonIcon() else SunIcon()")
    }

    fun testAppTitleIsEscapedInConfYaml() = runWriterTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent

        writeApp(
            rootDir,
            "site",
            KobwebAppOptions(
                group = "com.example.mysite",
                title = """Say "Hi" to C:\Users""",
                useSilk = true,
                iconSet = null,
                useServer = false,
                useMarkdown = false,
                generateReadme = false,
                addSampleCode = false,
            ),
        )

        assertThat(textOf("site/.kobweb/conf.yaml")).contains("""title: "Say \"Hi\" to C:\\Users"""")
    }
}
