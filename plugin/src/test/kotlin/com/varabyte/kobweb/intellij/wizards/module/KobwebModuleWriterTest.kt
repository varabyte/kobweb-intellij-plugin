@file:Suppress("FunctionName", "SameParameterValue")

package com.varabyte.kobweb.intellij.wizards.module

import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.varabyte.kobweb.intellij.util.kobweb.silk.SilkIconSet
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*

class KobwebModuleWriterTest : BasePlatformTestCase() {
    private fun writeApp(rootDir: VirtualFile, moduleDir: String, options: KobwebAppOptions) {
        WriteCommandAction.runWriteCommandAction(project) {
            KobwebModuleWriter(project, rootDir, versionOverrides = emptyMap()).writeApp(moduleDir, options)
        }
    }

    private fun writeLibrary(rootDir: VirtualFile, moduleDir: String, options: KobwebLibraryOptions) {
        WriteCommandAction.runWriteCommandAction(project) {
            KobwebModuleWriter(project, rootDir, versionOverrides = emptyMap()).writeLibrary(moduleDir, options)
        }
    }

    private fun writeWorker(rootDir: VirtualFile, moduleDir: String, options: KobwebWorkerOptions) {
        WriteCommandAction.runWriteCommandAction(project) {
            KobwebModuleWriter(project, rootDir, versionOverrides = emptyMap()).writeWorker(moduleDir, options)
        }
    }

    private fun addAsDependency(
        rootDir: VirtualFile,
        moduleDir: String,
        dependentDirs: List<String>,
        includeJvm: Boolean,
    ): List<String> =
        WriteCommandAction.runWriteCommandAction<List<String>>(project) {
            KobwebModuleWriter(project, rootDir, versionOverrides = emptyMap()).addAsDependency(moduleDir, dependentDirs, includeJvm)
        }

    private fun exists(path: String) = myFixture.findFileInTempDir(path) != null

    /** The text of a file, including changes that haven't been saved to disk yet. */
    private fun textOf(path: String): String {
        val file = myFixture.findFileInTempDir(path) ?: error("No file at $path")
        return FileDocumentManager.getInstance().getDocument(file)!!.text
    }

    fun testAppWithSilkMarkdownAndSampleCode() {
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
                useServer = false,
                useMarkdown = true,
                generateReadme = true,
                addSampleCode = true,
            ),
        )

        assertThat(textOf("site/build.gradle.kts")).isEqualTo(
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
                configAsKobwebApplication("mysite")

                sourceSets {
                    jsMain.dependencies {
                        implementation(libs.compose.runtime)
                        implementation(libs.compose.html.core)
                        implementation(libs.kobweb.core)
                        implementation(libs.kobweb.silk)
                        implementation(libs.silk.icons.fa)
                        implementation(libs.kobwebx.markdown)
                    }
                }
            }

            """.trimIndent()
        )
        assertThat(textOf("site/.kobweb/conf.yaml")).isEqualTo(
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
            """
            package com.example.mysite.pages

            import androidx.compose.runtime.*
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout
            import com.varabyte.kobweb.silk.components.navigation.Link
            import org.jetbrains.compose.web.dom.P
            import org.jetbrains.compose.web.dom.Text

            @Page
            @Layout(".components.layouts.PageLayout")
            @Composable
            fun HomePage() {
                // TODO: Replace the following with your own content
                P { Text("THIS PAGE INTENTIONALLY LEFT BLANK") }
                Link("/about", "About")
            }

            """.trimIndent()
        )
        assertThat(textOf("site/src/jsMain/resources/markdown/About.md")).isEqualTo(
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
            * `.kobweb/conf.yaml`: the site's title and server settings

            """.trimIndent()
        )
        assertThat(exists("site/src/jsMain/resources/public/favicon.ico")).isTrue()
        assertThat(exists("site/src/jsMain/kotlin/com/example/mysite/components")).isTrue()
        assertThat(exists("site/src/jvmMain")).isFalse()
        assertThat(textOf("settings.gradle.kts")).isEqualTo(
            """
            rootProject.name = "mysite"
            include(":site")

            """.trimIndent()
        )
        // Declared at the root so that modules share one copy of the Kotlin Gradle plugin
        assertThat(textOf("build.gradle.kts")).isEqualTo(
            """
            plugins {
                alias(libs.plugins.kotlin.multiplatform) apply false
            }

            """.trimIndent()
        )
    }

    fun testAppSampleCodeWithoutSilk() {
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
                useServer = false,
                useMarkdown = true,
                generateReadme = false,
                addSampleCode = true,
            ),
        )

        assertThat(textOf("site/src/jsMain/kotlin/com/example/mysite/components/layouts/PageLayout.kt")).isEqualTo(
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
        assertThat(textOf("site/src/jsMain/kotlin/com/example/mysite/components/sections/Header.kt")).isEqualTo(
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
        assertThat(exists("site/src/jsMain/kotlin/com/example/mysite/components/widgets")).isFalse()
        assertThat(textOf("site/src/jsMain/kotlin/com/example/mysite/pages/Index.kt")).isEqualTo(
            """
            package com.example.mysite.pages

            import androidx.compose.runtime.*
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout
            import com.varabyte.kobweb.navigation.Anchor
            import org.jetbrains.compose.web.dom.P
            import org.jetbrains.compose.web.dom.Text

            @Page
            @Layout(".components.layouts.PageLayout")
            @Composable
            fun HomePage() {
                // TODO: Replace the following with your own content
                P { Text("THIS PAGE INTENTIONALLY LEFT BLANK") }
                Anchor("/about") { Text("About") }
            }

            """.trimIndent()
        )
    }

    fun testAppSampleCodeWithServerCallsHelloApi() {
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
                useMarkdown = false,
                generateReadme = false,
                addSampleCode = true,
            ),
        )

        assertThat(textOf("site/src/jvmMain/kotlin/com/example/mysite/api/Hello.kt")).isEqualTo(
            $$"""
            package com.example.mysite.api

            import com.varabyte.kobweb.api.Api
            import com.varabyte.kobweb.api.ApiContext
            import com.varabyte.kobweb.api.http.bodyOf
            import com.varabyte.kobweb.api.http.text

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
        assertThat(textOf("site/src/jsMain/kotlin/com/example/mysite/pages/Index.kt")).isEqualTo(
            """
            package com.example.mysite.pages

            import androidx.compose.runtime.*
            import com.varabyte.kobweb.api.api
            import com.varabyte.kobweb.browser.http.bodyAsBytes
            import com.varabyte.kobweb.browser.http.bodyOf
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout
            import kotlinx.browser.window
            import org.jetbrains.compose.web.dom.P
            import org.jetbrains.compose.web.dom.Text

            @Page
            @Layout(".components.layouts.PageLayout")
            @Composable
            fun HomePage() {
                LaunchedEffect(Unit) {
                    // Calls the API endpoint in `src/jvmMain/.../api/Hello.kt`
                    // Check the console in your browser's dev tools after you visit this page.
                    console.log(window.api.query("hello", bodyOf("Kobweb")).bodyAsBytes().decodeToString())
                }

                // TODO: Replace the following with your own content
                P { Text("THIS PAGE INTENTIONALLY LEFT BLANK") }
            }

            """.trimIndent()
        )
    }

    fun testAppColorModeButtonUsesMaterialSymbols() {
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

        assertThat(textOf("site/src/jsMain/kotlin/com/example/mysite/components/widgets/ColorModeButton.kt")).isEqualTo(
            """
            package com.example.mysite.components.widgets

            import androidx.compose.runtime.*
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.silk.components.forms.Button
            import com.varabyte.kobweb.silk.components.forms.ButtonSize
            import com.varabyte.kobweb.silk.components.forms.ButtonStyle
            import com.varabyte.kobweb.silk.components.icons.ms.MsDarkMode
            import com.varabyte.kobweb.silk.components.icons.ms.MsLightMode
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
                    if (colorMode.isLight) MsDarkMode() else MsLightMode()
                }
            }

            """.trimIndent()
        )
    }

    fun testAppColorModeButtonUsesLucide() {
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

        assertThat(textOf("site/src/jsMain/kotlin/com/example/mysite/components/widgets/ColorModeButton.kt")).isEqualTo(
            """
            package com.example.mysite.components.widgets

            import androidx.compose.runtime.*
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.silk.components.forms.Button
            import com.varabyte.kobweb.silk.components.forms.ButtonSize
            import com.varabyte.kobweb.silk.components.forms.ButtonStyle
            import com.varabyte.kobweb.silk.components.icons.lucide.LucideMoon
            import com.varabyte.kobweb.silk.components.icons.lucide.LucideSun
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
                    if (colorMode.isLight) LucideMoon() else LucideSun()
                }
            }

            """.trimIndent()
        )
    }

    fun testAppColorModeButtonWithoutIconSetUsesSilkIcons() {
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

        assertThat(textOf("site/src/jsMain/kotlin/com/example/mysite/components/widgets/ColorModeButton.kt")).isEqualTo(
            """
            package com.example.mysite.components.widgets

            import androidx.compose.runtime.*
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.silk.components.forms.Button
            import com.varabyte.kobweb.silk.components.forms.ButtonSize
            import com.varabyte.kobweb.silk.components.forms.ButtonStyle
            import com.varabyte.kobweb.silk.components.icons.MoonIcon
            import com.varabyte.kobweb.silk.components.icons.SunIcon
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
                    if (colorMode.isLight) MoonIcon() else SunIcon()
                }
            }

            """.trimIndent()
        )
    }

    fun testAppTitleIsEscapedInConfYaml() {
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

    fun testAppWithServerButWithoutSilkMarkdownOrSampleCode() {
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
                useMarkdown = false,
                generateReadme = false,
                addSampleCode = false,
            ),
        )

        assertThat(textOf("site/build.gradle.kts")).isEqualTo(
            """
            import com.varabyte.kobweb.gradle.application.util.configAsKobwebApplication

            plugins {
                alias(libs.plugins.kotlin.multiplatform)
                alias(libs.plugins.compose.compiler)
                alias(libs.plugins.kobweb.application)
                // alias(libs.plugins.kobwebx.markdown)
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
                        // implementation(libs.kobweb.silk)
                        // implementation(libs.kobwebx.markdown)
                    }
                    jvmMain.dependencies {
                        compileOnly(libs.kobweb.api) // Provided by Kobweb backend at runtime
                    }
                }
            }

            """.trimIndent()
        )
        assertThat(textOf("site/src/jsMain/kotlin/com/example/mysite/AppEntry.kt")).isEqualTo(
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
        assertThat(exists("site/src/jsMain/kotlin/com/example/mysite/pages/Index.kt")).isFalse()
        assertThat(exists("site/src/jsMain/kotlin/com/example/mysite/pages")).isTrue()
        assertThat(exists("site/src/jsMain/resources/public/favicon.ico")).isFalse()
        assertThat(exists("site/src/jsMain/resources/markdown")).isFalse()
        assertThat(exists("site/src/jvmMain/kotlin/com/example/mysite/api")).isTrue()
        assertThat(exists("site/src/jvmMain/kotlin/com/example/mysite/api/Hello.kt")).isFalse()
        assertThat(exists("site/README.md")).isFalse()
    }

    fun testLibraryIsAddedToKobwebBuild() {
        val rootDir = myFixture.addFileToProject(
            "settings.gradle.kts",
            """
            rootProject.name = "mysite"

            include(":site")
            """.trimIndent()
        ).virtualFile.parent
        myFixture.addFileToProject(
            "gradle/libs.versions.toml",
            """
            [versions]
            kobweb = "0.24.0"

            [libraries]
            core = { module = "com.varabyte.kobweb:kobweb-core", version.ref = "kobweb" }

            [plugins]
            kobweb-application = { id = "com.varabyte.kobweb.application", version.ref = "kobweb" }
            """.trimIndent()
        )

        WriteCommandAction.runWriteCommandAction(project) {
            KobwebModuleWriter(
                project,
                rootDir,
                // Override the versions that come from the real template. Otherwise, we would need to keep updating
                // tests every time new Kobweb versions are released. These versions are so far in the future we
                // never expect to hit them.
                versionOverrides = mapOf("compose-runtime" to "9.1.1", "compose-html" to "9.2.2", "kotlin" to "9.3.3"),
            ).writeLibrary(
                "mylib",
                KobwebLibraryOptions(
                    group = "com.example.mysite.mylib",
                    useSilk = true,
                    iconSet = null,
                    useServer = true,
                    useMarkdown = false,
                    generateReadme = true,
                    addSampleCode = false,
                ),
            )
        }

        assertThat(textOf("mylib/build.gradle.kts")).isEqualTo(
            """
            import com.varabyte.kobweb.gradle.library.util.configAsKobwebLibrary

            plugins {
                alias(libs.plugins.kotlin.multiplatform)
                alias(libs.plugins.compose.compiler)
                alias(libs.plugins.kobweb.library)
                // alias(libs.plugins.kobwebx.markdown)
            }

            group = "com.example.mysite.mylib"
            version = "1.0-SNAPSHOT"

            kotlin {
                configAsKobwebLibrary(includeServer = true)

                sourceSets {
                    commonMain.dependencies {
                        // Add shared dependencies between JS and JVM here
                    }
                    jsMain.dependencies {
                        implementation(libs.compose.runtime)
                        implementation(libs.compose.html.core)
                        implementation(libs.core)
                        implementation(libs.kobweb.silk)
                        // implementation(libs.kobwebx.markdown)
                    }
                    jvmMain.dependencies {
                        compileOnly(libs.kobweb.api) // Provided by Kobweb backend at runtime
                    }
                }
            }

            """.trimIndent()
        )
        assertThat(textOf("settings.gradle.kts")).isEqualTo(
            """
            rootProject.name = "mysite"

            include(":site")
            include(":mylib")

            """.trimIndent()
        )
        // Declared at the root so that modules share one copy of the Kotlin Gradle plugin
        assertThat(textOf("build.gradle.kts")).isEqualTo(
            """
            plugins {
                alias(libs.plugins.kotlin.multiplatform) apply false
            }

            """.trimIndent()
        )
        // The existing Kobweb version is kept, and `core` is reused
        assertThat(textOf("gradle/libs.versions.toml")).isEqualTo(
            """
            [versions]
            kobweb = "0.24.0"
            compose-runtime = "9.1.1"
            compose-html = "9.2.2"
            kotlin = "9.3.3"

            [libraries]
            core = { module = "com.varabyte.kobweb:kobweb-core", version.ref = "kobweb" }
            compose-runtime = { group = "androidx.compose.runtime", name = "runtime", version.ref = "compose-runtime" }
            compose-html-core = { group = "org.jetbrains.compose.html", name = "html-core", version.ref = "compose-html" }
            kobweb-silk = { group = "com.varabyte.kobweb", name = "kobweb-silk", version.ref = "kobweb" }
            kobwebx-markdown = { group = "com.varabyte.kobwebx", name = "kobwebx-markdown", version.ref = "kobweb" }
            kobweb-api = { group = "com.varabyte.kobweb", name = "kobweb-api", version.ref = "kobweb" }

            [plugins]
            kobweb-application = { id = "com.varabyte.kobweb.application", version.ref = "kobweb" }
            kotlin-multiplatform = { id = "org.jetbrains.kotlin.multiplatform", version.ref = "kotlin" }
            compose-compiler = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
            kobweb-library = { id = "com.varabyte.kobweb.library", version.ref = "kobweb" }
            kobwebx-markdown = { id = "com.varabyte.kobwebx.markdown", version.ref = "kobweb" }
            """.trimIndent()
        )
        assertThat(textOf("mylib/README.md")).isEqualTo(
            """
            # mylib

            A Kobweb library. Its code goes in these folders:

            * `src/jsMain/`
              * `kotlin/com/example/mysite/mylib/`
                * `components/`: layouts, sections, and widgets
                  (see https://kobweb.varabyte.com/docs/concepts/foundation/project-structure#components-and-pages)
                * `pages/`: pages
                  (see https://kobweb.varabyte.com/docs/concepts/foundation/routing#page)
            * `src/jvmMain/`
              * `kotlin/com/example/mysite/mylib/`
                * `api/`: API routes
                  (see https://kobweb.varabyte.com/docs/concepts/server/fullstack#define-api-routes)

            """.trimIndent()
        )
        assertThat(exists("mylib/src/jsMain/kotlin/com/example/mysite/mylib/components")).isTrue()
        assertThat(exists("mylib/src/jsMain/kotlin/com/example/mysite/mylib/pages")).isTrue()
        assertThat(exists("mylib/src/jsMain/resources")).isTrue()
        assertThat(exists("mylib/src/jsMain/resources/markdown")).isFalse()
        assertThat(exists("mylib/src/jvmMain/kotlin/com/example/mysite/mylib/api")).isTrue()
    }

    fun testLibraryWithoutServerOrSilk() {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent

        writeLibrary(
            rootDir,
            "mylib",
            KobwebLibraryOptions(
                group = "com.example.mylib",
                useSilk = false,
                iconSet = null,
                useServer = false,
                useMarkdown = true,
                generateReadme = true,
                addSampleCode = false,
            ),
        )

        assertThat(textOf("mylib/build.gradle.kts")).isEqualTo(
            """
            import com.varabyte.kobweb.gradle.library.util.configAsKobwebLibrary

            plugins {
                alias(libs.plugins.kotlin.multiplatform)
                alias(libs.plugins.compose.compiler)
                alias(libs.plugins.kobweb.library)
                alias(libs.plugins.kobwebx.markdown)
            }

            group = "com.example.mylib"
            version = "1.0-SNAPSHOT"

            kotlin {
                configAsKobwebLibrary()

                sourceSets {
                    jsMain.dependencies {
                        implementation(libs.compose.runtime)
                        implementation(libs.compose.html.core)
                        implementation(libs.kobweb.core)
                        // implementation(libs.kobweb.silk)
                        implementation(libs.kobwebx.markdown)
                    }
                }
            }

            """.trimIndent()
        )
        assertThat(textOf("mylib/README.md")).isEqualTo(
            """
            # mylib

            A Kobweb library. Its code goes in these folders:

            * `src/jsMain/`
              * `kotlin/com/example/mylib/`
                * `components/`: layouts, sections, and widgets
                  (see https://kobweb.varabyte.com/docs/concepts/foundation/project-structure#components-and-pages)
                * `pages/`: pages
                  (see https://kobweb.varabyte.com/docs/concepts/foundation/routing#page)
              * `resources/`
                * `markdown/`: Markdown files, which get converted into pages
                  (see https://kobweb.varabyte.com/docs/concepts/foundation/markdown)

            """.trimIndent()
        )
        assertThat(exists("mylib/src/jsMain/resources/markdown")).isTrue()
        assertThat(exists("mylib/src/jvmMain")).isFalse()
    }

    fun testLibraryWithIconSet() {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "gradle/libs.versions.toml",
            """
            [versions]
            kobweb = "0.25.1"
            """.trimIndent()
        )

        writeLibrary(
            rootDir,
            "mylib",
            KobwebLibraryOptions(
                group = "com.example.mylib",
                useSilk = true,
                iconSet = SilkIconSet.LUCIDE,
                useServer = false,
                useMarkdown = false,
                generateReadme = false,
                addSampleCode = false,
            ),
        )

        assertThat(textOf("mylib/build.gradle.kts")).isEqualTo(
            """
            import com.varabyte.kobweb.gradle.library.util.configAsKobwebLibrary

            plugins {
                alias(libs.plugins.kotlin.multiplatform)
                alias(libs.plugins.compose.compiler)
                alias(libs.plugins.kobweb.library)
                // alias(libs.plugins.kobwebx.markdown)
            }

            group = "com.example.mylib"
            version = "1.0-SNAPSHOT"

            kotlin {
                configAsKobwebLibrary()

                sourceSets {
                    jsMain.dependencies {
                        implementation(libs.compose.runtime)
                        implementation(libs.compose.html.core)
                        implementation(libs.kobweb.core)
                        implementation(libs.kobweb.silk)
                        implementation(libs.silk.icons.lucide)
                        // implementation(libs.kobwebx.markdown)
                    }
                }
            }

            """.trimIndent()
        )
        assertThat(textOf("gradle/libs.versions.toml")).contains(
            "silk-icons-lucide = { group = \"com.varabyte.kobwebx\", name = \"silk-icons-lucide\", version.ref = \"kobweb\" }"
        )
    }

    fun testLibrarySampleCode() {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent

        writeLibrary(
            rootDir,
            "mylib",
            KobwebLibraryOptions(
                group = "com.example.mylib",
                useSilk = true,
                iconSet = null,
                useServer = false,
                useMarkdown = false,
                generateReadme = false,
                addSampleCode = true,
            ),
        )

        assertThat(textOf("mylib/src/jsMain/kotlin/com/example/mylib/pages/Example.kt")).isEqualTo(
            """
            package com.example.mylib.pages

            import androidx.compose.runtime.*
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout
            import org.jetbrains.compose.web.dom.P
            import org.jetbrains.compose.web.dom.Text

            // Sites that depend on this library get this page at `/example`
            @Page
            @Layout(".components.layouts.PageLayout")
            @Composable
            fun ExamplePage() {
                // TODO: Replace the following with your own content
                P { Text("This page comes from the mylib library.") }
            }

            """.trimIndent()
        )
        // Unlike an app's layout, a library's has no header
        assertThat(textOf("mylib/src/jsMain/kotlin/com/example/mylib/components/layouts/PageLayout.kt")).isEqualTo(
            """
            package com.example.mylib.components.layouts

            import androidx.compose.runtime.*
            import com.varabyte.kobweb.compose.foundation.layout.Column
            import com.varabyte.kobweb.compose.ui.Alignment
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.core.layout.Layout
            import org.jetbrains.compose.web.css.cssRem

            @Layout
            @Composable
            fun PageLayout(content: @Composable () -> Unit) {
                // TODO: Add the parts that all your pages share, like a header and a footer
                Column(
                    Modifier.fillMaxSize().padding(2.cssRem),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    content()
                }
            }

            """.trimIndent()
        )
        assertThat(exists("mylib/src/jsMain/kotlin/com/example/mylib/components/sections")).isFalse()
    }

    fun testWorkerWithStrings() {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent

        writeWorker(
            rootDir,
            "worker",
            KobwebWorkerOptions(
                group = "com.example.mysite.worker",
                name = "Echo",
                useCustomTypes = false,
                generateReadme = true,
            ),
        )

        assertThat(textOf("worker/build.gradle.kts")).isEqualTo(
            """
            import com.varabyte.kobweb.gradle.worker.util.configAsKobwebWorker

            plugins {
                alias(libs.plugins.kotlin.multiplatform)
                alias(libs.plugins.kobweb.worker)
                // alias(libs.plugins.kotlinx.serialization)
            }

            group = "com.example.mysite.worker"
            version = "1.0-SNAPSHOT"

            kotlin {
                configAsKobwebWorker("echo-worker")

                sourceSets {
                    jsMain.dependencies {
                        implementation(libs.kobweb.worker)
                        // implementation(libs.kotlinx.serialization.json)
                        // implementation(libs.kobwebx.serialization.kotlinx)
                    }
                }
            }

            """.trimIndent()
        )
        assertThat(textOf("worker/src/jsMain/kotlin/com/example/mysite/worker/EchoWorkerFactory.kt")).isEqualTo(
            """
            package com.example.mysite.worker

            import com.varabyte.kobweb.worker.OutputDispatcher
            import com.varabyte.kobweb.worker.WorkerFactory
            import com.varabyte.kobweb.worker.WorkerStrategy
            import com.varabyte.kobweb.worker.createPassThroughSerializer

            // Kobweb generates the `EchoWorker` class from this factory, which sites use to talk to the worker
            internal class EchoWorkerFactory : WorkerFactory<String, String> {
                override fun createStrategy(postOutput: OutputDispatcher<String>) = WorkerStrategy<String> { input ->
                    postOutput(input) // TODO: Add real worker logic here
                }

                override fun createIOSerializer() = createPassThroughSerializer()
            }

            """.trimIndent()
        )
        assertThat(textOf("worker/README.md")).isEqualTo(
            """
            # worker

            A Kobweb worker, which runs code in the background of a site
            (see https://kobweb.varabyte.com/docs/concepts/foundation/workers).

            Its logic goes in `src/jsMain/kotlin/com/example/mysite/worker/EchoWorkerFactory.kt`.
            Kobweb generates the `EchoWorker` class from it.

            To use the worker from a Kobweb application, add it to the application's dependencies:

            ```kotlin
            jsMain.dependencies {
                implementation(project(":worker"))
            }
            ```

            Then create it in a composable and send it input:

            ```kotlin
            val worker = rememberWorker { EchoWorker { output -> println(output) } }
            LaunchedEffect(Unit) {
                worker.postInput("Hello")
            }
            ```

            """.trimIndent()
        )
        assertThat(textOf("settings.gradle.kts")).isEqualTo(
            """
            rootProject.name = "mysite"
            include(":worker")

            """.trimIndent()
        )
        // Declared at the root so that modules share one copy of the Kotlin Gradle plugin
        assertThat(textOf("build.gradle.kts")).isEqualTo(
            """
            plugins {
                alias(libs.plugins.kotlin.multiplatform) apply false
            }

            """.trimIndent()
        )
        // The catalog gets the serialization entries too, so users can switch to custom classes later
        assertThat(textOf("gradle/libs.versions.toml")).contains("kotlinx-serialization-json")
    }

    fun testWorkerWithCustomTypes() {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent

        writeWorker(
            rootDir,
            "worker",
            KobwebWorkerOptions(
                group = "com.example.mysite.worker",
                name = "ImageProcessor",
                useCustomTypes = true,
                generateReadme = false,
            ),
        )

        assertThat(textOf("worker/build.gradle.kts")).isEqualTo(
            """
            import com.varabyte.kobweb.gradle.worker.util.configAsKobwebWorker

            plugins {
                alias(libs.plugins.kotlin.multiplatform)
                alias(libs.plugins.kobweb.worker)
                alias(libs.plugins.kotlinx.serialization)
            }

            group = "com.example.mysite.worker"
            version = "1.0-SNAPSHOT"

            kotlin {
                configAsKobwebWorker("image-processor-worker")

                sourceSets {
                    jsMain.dependencies {
                        implementation(libs.kobweb.worker)
                        implementation(libs.kotlinx.serialization.json)
                        implementation(libs.kobwebx.serialization.kotlinx)
                    }
                }
            }

            """.trimIndent()
        )
        val factoryPath = "worker/src/jsMain/kotlin/com/example/mysite/worker/ImageProcessorWorkerFactory.kt"
        assertThat(textOf(factoryPath)).isEqualTo(
            """
            package com.example.mysite.worker

            import com.varabyte.kobweb.serialization.createIOSerializer
            import com.varabyte.kobweb.worker.OutputDispatcher
            import com.varabyte.kobweb.worker.WorkerFactory
            import com.varabyte.kobweb.worker.WorkerStrategy
            import kotlinx.serialization.Serializable
            import kotlinx.serialization.json.Json

            // TODO: Change these to the data your worker needs
            @Serializable
            data class ImageProcessorInput(val message: String)

            @Serializable
            data class ImageProcessorOutput(val message: String)

            // Kobweb generates the `ImageProcessorWorker` class from this factory, which sites use to talk to the worker
            internal class ImageProcessorWorkerFactory : WorkerFactory<ImageProcessorInput, ImageProcessorOutput> {
                override fun createStrategy(postOutput: OutputDispatcher<ImageProcessorOutput>) =
                    WorkerStrategy<ImageProcessorInput> { input ->
                        postOutput(ImageProcessorOutput(input.message)) // TODO: Add real worker logic here
                    }

                override fun createIOSerializer() = Json.createIOSerializer<ImageProcessorInput, ImageProcessorOutput>()
            }

            """.trimIndent()
        )
        assertThat(exists("worker/README.md")).isFalse()
    }

    fun testKotlinPluginIsAddedToExistingRootBuildScriptWithPluginsBlock() {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "build.gradle.kts",
            """
            plugins {
                alias(libs.plugins.kotlin.jvm) apply false
            }
            """.trimIndent(),
        )

        writeLibrary(
            rootDir,
            "mylib",
            KobwebLibraryOptions(
                group = "com.example.mylib",
                useSilk = true,
                iconSet = null,
                useServer = false,
                useMarkdown = false,
                generateReadme = false,
                addSampleCode = false,
            ),
        )

        assertThat(textOf("build.gradle.kts")).isEqualTo(
            """
            plugins {
                alias(libs.plugins.kotlin.jvm) apply false
                alias(libs.plugins.kotlin.multiplatform) apply false
            }
            """.trimIndent()
        )
    }

    fun testKotlinPluginIsAddedToExistingRootBuildScriptWithoutPluginsBlock() {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "build.gradle.kts",
            """
            allprojects {
                group = "com.example"
            }
            """.trimIndent(),
        )

        writeLibrary(
            rootDir,
            "mylib",
            KobwebLibraryOptions(
                group = "com.example.mylib",
                useSilk = true,
                iconSet = null,
                useServer = false,
                useMarkdown = false,
                generateReadme = false,
                addSampleCode = false,
            ),
        )

        assertThat(textOf("build.gradle.kts")).isEqualTo(
            """
            plugins {
                alias(libs.plugins.kotlin.multiplatform) apply false
            }
            allprojects {
                group = "com.example"
            }
            """.trimIndent()
        )
    }

    fun testKotlinPluginDeclaredWithAliasIsNotAddedAgain() {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "build.gradle.kts",
            """
            plugins {
                alias(libs.plugins.kotlin.multiplatform) apply false
            }
            """.trimIndent(),
        )

        writeLibrary(
            rootDir,
            "mylib",
            KobwebLibraryOptions(
                group = "com.example.mylib",
                useSilk = true,
                iconSet = null,
                useServer = false,
                useMarkdown = false,
                generateReadme = false,
                addSampleCode = false,
            ),
        )

        assertThat(textOf("build.gradle.kts")).isEqualTo(
            """
            plugins {
                alias(libs.plugins.kotlin.multiplatform) apply false
            }
            """.trimIndent()
        )
    }

    fun testKotlinPluginDeclaredByIdIsNotAddedAgain() {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "build.gradle.kts",
            """
            plugins {
                kotlin("multiplatform") version "2.4.10" apply false
            }
            """.trimIndent(),
        )

        writeLibrary(
            rootDir,
            "mylib",
            KobwebLibraryOptions(
                group = "com.example.mylib",
                useSilk = true,
                iconSet = null,
                useServer = false,
                useMarkdown = false,
                generateReadme = false,
                addSampleCode = false,
            ),
        )

        assertThat(textOf("build.gradle.kts")).isEqualTo(
            """
            plugins {
                kotlin("multiplatform") version "2.4.10" apply false
            }
            """.trimIndent()
        )
    }

    fun testModuleIsAddedToApplicationDependencies() {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "site/build.gradle.kts",
            """
            kotlin {
                configAsKobwebApplication("mysite")
                sourceSets {
                    jsMain.dependencies {
                        implementation(libs.kobweb.core)
                    }
                }
            }
            """.trimIndent(),
        )

        val skippedDirs = addAsDependency(rootDir, "libs/mylib", listOf("site"), includeJvm = false)

        assertThat(skippedDirs).isEmpty()
        assertThat(textOf("site/build.gradle.kts")).isEqualTo(
            """
            kotlin {
                configAsKobwebApplication("mysite")
                sourceSets {
                    jsMain.dependencies {
                        implementation(libs.kobweb.core)
                        implementation(project(":libs:mylib"))
                    }
                }
            }
            """.trimIndent()
        )
    }

    fun testModuleIsAddedToSeveralDependents() {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "site/build.gradle.kts",
            """
            kotlin {
                sourceSets {
                    jsMain.dependencies {
                        implementation(libs.kobweb.core)
                    }
                }
            }
            """.trimIndent(),
        )
        myFixture.addFileToProject(
            "core/build.gradle.kts",
            """
            kotlin {
                sourceSets {
                    jsMain {
                        dependencies {
                            implementation(libs.kobweb.core)
                        }
                    }
                }
            }
            """.trimIndent(),
        )

        val skippedDirs = addAsDependency(rootDir, "worker", listOf("site", "core"), includeJvm = false)

        assertThat(skippedDirs).isEmpty()
        assertThat(textOf("site/build.gradle.kts")).isEqualTo(
            """
            kotlin {
                sourceSets {
                    jsMain.dependencies {
                        implementation(libs.kobweb.core)
                        implementation(project(":worker"))
                    }
                }
            }
            """.trimIndent()
        )
        assertThat(textOf("core/build.gradle.kts")).isEqualTo(
            """
            kotlin {
                sourceSets {
                    jsMain {
                        dependencies {
                            implementation(libs.kobweb.core)
                            implementation(project(":worker"))
                        }
                    }
                }
            }
            """.trimIndent()
        )
    }

    fun testExistingDependencyIsNotAddedAgain() {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "site/build.gradle.kts",
            """
            kotlin {
                sourceSets {
                    jsMain.dependencies {
                        implementation(project(":worker"))
                    }
                }
            }
            """.trimIndent(),
        )

        val skippedDirs = addAsDependency(rootDir, "worker", listOf("site"), includeJvm = false)

        assertThat(skippedDirs).isEmpty()
        assertThat(textOf("site/build.gradle.kts")).isEqualTo(
            """
            kotlin {
                sourceSets {
                    jsMain.dependencies {
                        implementation(project(":worker"))
                    }
                }
            }
            """.trimIndent()
        )
    }

    fun testDependentWithoutRecognizedJsMainBlockIsSkipped() {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "site/build.gradle.kts",
            """
            kotlin {
                sourceSets {
                    val jsMain by getting {
                        dependencies {
                            implementation(libs.kobweb.core)
                        }
                    }
                }
            }
            """.trimIndent(),
        )
        myFixture.addFileToProject(
            "admin/build.gradle.kts",
            """
            kotlin {
                configAsKobwebApplication("admin")
            }
            """.trimIndent(),
        )

        val skippedDirs = addAsDependency(rootDir, "worker", listOf("site", "admin"), includeJvm = false)

        assertThat(skippedDirs).containsExactly("site", "admin")
        assertThat(textOf("site/build.gradle.kts")).isEqualTo(
            """
            kotlin {
                sourceSets {
                    val jsMain by getting {
                        dependencies {
                            implementation(libs.kobweb.core)
                        }
                    }
                }
            }
            """.trimIndent()
        )
        assertThat(textOf("admin/build.gradle.kts")).isEqualTo(
            """
            kotlin {
                configAsKobwebApplication("admin")
            }
            """.trimIndent()
        )
    }

    fun testFullstackModuleIsAlsoAddedToJvmDependencies() {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "site/build.gradle.kts",
            """
            kotlin {
                configAsKobwebApplication("mysite", includeServer = true)
                sourceSets {
                    jsMain.dependencies {
                        implementation(libs.kobweb.core)
                    }
                    jvmMain.dependencies {
                        compileOnly(libs.kobweb.api) // Provided by Kobweb backend at runtime
                    }
                }
            }
            """.trimIndent(),
        )

        val skippedDirs = addAsDependency(rootDir, "mylib", listOf("site"), includeJvm = true)

        assertThat(skippedDirs).isEmpty()
        assertThat(textOf("site/build.gradle.kts")).isEqualTo(
            """
            kotlin {
                configAsKobwebApplication("mysite", includeServer = true)
                sourceSets {
                    jsMain.dependencies {
                        implementation(libs.kobweb.core)
                        implementation(project(":mylib"))
                    }
                    jvmMain.dependencies {
                        implementation(project(":mylib"))
                        compileOnly(libs.kobweb.api) // Provided by Kobweb backend at runtime
                    }
                }
            }
            """.trimIndent()
        )
    }

    fun testFullstackModuleIsAddedToCommonDependencies() {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "site/build.gradle.kts",
            """
            kotlin {
                configAsKobwebApplication("mysite", includeServer = true)
                sourceSets {
                    commonMain.dependencies {
                        // Add shared dependencies between JS and JVM here
                    }
                    jsMain.dependencies {
                        implementation(libs.kobweb.core)
                    }
                    jvmMain.dependencies {
                        compileOnly(libs.kobweb.api) // Provided by Kobweb backend at runtime
                    }
                }
            }
            """.trimIndent(),
        )

        val skippedDirs = addAsDependency(rootDir, "mylib", listOf("site"), includeJvm = true)

        assertThat(skippedDirs).isEmpty()
        assertThat(textOf("site/build.gradle.kts")).isEqualTo(
            """
            kotlin {
                configAsKobwebApplication("mysite", includeServer = true)
                sourceSets {
                    commonMain.dependencies {
                        implementation(project(":mylib"))
                        // Add shared dependencies between JS and JVM here
                    }
                    jsMain.dependencies {
                        implementation(libs.kobweb.core)
                    }
                    jvmMain.dependencies {
                        compileOnly(libs.kobweb.api) // Provided by Kobweb backend at runtime
                    }
                }
            }
            """.trimIndent()
        )
    }

    fun testFullstackModuleIsAddedToCommonDependenciesOfLibrary() {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "core/build.gradle.kts",
            """
            kotlin {
                configAsKobwebLibrary(includeServer = true)
                sourceSets {
                    commonMain.dependencies {
                        // Add shared dependencies between JS and JVM here
                    }
                    jsMain.dependencies {
                        implementation(libs.kobweb.core)
                    }
                    jvmMain.dependencies {
                        compileOnly(libs.kobweb.api) // Provided by Kobweb backend at runtime
                    }
                }
            }
            """.trimIndent(),
        )

        val skippedDirs = addAsDependency(rootDir, "mylib", listOf("core"), includeJvm = true)

        assertThat(skippedDirs).isEmpty()
        assertThat(textOf("core/build.gradle.kts")).isEqualTo(
            """
            kotlin {
                configAsKobwebLibrary(includeServer = true)
                sourceSets {
                    commonMain.dependencies {
                        implementation(project(":mylib"))
                        // Add shared dependencies between JS and JVM here
                    }
                    jsMain.dependencies {
                        implementation(libs.kobweb.core)
                    }
                    jvmMain.dependencies {
                        compileOnly(libs.kobweb.api) // Provided by Kobweb backend at runtime
                    }
                }
            }
            """.trimIndent()
        )
    }

    fun testJsOnlyModuleIsNotAddedToCommonDependencies() {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "site/build.gradle.kts",
            """
            kotlin {
                configAsKobwebApplication("mysite", includeServer = true)
                sourceSets {
                    commonMain.dependencies {
                        // Add shared dependencies between JS and JVM here
                    }
                    jsMain.dependencies {
                        implementation(libs.kobweb.core)
                    }
                }
            }
            """.trimIndent(),
        )

        val skippedDirs = addAsDependency(rootDir, "mylib", listOf("site"), includeJvm = false)

        assertThat(skippedDirs).isEmpty()
        assertThat(textOf("site/build.gradle.kts")).isEqualTo(
            """
            kotlin {
                configAsKobwebApplication("mysite", includeServer = true)
                sourceSets {
                    commonMain.dependencies {
                        // Add shared dependencies between JS and JVM here
                    }
                    jsMain.dependencies {
                        implementation(libs.kobweb.core)
                        implementation(project(":mylib"))
                    }
                }
            }
            """.trimIndent()
        )
    }

    fun testFullstackModuleIsOnlyAddedToJsDependenciesOfJsOnlyDependent() {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "site/build.gradle.kts",
            """
            kotlin {
                configAsKobwebApplication("mysite")
                sourceSets {
                    jsMain.dependencies {
                        implementation(libs.kobweb.core)
                    }
                }
            }
            """.trimIndent(),
        )

        val skippedDirs = addAsDependency(rootDir, "mylib", listOf("site"), includeJvm = true)

        assertThat(skippedDirs).isEmpty()
        assertThat(textOf("site/build.gradle.kts")).isEqualTo(
            """
            kotlin {
                configAsKobwebApplication("mysite")
                sourceSets {
                    jsMain.dependencies {
                        implementation(libs.kobweb.core)
                        implementation(project(":mylib"))
                    }
                }
            }
            """.trimIndent()
        )
    }

    fun testJsOnlyModuleIsNotAddedToJvmDependencies() {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "site/build.gradle.kts",
            """
            kotlin {
                configAsKobwebApplication("mysite", includeServer = true)
                sourceSets {
                    jsMain.dependencies {
                        implementation(libs.kobweb.core)
                    }
                    jvmMain.dependencies {
                        compileOnly(libs.kobweb.api)
                    }
                }
            }
            """.trimIndent(),
        )

        val skippedDirs = addAsDependency(rootDir, "mylib", listOf("site"), includeJvm = false)

        assertThat(skippedDirs).isEmpty()
        assertThat(textOf("site/build.gradle.kts")).isEqualTo(
            """
            kotlin {
                configAsKobwebApplication("mysite", includeServer = true)
                sourceSets {
                    jsMain.dependencies {
                        implementation(libs.kobweb.core)
                        implementation(project(":mylib"))
                    }
                    jvmMain.dependencies {
                        compileOnly(libs.kobweb.api)
                    }
                }
            }
            """.trimIndent()
        )
    }

    fun testNewProject() {
        val rootDir = myFixture.tempDirFixture.getFile("")!!

        WriteCommandAction.runWriteCommandAction(project) {
            val writer = KobwebModuleWriter(project, rootDir, versionOverrides = emptyMap())
            writer.writeProjectRoot("myproject", appModuleDir = "site", generateReadme = false)
            writer.writeApp(
                "site",
                KobwebAppOptions(
                    group = "org.example.myproject.site",
                    title = "My Project",
                    useSilk = true,
                    iconSet = null,
                    useServer = false,
                    useMarkdown = false,
                    generateReadme = false,
                    addSampleCode = false,
                ),
            )
        }

        assertThat(textOf("settings.gradle.kts")).isEqualTo(
            """
            pluginManagement {
                repositories {
                    gradlePluginPortal()
                }
            }

            dependencyResolutionManagement {
                repositories {
                    mavenCentral()
                    google()
                }
            }

            // The following block registers dependencies to enable Kobweb snapshot support. It is safe to delete or comment out
            // this block if you never plan to use them.
            gradle.settingsEvaluated {
                fun RepositoryHandler.kobwebSnapshots() {
                    maven("https://central.sonatype.com/repository/maven-snapshots/") {
                        mavenContent {
                            includeGroupByRegex("com\\.varabyte\\.kobweb.*")
                            snapshotsOnly()
                        }
                    }
                }

                pluginManagement.repositories { kobwebSnapshots() }
                dependencyResolutionManagement.repositories { kobwebSnapshots() }
            }

            rootProject.name = "myproject"
            include(":site")

            """.trimIndent()
        )
        assertThat(textOf("build.gradle.kts")).isEqualTo(
            """
            plugins {
                alias(libs.plugins.kotlin.multiplatform) apply false
            }

            """.trimIndent()
        )
        assertThat(textOf("gradle.properties")).isEqualTo(
            """
            kotlin.code.style=official
            org.gradle.jvmargs=-Xmx2048m
            org.gradle.caching=true
            org.gradle.configuration-cache=true

            """.trimIndent()
        )
        assertThat(textOf(".gitignore")).isEqualTo(
            """
            # General ignores
            .DS_Store
            build
            out
            kotlin-js-store

            # IntelliJ ignores
            *.iml
            /*.ipr
            .idea

            # Gradle ignores
            .gradle

            # Kotlin ignores
            .kotlin

            """.trimIndent()
        )
        assertThat(exists("gradle/libs.versions.toml")).isTrue()
        assertThat(exists("site/build.gradle.kts")).isTrue()
        assertThat(exists("README.md")).isFalse()
    }

    fun testNewProjectReadme() {
        val rootDir = myFixture.tempDirFixture.getFile("")!!

        WriteCommandAction.runWriteCommandAction(project) {
            val writer = KobwebModuleWriter(project, rootDir, versionOverrides = emptyMap())
            writer.writeProjectRoot("myproject", appModuleDir = "site", generateReadme = true)
            writer.writeApp(
                "site",
                KobwebAppOptions(
                    group = "org.example.myproject.site",
                    title = "My Project",
                    useSilk = true,
                    iconSet = null,
                    useServer = false,
                    useMarkdown = false,
                    generateReadme = true,
                    addSampleCode = false,
                ),
            )
        }

        assertThat(textOf("README.md")).isEqualTo(
            """
            # myproject

            A [Kobweb](https://kobweb.varabyte.com) project, created with [IntelliJ IDEA](https://www.jetbrains.com/idea/) and the
            [Kobweb plugin](https://plugins.jetbrains.com/plugin/23883-kobweb). To run it, open a terminal in this folder and type

            ```bash
            $ cd site
            $ kobweb run
            ```

            and then visit http://localhost:8080.

            (See https://kobweb.varabyte.com/docs/getting-started/getting-kobweb for how to install the `kobweb` command.)

            See [`site/README.md`](site/README.md) for where the site's code goes.

            """.trimIndent()
        )
        assertThat(exists("site/README.md")).isTrue()
    }

    fun testMissingCatalogIsCreatedFromTheTemplateCatalog() {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent

        writeLibrary(
            rootDir,
            "mylib",
            KobwebLibraryOptions(
                group = "com.example.mylib",
                useSilk = true,
                iconSet = null,
                useServer = false,
                useMarkdown = false,
                generateReadme = true,
                addSampleCode = false,
            ),
        )

        val templateCatalogText =
            KobwebModuleWriter::class.java.getResource("/kobweb/templates/libs.versions.toml")!!.readText()
        assertThat(textOf("gradle/libs.versions.toml")).isEqualTo(templateCatalogText)
    }

    fun testVersionOverridesAreUsedInNewCatalog() {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent

        WriteCommandAction.runWriteCommandAction(project) {
            KobwebModuleWriter(
                project,
                rootDir,
                // Ridiculous versions so far into the future we don't ever expect to have to update these values again
                versionOverrides = mapOf("kobweb" to "9.1.1", "kotlin" to "9.2.2", "dokka" to "9.3.3"),
            ).writeLibrary(
                "mylib",
                KobwebLibraryOptions(
                    group = "com.example.mylib",
                    useSilk = true,
                    iconSet = null,
                    useServer = false,
                    useMarkdown = false,
                    generateReadme = false,
                    addSampleCode = false,
                ),
            )
        }

        val catalogText = textOf("gradle/libs.versions.toml")
        assertThat(catalogText).contains("kobweb = \"9.1.1\"")
        assertThat(catalogText).contains("kotlin = \"9.2.2\"")
        // Versions without an override keep the template's
        val templateCatalogText =
            KobwebModuleWriter::class.java.getResource("/kobweb/templates/libs.versions.toml")!!.readText()
        assertThat(catalogText).contains(templateCatalogText.lines().first { it.startsWith("compose-runtime = ") })
        assertThat(catalogText).doesNotContain("dokka")
    }

    fun testVersionOverridesOnlyFillInMissingVersions() {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "gradle/libs.versions.toml",
            """
            [versions]
            kobweb = "0.24.0"
            kotlin = "2.3.10"

            [libraries]
            kobweb-core = { module = "com.varabyte.kobweb:kobweb-core", version.ref = "kobweb" }

            [plugins]
            kotlin-multiplatform = { id = "org.jetbrains.kotlin.multiplatform", version.ref = "kotlin" }
            """.trimIndent()
        )

        WriteCommandAction.runWriteCommandAction(project) {
            KobwebModuleWriter(
                project,
                rootDir,
                versionOverrides = mapOf("kobweb" to "0.26.0", "kotlin" to "2.5.0", "kotlinx-serialization" to "1.12.0"),
            ).writeWorker(
                "worker",
                KobwebWorkerOptions(
                    group = "com.example.mysite.worker",
                    name = "Echo",
                    useCustomTypes = true,
                    generateReadme = false,
                ),
            )
        }

        // The build's own Kobweb and Kotlin versions are kept, and only the missing serialization version is added
        assertThat(textOf("gradle/libs.versions.toml")).isEqualTo(
            """
            [versions]
            kobweb = "0.24.0"
            kotlin = "2.3.10"
            kotlinx-serialization = "1.12.0"

            [libraries]
            kobweb-core = { module = "com.varabyte.kobweb:kobweb-core", version.ref = "kobweb" }
            kobweb-worker = { group = "com.varabyte.kobweb", name = "kobweb-worker", version.ref = "kobweb" }
            kotlinx-serialization-json = { group = "org.jetbrains.kotlinx", name = "kotlinx-serialization-json", version.ref = "kotlinx-serialization" }
            kobwebx-serialization-kotlinx = { group = "com.varabyte.kobwebx", name = "kobwebx-serialization-kotlinx", version.ref = "kobweb" }

            [plugins]
            kotlin-multiplatform = { id = "org.jetbrains.kotlin.multiplatform", version.ref = "kotlin" }
            kobweb-worker = { id = "com.varabyte.kobweb.worker", version.ref = "kobweb" }
            kotlinx-serialization = { id = "org.jetbrains.kotlin.plugin.serialization", version.ref = "kotlin" }
            """.trimIndent()
        )
    }

    fun testNestedModuleDirectoryGetsNestedGradlePath() {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent

        writeLibrary(
            rootDir,
            "libs/mylib",
            KobwebLibraryOptions(
                group = "com.example.mylib",
                useSilk = true,
                iconSet = null,
                useServer = false,
                useMarkdown = false,
                generateReadme = true,
                addSampleCode = false,
            ),
        )

        assertThat(textOf("settings.gradle.kts")).isEqualTo(
            """
            rootProject.name = "mysite"
            include(":libs:mylib")

            """.trimIndent()
        )
        assertThat(exists("libs/mylib/build.gradle.kts")).isTrue()
    }

    fun testReadmeIsOptional() {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent

        writeLibrary(
            rootDir,
            "mylib",
            KobwebLibraryOptions(
                group = "com.example.mylib",
                useSilk = true,
                iconSet = null,
                useServer = false,
                useMarkdown = false,
                generateReadme = false,
                addSampleCode = false,
            ),
        )

        assertThat(exists("mylib/README.md")).isFalse()
        assertThat(exists("mylib/src/jsMain/kotlin/com/example/mylib/pages")).isTrue()
    }
}
