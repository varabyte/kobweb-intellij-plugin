package com.varabyte.kobweb.intellij.references.markdown

import com.intellij.openapi.module.Module
import com.intellij.openapi.module.ModuleUtilCore
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiFileSystemItem
import com.intellij.psi.PsiManager
import com.intellij.psi.impl.source.resolve.reference.impl.providers.FileReferenceHelper
import com.varabyte.kobweb.intellij.util.kobweb.markdown.findMarkdownFolderContaining

/**
 * Resolves links that start with a slash from the Markdown folder of the file they're in, like Kobweb does.
 *
 * For example, `[Post](/blog/Post.md)` leads to `resources/markdown/blog/Post.md`.
 *
 * IntelliJ's Markdown plugin already handles relative links.
 */
class MarkdownFolderReferenceHelper : FileReferenceHelper() {
    override fun isMine(project: Project, hostFile: VirtualFile): Boolean {
        return findRoot(project, hostFile) != null
    }

    override fun getRoots(module: Module, hostFile: VirtualFile): Collection<PsiFileSystemItem> {
        return listOfNotNull(findRoot(module.project, hostFile))
    }

    override fun findRoot(project: Project, dstVFile: VirtualFile): PsiFileSystemItem? {
        val module = ModuleUtilCore.findModuleForFile(dstVFile, project) ?: return null
        val folder = module.findMarkdownFolderContaining(dstVFile) ?: return null
        return PsiManager.getInstance(project).findDirectory(folder)
    }
}
