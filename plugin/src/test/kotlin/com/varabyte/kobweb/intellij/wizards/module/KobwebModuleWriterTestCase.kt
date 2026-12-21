@file:Suppress("SameParameterValue")

package com.varabyte.kobweb.intellij.wizards.module

import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.fixtures.BasePlatformTestCase

/** A base class for tests of [KobwebModuleWriter], with helpers for writing modules and reading what was written. */
abstract class KobwebModuleWriterTestCase : BasePlatformTestCase() {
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
}
