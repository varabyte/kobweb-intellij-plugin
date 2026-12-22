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
import com.varabyte.kobweb.intellij.util.kobweb.route.RouteResolver
import com.varabyte.kobweb.intellij.util.kobweb.route.findPageRouteResolver
import org.jetbrains.jps.model.java.JavaResourceRootType
import org.jetbrains.kotlin.config.ResourceKotlinRootType
import org.jetbrains.kotlin.lexer.KtKeywordToken
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.name.isSubpackageOf
import java.util.Locale

/**
 * Returns the pages that Kobweb generates from the Markdown files in this module's Markdown folders, e.g.
 * `src/jsMain/resources/markdown`.
 *
 * Each page is defined by its Markdown file, even though Kobweb serves the Kotlin code it generates from it. That code
 * only exists after a build, and it's the Markdown file that users edit.
 */
fun Module.collectMarkdownPages(): List<PageDefinition> {
    val kobwebProject = findKobwebProject() ?: return emptyList()
    val markdown = kobwebProject.markdown ?: return emptyList()
    val pagesPackage = kobwebProject.qualifiedPagesPackage ?: return emptyList()
    val markdownPackage = kobwebProject.qualifiedMarkdownPackage ?: return emptyList()
    val routeResolver = findPageRouteResolver() ?: return emptyList()
    val psiManager = PsiManager.getInstance(project)

    val markdownPath = (markdown.markdownPath ?: KobwebModel.DEFAULT_MARKDOWN_PATH).trim('/')
    // Kotlin multiplatform modules mark their resources with Kotlin's own root type
    val markdownFolders = ModuleRootManager.getInstance(this)
        .getSourceRoots(setOf(JavaResourceRootType.RESOURCE, ResourceKotlinRootType))
        .mapNotNull { root -> root.findFileByRelativePath(markdownPath)?.takeIf { it.isDirectory } }

    return markdownFolders.flatMap { folder ->
        buildList {
            VfsUtilCore.iterateChildrenRecursively(folder, null) { file ->
                if (!file.isDirectory && file.extension == "md") {
                    val page = file.toPageDefinition(folder, markdownPackage, pagesPackage, routeResolver, psiManager)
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
    routeResolver: PageRouteResolver,
    psiManager: PsiManager,
): PageDefinition? {
    val dirs = VfsUtilCore.getRelativePath(parent, folder)?.split('/')?.filter { it.isNotEmpty() } ?: return null
    val pkg = dirs.fold(markdownPackage) { pkg, dir ->
        // Kobweb fails the build for folder names without a single valid character
        pkg.child(Name.identifier(dir.toPackageName().ifEmpty { return null }))
    }
    // Only markdown files whose code is generated under the pages package become pages
    if (!pkg.isSubpackageOf(pagesPackage)) return null

    // The generated page always gets an absolute route, made of the Markdown package's path under the pages package
    // and the Markdown file's folders as they're written (unlike Kotlin pages, these aren't converted to kebab-case)
    val packageDirs = markdownPackage.pathSegments().drop(pagesPackage.pathSegments().size).map { it.asString() }
    val routeWithoutSlug = "/" + (packageDirs + dirs).joinToString("") { dir -> "$dir/" }
    val slug = if (nameWithoutExtension.equals("index", ignoreCase = true)) "" else {
        RouteResolver.slugFor(nameWithoutExtension)
    }

    // The name of the generated file (and the start of the page function's name), e.g. "Post" for `post.md`
    val fileName = nameWithoutExtension.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
    val route = routeResolver.resolve(pkg, fileName, "$routeWithoutSlug$slug") ?: return null
    return PageDefinition("$pkg.${fileName}Page", route, psiManager.findFile(this))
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
