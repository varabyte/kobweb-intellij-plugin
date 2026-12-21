@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.wizards.module

import com.intellij.openapi.command.WriteCommandAction
import com.varabyte.kobweb.intellij.util.kobweb.silk.SilkIconSet
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*

/**
 * Tests for [KobwebModuleWriter.writeLibrary].
 *
 * The first test writes out every file of a library with all options enabled. The tests after it each check only what
 * changes when one option is turned off.
 */
class KobwebLibraryWriterTest : KobwebModuleWriterTestCase() {
    fun testLibraryWithAllOptions() = runWriterTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent

        writeLibrary(
            rootDir,
            "mylib",
            KobwebLibraryOptions(
                group = "com.example.mylib",
                useSilk = true,
                iconSet = SilkIconSet.FONT_AWESOME,
                useServer = true,
                useMarkdown = true,
                generateReadme = true,
                addSampleCode = true,
            ),
        )

        assertThat(textOf("mylib/build.gradle.kts")).isEqualTo(
            // language=kotlin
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
                configAsKobwebLibrary(includeServer = true)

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
        assertThat(textOf("mylib/README.md")).isEqualTo(
            // language=Markdown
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
            * `src/jvmMain/`
              * `kotlin/com/example/mylib/`
                * `api/`: API routes
                  (see https://kobweb.varabyte.com/docs/concepts/server/fullstack#define-api-routes)

            """.trimIndent()
        )
        assertThat(textOf("mylib/src/jsMain/kotlin/com/example/mylib/pages/Example.kt")).isEqualTo(
            // language=kotlin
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
            // language=kotlin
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
        assertThat(exists("mylib/src/jsMain/resources/markdown")).isTrue()
        assertThat(exists("mylib/src/jvmMain/kotlin/com/example/mylib/api")).isTrue()
    }

    fun testLibraryWithoutSilk() = runWriterTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent

        writeLibrary(
            rootDir,
            "mylib",
            KobwebLibraryOptions(
                group = "com.example.mylib",
                useSilk = false,
                iconSet = null,
                useServer = true,
                useMarkdown = true,
                generateReadme = true,
                addSampleCode = true,
            ),
        )

        assertThat(textOf("mylib/build.gradle.kts")).contains("// implementation(libs.kobweb.silk)")
        // Without Silk, the layout is written quite differently, so it's spelled out in full
        assertThat(textOf("mylib/src/jsMain/kotlin/com/example/mylib/components/layouts/PageLayout.kt")).isEqualTo(
            // language=kotlin
            """
            package com.example.mylib.components.layouts

            import androidx.compose.runtime.*
            import com.varabyte.kobweb.core.layout.Layout
            import org.jetbrains.compose.web.css.*
            import org.jetbrains.compose.web.dom.Div

            @Layout
            @Composable
            fun PageLayout(content: @Composable () -> Unit) {
                // TODO: Add the parts that all your pages share, like a header and a footer
                Div(attrs = {
                    style {
                        display(DisplayStyle.Flex)
                        flexDirection(FlexDirection.Column)
                        alignItems(AlignItems.Center)
                        minHeight(100.vh)
                        padding(2.cssRem)
                    }
                }) {
                    content()
                }
            }

            """.trimIndent()
        )
    }

    fun testLibraryWithoutMarkdown() = runWriterTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent

        writeLibrary(
            rootDir,
            "mylib",
            KobwebLibraryOptions(
                group = "com.example.mylib",
                useSilk = true,
                iconSet = null,
                useServer = true,
                useMarkdown = false,
                generateReadme = true,
                addSampleCode = true,
            ),
        )

        assertThat(textOf("mylib/build.gradle.kts")).contains("// alias(libs.plugins.kobwebx.markdown)")
        assertThat(textOf("mylib/build.gradle.kts")).contains("// implementation(libs.kobwebx.markdown)")
        assertThat(exists("mylib/src/jsMain/resources/markdown")).isFalse()
        assertThat(exists("mylib/src/jsMain/resources")).isTrue()
        assertThat(textOf("mylib/README.md")).doesNotContain("markdown/")
    }

    fun testLibraryWithoutServer() = runWriterTest {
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
                useMarkdown = true,
                generateReadme = true,
                addSampleCode = true,
            ),
        )

        assertThat(textOf("mylib/build.gradle.kts")).contains("configAsKobwebLibrary()")
        assertThat(textOf("mylib/build.gradle.kts")).doesNotContain("commonMain")
        assertThat(textOf("mylib/build.gradle.kts")).doesNotContain("jvmMain")
        assertThat(exists("mylib/src/jvmMain")).isFalse()
        assertThat(textOf("mylib/README.md")).doesNotContain("jvmMain")
    }

    fun testLibraryWithoutSampleCode() = runWriterTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent

        writeLibrary(
            rootDir,
            "mylib",
            KobwebLibraryOptions(
                group = "com.example.mylib",
                useSilk = true,
                iconSet = null,
                useServer = true,
                useMarkdown = true,
                generateReadme = true,
                addSampleCode = false,
            ),
        )

        val kotlinDir = "mylib/src/jsMain/kotlin/com/example/mylib"
        assertThat(exists("$kotlinDir/components/layouts")).isFalse()
        assertThat(exists("$kotlinDir/pages/Example.kt")).isFalse()
        // The folders are still created, so users can see where each kind of code goes
        assertThat(exists("$kotlinDir/components")).isTrue()
        assertThat(exists("$kotlinDir/pages")).isTrue()
        assertThat(exists("mylib/src/jsMain/resources/markdown")).isTrue()
        assertThat(exists("mylib/src/jvmMain/kotlin/com/example/mylib/api")).isTrue()
    }

    fun testLibraryWithoutReadme() = runWriterTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent

        writeLibrary(
            rootDir,
            "mylib",
            KobwebLibraryOptions(
                group = "com.example.mylib",
                useSilk = true,
                iconSet = null,
                useServer = true,
                useMarkdown = true,
                generateReadme = false,
                addSampleCode = true,
            ),
        )

        assertThat(exists("mylib/README.md")).isFalse()
    }

    fun testLibraryWithIconSet() = runWriterTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "gradle/libs.versions.toml",
            // language=TOML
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

        assertThat(textOf("mylib/build.gradle.kts")).contains("implementation(libs.silk.icons.lucide)")
        assertThat(textOf("gradle/libs.versions.toml")).contains(
            "silk-icons-lucide = { group = \"com.varabyte.kobwebx\", name = \"silk-icons-lucide\", version.ref = \"kobweb\" }"
        )
    }

    fun testLibraryIsAddedToKobwebBuild() = runWriterTest {
        val rootDir = myFixture.addFileToProject(
            "settings.gradle.kts",
            // language=kotlin
            """
            rootProject.name = "mysite"

            include(":site")
            """.trimIndent()
        ).virtualFile.parent
        myFixture.addFileToProject(
            "gradle/libs.versions.toml",
            // language=TOML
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

        // The build's existing alias for kobweb-core is used, rather than a second one
        assertThat(textOf("mylib/build.gradle.kts")).contains("implementation(libs.core)")
        assertThat(textOf("settings.gradle.kts")).isEqualTo(
            // language=kotlin
            """
            rootProject.name = "mysite"

            include(":site")
            include(":mylib")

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
        // The existing Kobweb version is kept, and `core` is reused
        assertThat(textOf("gradle/libs.versions.toml")).isEqualTo(
            // language=TOML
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
    }
}
