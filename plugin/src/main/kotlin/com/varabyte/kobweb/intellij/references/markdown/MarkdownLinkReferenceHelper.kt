package com.varabyte.kobweb.intellij.references.markdown

import com.intellij.openapi.module.Module
import com.intellij.openapi.module.ModuleUtilCore
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiFileSystemItem
import com.intellij.psi.PsiManager
import com.intellij.psi.impl.source.resolve.reference.impl.providers.FileReferenceHelper
import com.varabyte.kobweb.intellij.util.kobweb.markdown.findMarkdownFolderContaining
import com.varabyte.kobweb.intellij.util.kobweb.route.findPublicFolders

/**
 * Resolves absolute links in Markdown pages.
 *
 * This follows Kobweb's rules, where an absolute path should be grounded in either one of the project's Markdown
 * folders (for linking to other Markdown pages) or public folders (for linking to assets).
 *
 * For example, `[Post](/blog/Post.md)` leads to `resources/markdown/blog/Post.md`, and `![Logo](/images/logo.png)`
 * to `resources/public/images/logo.png`.
 *
 * IntelliJ's Markdown plugin already handles relative links.
 */
class MarkdownLinkReferenceHelper : FileReferenceHelper() {
    override fun isMine(project: Project, hostFile: VirtualFile): Boolean {
        return findMarkdownFolder(project, hostFile) != null
    }

    // When a linked file moves, the default asks the other overload about the moved file instead of the Markdown file
    // with the link, which would skip this helper for public files
    @Suppress("UnstableApiUsage")
    override fun isMine(project: Project, contextFile: VirtualFile, referencedFile: VirtualFile): Boolean {
        return isMine(project, contextFile)
    }

    /** Returns the directories that links with a leading slash resolve from, for links in or to [file]. */
    private fun getRoots(project: Project, file: VirtualFile): List<PsiFileSystemItem> {
        val psiManager = PsiManager.getInstance(project)
        val psiItem = if (file.isDirectory) psiManager.findDirectory(file) else psiManager.findFile(file)
        return (listOfNotNull(findMarkdownFolder(project, file)) + psiItem?.findPublicFolders().orEmpty())
            .mapNotNull { psiManager.findDirectory(it) }
    }

    override fun getRoots(module: Module, hostFile: VirtualFile): Collection<PsiFileSystemItem> {
        return getRoots(module.project, hostFile)
    }

    override fun findRoot(project: Project, dstVFile: VirtualFile): PsiFileSystemItem? {
        return getRoots(project, dstVFile)
            .firstOrNull { VfsUtilCore.isAncestor(it.virtualFile, dstVFile, /* strict = */ true) }
    }

    private fun findMarkdownFolder(project: Project, file: VirtualFile): VirtualFile? {
        val module = ModuleUtilCore.findModuleForFile(file, project) ?: return null
        return module.findMarkdownFolderContaining(file)
    }
}
