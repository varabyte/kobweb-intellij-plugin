@file:Suppress("SameParameterValue")

package com.varabyte.kobweb.intellij.wizards.module

import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.vfs.VirtualFile
import com.varabyte.kobweb.intellij.test.fixtures.KobwebFullStackTestCase
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*
import org.jetbrains.kotlin.analysis.api.permissions.KaAllowAnalysisOnEdt
import org.jetbrains.kotlin.analysis.api.permissions.allowAnalysisOnEdt

/**
 * A base class for tests of [KobwebModuleWriter], with helpers for writing modules and reading what was written.
 *
 * Tests run against the real Kobweb, so they can check that the code they generate compiles (see [runWriterTest]).
 */
abstract class KobwebModuleWriterTestCase : KobwebFullStackTestCase() {
    /**
     * Runs a test that writes modules with [block], then checks that all the Kotlin code it wrote "compiles".
     *
     * Rather than really compiling, this highlights every generated Kotlin file. That still catches most broken code,
     * e.g. a bad import that only shows up with one rare combination of options.
     */
    protected fun runWriterTest(block: () -> Unit) = runProjectTest {
        block()
        assertThat(findKotlinProblems()).isEmpty()
    }

    protected fun writeApp(rootDir: VirtualFile, moduleDir: String, options: KobwebAppOptions) {
        WriteCommandAction.runWriteCommandAction(project) {
            KobwebModuleWriter(project, rootDir, versionOverrides = emptyMap()).writeApp(moduleDir, options)
        }
    }

    protected fun writeLibrary(rootDir: VirtualFile, moduleDir: String, options: KobwebLibraryOptions) {
        WriteCommandAction.runWriteCommandAction(project) {
            KobwebModuleWriter(project, rootDir, versionOverrides = emptyMap()).writeLibrary(moduleDir, options)
        }
    }

    protected fun writeWorker(rootDir: VirtualFile, moduleDir: String, options: KobwebWorkerOptions) {
        WriteCommandAction.runWriteCommandAction(project) {
            KobwebModuleWriter(project, rootDir, versionOverrides = emptyMap()).writeWorker(moduleDir, options)
        }
    }

    protected fun exists(path: String) = myFixture.findFileInTempDir(path) != null

    /** The text of a file, including changes that haven't been saved to disk yet. */
    protected fun textOf(path: String): String {
        val file = myFixture.findFileInTempDir(path) ?: error("No file at $path")
        return FileDocumentManager.getInstance().getDocument(file)!!.text
    }

    /**
     * Returns the errors and warnings highlighted in every Kotlin file of the test project.
     *
     * Highlighting stands in for compiling. An empty list means the code really should build against the real Kobweb.
     */
    @OptIn(KaAllowAnalysisOnEdt::class)
    private fun findKotlinProblems(): List<String> {
        val rootDir = myFixture.findFileInTempDir("")!!
        val kotlinFiles = VfsUtil.collectChildrenRecursively(rootDir).filter { it.extension == "kt" }
        return kotlinFiles.flatMap { file ->
            val path = VfsUtil.getRelativePath(file, rootDir)!!
            // The writer writes every file into the JS module, where backend code can't resolve, so copy it into the
            // JVM module instead
            val jvmPath = path.substringAfter("src/jvmMain/kotlin/", missingDelimiterValue = "")
            if (jvmPath.isNotEmpty()) {
                configureByText(Platform.Jvm, jvmPath, textOf(path))
            } else {
                myFixture.configureFromExistingVirtualFile(file)
            }
            allowAnalysisOnEdt { myFixture.doHighlighting(HighlightSeverity.WEAK_WARNING) }
                .map { "$path: ${it.severity} on '${it.text}': ${it.description}" }
        }
    }
}
