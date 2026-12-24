package com.varabyte.kobweb.intellij.util.kobweb.markdown

import com.intellij.openapi.module.Module
import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.psi.PsiManager
import com.varabyte.kobweb.intellij.model.MarkdownFolder
import com.varabyte.kobweb.intellij.util.kobweb.project.findKobwebProject
import com.varabyte.kobweb.intellij.util.kobweb.project.findQualifiedMarkdownPackage
import com.varabyte.kobweb.intellij.util.kobweb.project.qualifiedPagesPackage
import com.varabyte.kobweb.intellij.util.kobweb.route.PageDefinition
import com.varabyte.kobweb.intellij.util.kobweb.route.PageRouteResolver
import org.jetbrains.kotlin.lexer.KtKeywordToken
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.name.isSubpackageOf

private fun MarkdownFolder.findDirectory(): VirtualFile? {
    return VirtualFileManager.getInstance().findFileByUrl(url)?.takeIf { it.isDirectory }
}

/**
 * Returns the folders that Kobweb looks for this module's Markdown files in, e.g. `src/jsMain/resources/markdown`.
 *
 * Folders that don't exist are left out, e.g. those with generated files before the first build.
 *
 * This is empty if the module doesn't apply Kobweb's Markdown plugin.
 */
fun Module.findMarkdownFolders(): List<VirtualFile> {
    return findKobwebProject()?.markdown?.folders.orEmpty().mapNotNull { it.findDirectory() }
}

/** Returns the Markdown folder (see [findMarkdownFolders]) that [file] is in, at any depth. */
fun Module.findMarkdownFolderContaining(file: VirtualFile): VirtualFile? {
    return findMarkdownFolders().firstOrNull { VfsUtilCore.isAncestor(it, file, /* strict = */ true) }
}

/**
 * Returns the pages that Kobweb generates from the Markdown files in this module's Markdown folders (see
 * [findMarkdownFolders]).
 *
 * Each page is defined by its Markdown file, even though Kobweb serves the Kotlin code it generates from it. That code
 * only exists after a build, and it's the Markdown file that users edit.
 */
fun Module.collectMarkdownPages(): List<PageDefinition> {
    val kobwebProject = findKobwebProject() ?: return emptyList()
    val pagesPackage = kobwebProject.qualifiedPagesPackage ?: return emptyList()
    val psiManager = PsiManager.getInstance(project)

    return kobwebProject.markdown?.folders.orEmpty().flatMap { folder ->
        val directory = folder.findDirectory() ?: return@flatMap emptyList()
        val markdownPackage = kobwebProject.findQualifiedMarkdownPackage(folder) ?: return@flatMap emptyList()
        buildList {
            // Walk the files directly, as IntelliJ doesn't index generated ones (they're usually in an excluded folder)
            VfsUtilCore.iterateChildrenRecursively(directory, null) { file ->
                if (!file.isDirectory && file.extension == "md") {
                    val page = file.toPageDefinition(directory, markdownPackage, pagesPackage, psiManager)
                    if (page != null) add(page)
                }
                true
            }
        }
    }
}

/**
 * Mirrors what Kobweb's Markdown plugin generates for a Markdown file (see `ConvertMarkdownTask` and `KotlinRenderer`
 * in Kobweb), i.e. a page function annotated with `@Page`, which Kobweb's KSP processor then turns into a route.
 */
private fun VirtualFile.toPageDefinition(
    folder: VirtualFile,
    markdownPackage: FqName,
    pagesPackage: FqName,
    psiManager: PsiManager,
): PageDefinition? {
    val relativePath = VfsUtilCore.getRelativePath(this, folder) ?: return null
    val dirs = relativePath.split('/').dropLast(1)
    val folderNames = mutableMapOf<FqName, String>()
    val pkg = dirs.fold(markdownPackage) { parentPkg, dir ->
        // Kobweb fails the build for folder names without a single valid character
        parentPkg.child(Name.identifier(dir.toPackageName().ifEmpty { return null })).also { folderNames[it] = dir }
    }
    // Only markdown files whose code is generated under the pages package become pages
    if (!pkg.isSubpackageOf(pagesPackage)) return null

    val markdownFile = psiManager.findFile(this)
    val frontMatter = markdownFile?.readFrontMatter()

    // Kobweb fails the build for file names without a single valid character, even if the front matter sets a name
    val kotlinName = nameWithoutExtension.toKotlinName().ifEmpty { return null }
    val funName = frontMatter?.funName ?: "${kotlinName}Page"

    // Unlike Kotlin pages, whose packages are converted to kebab-case, Markdown pages use folder names in their route as
    // they're written. Therefore, pass those values straight into PageRouteResolver, so it leaves them alone.
    val packageMappings = generateSequence(pkg) { it.parent() }
        .takeWhile { it != pagesPackage }
        .associateWith { folderNames[it] ?: it.shortName().asString() }
    val route = PageRouteResolver(pagesPackage, packageMappings)
        .resolve(pkg, nameWithoutExtension, frontMatter?.routeOverride) ?: return null
    return PageDefinition("$pkg.$funName", route, markdownFile, displayName = relativePath)
}

/**
 * Converts a file name (without its extension) into a valid Kotlin name that compiles.
 */
private fun String.toKotlinName(): String {
    val kotlinName = map { if (it.isLetterOrDigit() || it == '_') it else ' ' }
        .joinToString("")
        .split(' ')
        .joinToString("") { part -> part.replaceFirstChar { it.uppercase() } }
    return if (kotlinName.firstOrNull()?.isDigit() == true) "_$kotlinName" else kotlinName
}

/**
 * Converts a folder name into a valid package name, the way Kobweb does for the code it generates from Markdown files
 * (see `toPackageName` in Kobweb), e.g. "blog-posts" to "blog_posts" or "2024" to "_2024".
 */
private fun String.toPackageName(): String {
    var packageName = replace('-', '_').filter { it.isLetterOrDigit() || it == '_' }
    if (packageName.firstOrNull()?.isDigit() == true) packageName = "_$packageName"
    if (KtTokens.KEYWORDS.types.any { (it as? KtKeywordToken)?.value == packageName }) packageName = "${packageName}_"
    return packageName
}
