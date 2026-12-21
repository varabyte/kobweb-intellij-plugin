@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.wizards.module

import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*

/**
 * Tests for [KobwebModuleWriter.writeWorker].
 *
 * The first test writes out every file of a worker that sends strings. The test after it checks only what changes for a
 * worker with custom types.
 */
class KobwebWorkerWriterTest : KobwebModuleWriterTestCase() {
    fun testWorkerWithStrings() = runWriterTest {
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
            // language=kotlin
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
            // language=kotlin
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
            // language=Markdown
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
            // language=kotlin
            """
            rootProject.name = "mysite"
            include(":worker")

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
        // The catalog gets the serialization entries too, so users can switch to custom classes later
        assertThat(textOf("gradle/libs.versions.toml")).contains("kotlinx-serialization-json")
    }

    fun testWorkerWithCustomTypes() = runWriterTest {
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

        val buildText = textOf("worker/build.gradle.kts")
        // The leading spaces make sure these lines aren't commented out, as they are for a worker with strings
        assertThat(buildText).contains("    alias(libs.plugins.kotlinx.serialization)")
        assertThat(buildText).contains("configAsKobwebWorker(\"image-processor-worker\")")
        assertThat(buildText).contains("            implementation(libs.kotlinx.serialization.json)")
        assertThat(buildText).contains("            implementation(libs.kobwebx.serialization.kotlinx)")
        val factoryPath = "worker/src/jsMain/kotlin/com/example/mysite/worker/ImageProcessorWorkerFactory.kt"
        assertThat(textOf(factoryPath)).isEqualTo(
            // language=kotlin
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
}
