package com.varabyte.kobweb.intellij.util.kobweb.markdown.yaml

import com.intellij.lang.injection.InjectedLanguageManager
import com.intellij.openapi.module.Module
import com.intellij.openapi.module.ModuleUtilCore
import com.varabyte.kobweb.intellij.util.kobweb.isInWritableKobwebProject
import com.varabyte.kobweb.intellij.util.kobweb.markdown.MarkdownText
import com.varabyte.kobweb.intellij.util.kobweb.markdown.findMarkdownFolderContaining
import org.intellij.plugins.markdown.lang.psi.impl.MarkdownFile
import org.jetbrains.yaml.psi.YAMLFile

/**
 * Returns true if this YAML is the front matter of a Markdown file that Kobweb converts, in a project we may edit.
 */
fun YAMLFile.isWritableKobwebFrontMatter(): Boolean {
    val host = InjectedLanguageManager.getInstance(project).getInjectionHost(this) ?: return false
    // Completion works on a copy of the file, which has no virtual file of its own
    val markdownFile = host.containingFile.originalFile as? MarkdownFile ?: return false
    if (!markdownFile.isInWritableKobwebProject()) return false
    if (!MarkdownText(host.text).hasFrontMatter()) return false
    val module = ModuleUtilCore.findModuleForPsiElement(markdownFile) ?: return false
    // Only files in Markdown folders get converted
    return module.findMarkdownFolderContaining(markdownFile.virtualFile ?: return false) != null
}

/**
 * The module of the Markdown file that this YAML is the front matter of.
 *
 * If this was called on some random yaml file inside the project, this would return null.
 */
val YAMLFile.markdownModule: Module?
    get() {
        val host = InjectedLanguageManager.getInstance(project).getInjectionHost(this) ?: return null
        // Completion works on a copy of the file, which has no virtual file of its own
        return ModuleUtilCore.findModuleForPsiElement(host.containingFile.originalFile)
    }
