package com.varabyte.kobweb.intellij.inspections.markdown

import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.LocalQuickFix
import com.intellij.codeInspection.ProblemHighlightType
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.openapi.module.Module
import com.intellij.openapi.module.ModuleUtilCore
import com.intellij.openapi.util.TextRange
import com.intellij.openapi.util.io.FileUtil
import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiElementVisitor
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import com.intellij.psi.impl.source.resolve.reference.impl.providers.FileReference
import com.intellij.psi.util.parentOfType
import com.varabyte.kobweb.intellij.quickfixes.markdown.ReplaceMarkdownLinkPathQuickFix
import com.varabyte.kobweb.intellij.util.kobweb.isInWritableKobwebProject
import com.varabyte.kobweb.intellij.util.kobweb.markdown.findMarkdownFolderContaining
import com.varabyte.kobweb.intellij.util.kobweb.markdown.findMarkdownFolders
import com.varabyte.kobweb.intellij.util.kobweb.route.findPages
import com.varabyte.kobweb.intellij.util.kobweb.route.hasDynamicSegments
import com.varabyte.kobweb.intellij.util.ux.UxGlobals
import org.intellij.plugins.markdown.lang.psi.MarkdownElementVisitor
import org.intellij.plugins.markdown.lang.psi.impl.MarkdownImage
import org.intellij.plugins.markdown.lang.psi.impl.MarkdownLinkDestination
import java.nio.file.InvalidPathException
import java.nio.file.Path

/**
 * Reports links to Markdown files that Kobweb can't turn into a route, which either fails the build or leaves a broken
 * link on the site.
 */
class InvalidMarkdownLinkInspection : LocalInspectionTool() {
    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        if (!holder.file.isInWritableKobwebProject()) return PsiElementVisitor.EMPTY_VISITOR
        val file = holder.file.virtualFile ?: return PsiElementVisitor.EMPTY_VISITOR
        val module = ModuleUtilCore.findModuleForFile(holder.file) ?: return PsiElementVisitor.EMPTY_VISITOR
        val folder = module.findMarkdownFolderContaining(file) ?: return PsiElementVisitor.EMPTY_VISITOR
        val relativePath = VfsUtilCore.getRelativePath(file, folder) ?: return PsiElementVisitor.EMPTY_VISITOR

        return object : MarkdownElementVisitor() {
            override fun visitLinkDestination(linkDestination: MarkdownLinkDestination) {
                // Kobweb only converts links, not images
                if (linkDestination.parentOfType<MarkdownImage>() != null) return

                val rangeInElement = linkDestination.text.let { text ->
                    if (text.startsWith('<') && text.endsWith('>')) TextRange(1, text.length - 1)
                    else TextRange.allOf(text)
                }
                val destination = rangeInElement.substring(linkDestination.text)
                // A query or fragment (e.g. "Post.md#intro") isn't part of the file path
                val linkPath = destination.substringBefore('?').substringBefore('#')
                if (!linkPath.endsWith(".md") || linkPath.contains("://")) return

                val linkPathRange = TextRange.from(rangeInElement.startOffset, linkPath.length)
                val target = module.findLinkedMarkdownFile(relativePath, linkPath)
                if (target == null) {
                    reportAnyLinkOnlyIntelliJResolves(linkDestination, linkPathRange)
                    return
                }
                val targetFile = PsiManager.getInstance(holder.project).findFile(target) ?: return
                val page = linkDestination.findPages().firstOrNull { page -> page.sourceElement == targetFile }
                when {
                    page == null -> holder.registerProblem(
                        linkDestination,
                        linkPathRange,
                        UxGlobals.textBundle.message("inspection.invalid.markdown.link.not.page.display.text"),
                    )

                    page.route.hasDynamicSegments -> holder.registerProblem(
                        linkDestination,
                        linkPathRange,
                        UxGlobals.textBundle.message(
                            "inspection.invalid.markdown.link.dynamic.route.display.text",
                            page.route.value,
                        ),
                    )
                }
            }

            /**
             * Reports a link to a file in a Markdown folder that IntelliJ finds but Kobweb doesn't, e.g. a path from the
             * resources folder like "/markdown/blog/Post.md", which Kobweb would find at "/blog/Post.md".
             *
             * Kobweb leaves links it can't resolve as is, which usually means a broken link on the site, so we offer a
             * quick fix to the path Kobweb expects.
             *
             * Note that links to files outside the Markdown folders, e.g. "../public/License.md", are left alone, as
             * those are often meant to serve the raw file.
             */
            private fun reportAnyLinkOnlyIntelliJResolves(
                linkDestination: MarkdownLinkDestination,
                linkPathRange: TextRange,
            ) {
                val resolved = linkDestination.references.filterIsInstance<FileReference>().lastOrNull()?.resolve()
                val resolvedFile = (resolved as? PsiFile)?.virtualFile ?: return
                val resolvedFolder = module.findMarkdownFolderContaining(resolvedFile) ?: return

                // Only offer a path that Kobweb resolves to the same file, which might not be the case if another
                // Markdown folder has a file at the same path
                val kobwebPath = "/" + (VfsUtilCore.getRelativePath(resolvedFile, resolvedFolder) ?: return)
                val fixes = buildList<LocalQuickFix> {
                    if (module.findLinkedMarkdownFile(relativePath, kobwebPath) == resolvedFile) {
                        add(ReplaceMarkdownLinkPathQuickFix(linkPathRange, kobwebPath))
                    }
                }.toTypedArray()
                holder.registerProblem(
                    linkDestination,
                    UxGlobals.textBundle.message("inspection.invalid.markdown.link.not.found.display.text"),
                    ProblemHighlightType.WARNING,
                    linkPathRange,
                    *fixes,
                )
            }
        }
    }
}

/**
 * Returns the Markdown file that a link in a Markdown file leads to, looked up the way Kobweb does (see `visit(link)`
 * in Kobweb's `KotlinRenderer` and `NodeCache.getRelative`).
 *
 * The link is resolved against [sourcePath], the linking file's path inside its Markdown folder, so a leading slash
 * means the folder itself. The result is then searched for in all Markdown folders, and paths that leave a folder
 * don't count.
 */
private fun Module.findLinkedMarkdownFile(sourcePath: String, linkPath: String): VirtualFile? {
    val path = try {
        Path.of(sourcePath).resolveSibling(linkPath).normalize()
    } catch (_: InvalidPathException) {
        return null
    }
    val relativePath = FileUtil.toSystemIndependentName(path.toString()).removePrefix("/")
    return findMarkdownFolders().firstNotNullOfOrNull { folder ->
        folder.findFileByRelativePath(relativePath)
            ?.takeIf { file -> !file.isDirectory && VfsUtilCore.isAncestor(folder, file, /* strict = */ true) }
    }
}
