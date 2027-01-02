package com.varabyte.kobweb.intellij.util.kobweb.markdown

import com.intellij.codeInsight.lookup.LookupElement
import com.intellij.psi.PsiFile
import com.varabyte.kobweb.intellij.util.kobweb.QualifiedPath
import com.varabyte.kobweb.intellij.util.kobweb.createLookupElement
import com.varabyte.kobweb.intellij.util.kobweb.createMemberLookupElements
import com.varabyte.kobweb.intellij.util.kobweb.project.findKobwebProject
import com.varabyte.kobweb.intellij.util.kobweb.resolve
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.symbols.KaPackageSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSymbol
import org.jetbrains.kotlin.name.FqName

/**
 * An entry of Kobweb's Markdown `imports`, which Kobweb adds to the page it generates as an import directive.
 *
 * An entry is a fully qualified name or a package followed by `.*` (i.e. a wildcard import). If it is not a wildcard
 * import, the package can optionally be followed by an `as` alias. Entries that start with a period are relative to the
 * project's group.
 *
 * For example, `.components.widgets.Button as Btn` will result in the final page importing
 * `com.example.site.components.widgets.Button as Btn`.
 */
class MarkdownImport(val text: String) {
    private val pathText: String

    /** The name this import is given in the generated page, e.g. `Btn` for `.components.widgets.Button as Btn`. */
    val alias: String?

    init {
        val textParts = text.split(" as ", limit = 2)
        pathText = textParts[0]
        alias = textParts.getOrNull(1)
    }

    /** Whether this imports everything inside a package or class, e.g. `.components.widgets.*`. */
    val isWildcard: Boolean = pathText.endsWith("*")

    /**
     * The package or declaration this imports.
     *
     * For a wildcard import (e.g. `.components.widgets.*`), this is what the `*` is inside of.
     */
    val path: QualifiedPath = run {
        val qualifiedName = if (isWildcard) pathText.removeSuffix("*").removeSuffix(".") else pathText
        if (isWildcard && qualifiedName.isEmpty()) {
            QualifiedPath(emptyList(), isRelative = true)
        } else {
            QualifiedPath.parse(qualifiedName)
        }
    }
}

/**
 * Returns the imports that Kobweb adds to the page it generates from this Markdown file, from both the build script and
 * the file's front matter.
 */
fun PsiFile.findMarkdownImports(): List<MarkdownImport> {
    val buildScriptImports = findKobwebProject()?.markdown?.imports.orEmpty()
    val frontMatterImports = readFrontMatter()?.imports.orEmpty()
    return (buildScriptImports + frontMatterImports).map(::MarkdownImport)
}

/**
 * Returns the fully qualified path that this name points at in a page generated with the given [imports], or null if
 * [group] is null and the path can't be made absolute.
 *
 * In other words, for the returned path, [QualifiedPath.isRelative] is guaranteed to be false if not null.
 *
 * The receiving qualified path can be a short name. For example, with the group `com.example` and...
 * - with the import `.components.widgets.Button as Btn`, an input qualified path `Btn` becomes
 *   `com.example.components.widgets.Button`.
 * - with the import `.components.widgets.*`, an input qualified path `Icons.Home` becomes
 *   `com.example.components.widgets.Icons.Home` (assuming such a nested class exists there).
 * - the name `.components.widgets.Button` becomes `com.example.components.widgets.Button`.
 *
 * This method must be called inside an `analyze` block.
 */
context(_: KaSession)
fun QualifiedPath.qualifyWith(imports: List<MarkdownImport>, group: FqName?): QualifiedPath? {
    // A relative name starts at the group, so it can't be a short name
    if (isRelative) return withGroup(group)
    val firstSegment = segments.firstOrNull() ?: return this

    val explicitImport = imports.firstOrNull { import ->
        !import.isWildcard && (import.alias ?: import.path.segments.lastOrNull()) == firstSegment
    }
    if (explicitImport != null) return explicitImport.path.withGroup(group)?.plus(segments.drop(1))

    for (import in imports.filter { it.isWildcard }) {
        val importPath = import.path.withGroup(group) ?: continue
        // Like in Kotlin, a wildcard import doesn't bring in subpackages
        val matches = importPath.plus(listOf(firstSegment)).resolve(group)
        if (matches.any { it !is KaPackageSymbol }) return importPath.plus(segments)
    }
    return this
}

/**
 * Returns a completion entry for each short name that these imports bring into a page.
 *
 * For example, `Btn` for `.components.widgets.Button as Btn`, or each class and function of a package imported with
 * `.components.widgets.*`.
 *
 * @param include Which of the imported declarations to suggest.
 *
 * This method must be called inside an `analyze` block.
 */
context(_: KaSession)
fun List<MarkdownImport>.createShortNameLookupElements(
    group: FqName?,
    include: (KaSymbol) -> Boolean,
): List<LookupElement> {
    val explicitImportEntries = filter { !it.isWildcard }.mapNotNull { import ->
        val name = import.alias ?: import.path.segments.lastOrNull() ?: return@mapNotNull null
        import.path.withGroup(group)?.createLookupElement(group, name, include)
    }
    val wildcardImportEntries = filter { it.isWildcard }.flatMap { import ->
        val importPath = import.path.withGroup(group) ?: return@flatMap emptyList()
        // Like in Kotlin, a wildcard import doesn't bring in subpackages
        importPath.createMemberLookupElements(group) { it !is KaPackageSymbol && include(it) }
    }
    return explicitImportEntries + wildcardImportEntries
}

/**
 * Returns the import directive that Kobweb writes into the generated page for this import, e.g.
 * `import com.example.components.widgets.Button as Btn`, or null if it's relative and [group] is null.
 */
fun MarkdownImport.toImportDirective(group: FqName?): String? {
    val segments = path.withGroup(group)?.segments ?: return null
    return buildString {
        append("import ")
        append((if (isWildcard) segments + "*" else segments).joinToString("."))
        alias?.let { append(" as $it") }
    }
}

/** Returns this path with [group] filled in if it's relative, or null if it's relative and there's no group. */
private fun QualifiedPath.withGroup(group: FqName?): QualifiedPath? {
    if (!isRelative) return this
    if (group == null) return null
    return QualifiedPath(group.pathSegments().map { it.asString() } + segments, isRelative = false)
}

private fun QualifiedPath.plus(moreSegments: List<String>) = QualifiedPath(segments + moreSegments, isRelative)
