@file:Suppress("FunctionName", "SameParameterValue")

package com.varabyte.kobweb.intellij.wizards.module

import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.vfs.VirtualFile
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*

/**
 * Tests for the parts of [KobwebModuleWriter] that every kind of module shares, like creating a project, updating the
 * root build, and adding a module as a dependency.
 */
class KobwebModuleWriterTest : KobwebModuleWriterTestCase() {
    private fun addAsDependency(
        rootDir: VirtualFile,
        moduleDir: String,
        dependentDirs: List<String>,
        includeJvm: Boolean,
    ): List<String> =
        WriteCommandAction.runWriteCommandAction<List<String>>(project) {
            KobwebModuleWriter(project, rootDir, versionOverrides = emptyMap()).addAsDependency(moduleDir, dependentDirs, includeJvm)
        }

    fun testKotlinPluginIsAddedToExistingRootBuildScriptWithPluginsBlock() = runProjectTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "build.gradle.kts",
            // language=kotlin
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
            // language=kotlin
            """
            plugins {
                alias(libs.plugins.kotlin.jvm) apply false
                alias(libs.plugins.kotlin.multiplatform) apply false
            }
            """.trimIndent()
        )
    }

    fun testKotlinPluginIsAddedToExistingRootBuildScriptWithoutPluginsBlock() = runProjectTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "build.gradle.kts",
            // language=kotlin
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
            // language=kotlin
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

    fun testKotlinPluginDeclaredWithAliasIsNotAddedAgain() = runProjectTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "build.gradle.kts",
            // language=kotlin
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
            // language=kotlin
            """
            plugins {
                alias(libs.plugins.kotlin.multiplatform) apply false
            }
            """.trimIndent()
        )
    }

    fun testKotlinPluginDeclaredByIdIsNotAddedAgain() = runProjectTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "build.gradle.kts",
            // language=kotlin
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
            // language=kotlin
            """
            plugins {
                kotlin("multiplatform") version "2.4.10" apply false
            }
            """.trimIndent()
        )
    }

    fun testModuleIsAddedToApplicationDependencies() = runProjectTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "site/build.gradle.kts",
            // language=kotlin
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
            // language=kotlin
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

    fun testModuleIsAddedToSeveralDependents() = runProjectTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "site/build.gradle.kts",
            // language=kotlin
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
            // language=kotlin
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
            // language=kotlin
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
            // language=kotlin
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

    fun testExistingDependencyIsNotAddedAgain() = runProjectTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "site/build.gradle.kts",
            // language=kotlin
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
            // language=kotlin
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

    fun testDependentWithoutRecognizedJsMainBlockIsSkipped() = runProjectTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "site/build.gradle.kts",
            // language=kotlin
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
            // language=kotlin
            """
            kotlin {
                configAsKobwebApplication("admin")
            }
            """.trimIndent(),
        )

        val skippedDirs = addAsDependency(rootDir, "worker", listOf("site", "admin"), includeJvm = false)

        assertThat(skippedDirs).containsExactly("site", "admin")
        assertThat(textOf("site/build.gradle.kts")).isEqualTo(
            // language=kotlin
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
            // language=kotlin
            """
            kotlin {
                configAsKobwebApplication("admin")
            }
            """.trimIndent()
        )
    }

    fun testFullstackModuleIsAlsoAddedToJvmDependencies() = runProjectTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "site/build.gradle.kts",
            // language=kotlin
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
            // language=kotlin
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

    fun testFullstackModuleIsAddedToCommonDependencies() = runProjectTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "site/build.gradle.kts",
            // language=kotlin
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
            // language=kotlin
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

    fun testFullstackModuleIsAddedToCommonDependenciesOfLibrary() = runProjectTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "core/build.gradle.kts",
            // language=kotlin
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
            // language=kotlin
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

    fun testJsOnlyModuleIsNotAddedToCommonDependencies() = runProjectTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "site/build.gradle.kts",
            // language=kotlin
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
            // language=kotlin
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

    fun testFullstackModuleIsOnlyAddedToJsDependenciesOfJsOnlyDependent() = runProjectTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "site/build.gradle.kts",
            // language=kotlin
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
            // language=kotlin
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

    fun testJsOnlyModuleIsNotAddedToJvmDependencies() = runProjectTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "site/build.gradle.kts",
            // language=kotlin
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
            // language=kotlin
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

    fun testNewProject() = runProjectTest {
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
            // language=kotlin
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
            // language=kotlin
            """
            plugins {
                alias(libs.plugins.kotlin.multiplatform) apply false
            }

            """.trimIndent()
        )
        assertThat(textOf("gradle.properties")).isEqualTo(
            // language=Properties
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

    fun testNewProjectReadme() = runProjectTest {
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
            // language=Markdown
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

    fun testMissingCatalogIsCreatedFromTheTemplateCatalog() = runProjectTest {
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

    fun testVersionOverridesAreUsedInNewCatalog() = runProjectTest {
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

    fun testVersionOverridesOnlyFillInMissingVersions() = runProjectTest {
        val rootDir = myFixture.addFileToProject("settings.gradle.kts", "rootProject.name = \"mysite\"")
            .virtualFile.parent
        myFixture.addFileToProject(
            "gradle/libs.versions.toml",
            // language=TOML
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
            // language=TOML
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

    fun testNestedModuleDirectoryGetsNestedGradlePath() = runProjectTest {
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
            // language=kotlin
            """
            rootProject.name = "mysite"
            include(":libs:mylib")

            """.trimIndent()
        )
        assertThat(exists("libs/mylib/build.gradle.kts")).isTrue()
    }
}
