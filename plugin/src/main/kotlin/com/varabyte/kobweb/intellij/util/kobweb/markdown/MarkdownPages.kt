package com.varabyte.kobweb.intellij.util.kobweb.markdown

import com.intellij.openapi.module.Module
import com.intellij.openapi.roots.ModuleRootManager
import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiManager
import com.varabyte.kobweb.intellij.model.KobwebModel
import com.varabyte.kobweb.intellij.util.kobweb.project.findKobwebProject
import com.varabyte.kobweb.intellij.util.kobweb.project.qualifiedMarkdownPackage
import com.varabyte.kobweb.intellij.util.kobweb.project.qualifiedPagesPackage
import com.varabyte.kobweb.intellij.util.kobweb.route.PageDefinition
import com.varabyte.kobweb.intellij.util.kobweb.route.PageRouteResolver
import org.jetbrains.jps.model.java.JavaResourceRootType
import org.jetbrains.kotlin.config.ResourceKotlinRootType
import org.jetbrains.kotlin.lexer.KtKeywordToken
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.name.isSubpackageOf

/**
 * Returns the folders in this module that Kobweb looks for Markdown files in, e.g. `src/jsMain/resources/markdown`.
 *
 * This is empty if the module doesn't apply Kobweb's Markdown plugin.
 */
fun Module.findMarkdownFolders(): List<VirtualFile> {
    val markdown = findKobwebProject()?.markdown ?: return emptyList()
    val markdownPath = (markdown.markdownPath ?: KobwebModel.DEFAULT_MARKDOWN_PATH).trim('/')
    // Kotlin multiplatform modules mark their resources with Kotlin's own root type
    return ModuleRootManager.getInstance(this)
        .getSourceRoots(setOf(JavaResourceRootType.RESOURCE, ResourceKotlinRootType))
        .mapNotNull { root -> root.findFileByRelativePath(markdownPath)?.takeIf { it.isDirectory } }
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
    val markdownPackage = kobwebProject.qualifiedMarkdownPackage ?: return emptyList()
    val psiManager = PsiManager.getInstance(project)

    return findMarkdownFolders().flatMap { folder ->
        buildList {
            VfsUtilCore.iterateChildrenRecursively(folder, null) { file ->
                if (!file.isDirectory && file.extension == "md") {
                    val page = file.toPageDefinition(folder, markdownPackage, pagesPackage, psiManager)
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
    val dirs = VfsUtilCore.getRelativePath(parent, folder)?.split('/')?.filter { it.isNotEmpty() } ?: return null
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
    return PageDefinition("$pkg.$funName", route, markdownFile)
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
