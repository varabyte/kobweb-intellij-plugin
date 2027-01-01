package com.varabyte.kobweb.intellij.util.kobweb

import com.intellij.codeInsight.lookup.LookupElement
import com.intellij.codeInsight.lookup.LookupElementBuilder
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiNamedElement
import org.jetbrains.kotlin.analysis.api.KaExperimentalApi
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.symbols.KaClassKind
import org.jetbrains.kotlin.analysis.api.symbols.KaClassSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaDeclarationSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaPackageSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSymbolVisibility
import org.jetbrains.kotlin.analysis.api.symbols.markers.KaNamedSymbol
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name

/**
 * A dot-separated path to a package or declaration, which may be relative to the project's group.
 *
 * For example, the relative path `.components.widgets.Button` has the segments `components`, `widgets`, and
 * `Button`.
 *
 * @property segments The dot-separated parts of this path. A segment can be empty, e.g. for `.components..Button`.
 */
class QualifiedPath(val segments: List<String>, val isRelative: Boolean) {
    companion object {
        /** Parses a path like `.components.widgets.Button`, where a leading period makes it relative. */
        fun parse(text: String) = QualifiedPath(text.removePrefix(".").split('.'), isRelative = text.startsWith('.'))
    }

    /** Returns a path made of the first [n] segments of this one. */
    fun take(n: Int) = QualifiedPath(segments.take(n), isRelative)
}

/** The range of each segment within the text that [QualifiedPath.parse] would parse this path from. */
val QualifiedPath.segmentRanges: List<TextRange>
    get() {
        var segmentStart = if (isRelative) 1 else 0
        return segments.map { segment ->
            TextRange.from(segmentStart, segment.length).also { segmentStart += segment.length + 1 }
        }
    }

/**
 * Returns the packages and declarations that this path points at.
 *
 * There can be several, e.g. all overloads of a function. An empty path points at the root package (the unnamed package
 * that all top-level packages live in), or at the [group]'s package if it's relative.
 *
 * Returns an empty list if nothing matches, or if this path is relative but [group] is unknown.
 *
 * This method must be called inside an `analyze` block.
 */
context(kaSession: KaSession)
fun QualifiedPath.resolve(group: FqName?): List<KaSymbol> = with(kaSession) {
    val start = (if (isRelative) group?.let(::findPackage) else rootPackageSymbol) ?: return emptyList()
    var matches: List<KaSymbol> = listOf(start)
    for (segment in segments) {
        // Technically, a package and a lowercase class can share a name. Naming conventions make that clash unlikely,
        // so if it ever happens, just pick the package, like Kotlin's own import resolution does
        val container = matches.firstOrNull { it is KaPackageSymbol } ?: matches.firstOrNull { it is KaClassSymbol }
            ?: return emptyList()
        matches = container.findImportableMembers(segment)
    }
    return matches
}

/**
 * Returns everything an import can name inside what this path points at, e.g. the subpackages, classes, and top-level
 * functions of a package.
 *
 * This method must be called inside an `analyze` block.
 */
context(_: KaSession)
private fun QualifiedPath.findImportableMembers(group: FqName?): List<KaSymbol> {
    return resolve(group).flatMap { it.findImportableMembers() }
}

/**
 * Returns a completion entry for each name that an import can use inside what this path points at.
 *
 * Declarations that share a name, like overloads of a function, get a single entry.
 *
 * @param include Which members to suggest, e.g. to leave out subpackages.
 *
 * This method must be called inside an `analyze` block.
 */
context(_: KaSession)
fun QualifiedPath.createMemberLookupElements(
    group: FqName?,
    include: (KaSymbol) -> Boolean = { true },
): List<LookupElement> {
    return findImportableMembers(group)
        .filter(include)
        .distinctBy { it.importName }
        .map { it.createLookupElement(it.importName) }
}

/**
 * Returns a completion entry that inserts [name] for what this path points at, or null if it points at nothing that
 * [include] accepts.
 *
 * This method must be called inside an `analyze` block.
 */
context(_: KaSession)
fun QualifiedPath.createLookupElement(
    group: FqName?,
    name: String,
    include: (KaSymbol) -> Boolean = { true },
): LookupElement? {
    return resolve(group).firstOrNull(include)?.createLookupElement(name)
}

private fun KaSymbol.createLookupElement(name: String): LookupElement {
    val target = psi
    return when {
        target is PsiNamedElement && target.name == name -> LookupElementBuilder.createWithIcon(target)
        // E.g. an import alias, which still deserves the icon of what it stands for
        target != null -> LookupElementBuilder.create(target, name).withIcon(target.getIcon(0))
        else -> LookupElementBuilder.create(name)
    }
}

private val KaSymbol.importName: String
    get() = when (this) {
        is KaPackageSymbol -> fqName.shortName().asString()
        is KaNamedSymbol -> name.asString()
        else -> ""
    }

/**
 * Returns what an import can name inside this package or class (e.g. subpackages, classes, and top-level functions of
 * a package), either all of them or only those called [name].
 *
 * This method must be called inside an `analyze` block.
 */
context(kaSession: KaSession)
private fun KaSymbol.findImportableMembers(name: String? = null): List<KaSymbol> = with(kaSession) {
    if (name?.isEmpty() == true) return emptyList()
    val nameFilter: (Name) -> Boolean = { name == null || it.asString() == name }
    val members = when (val symbol = this@findImportableMembers) {
        is KaPackageSymbol -> {
            val subpackages = if (name != null) {
                listOfNotNull(findPackage(symbol.fqName.child(Name.identifier(name)))).asSequence()
            } else {
                symbol.findAllSubpackages()
            }
            val scope = symbol.packageScope
            subpackages + scope.classifiers(nameFilter) + scope.callables(nameFilter)
        }

        is KaClassSymbol -> {
            val staticScope = symbol.staticDeclaredMemberScope
            val staticMembers = staticScope.classifiers(nameFilter) + staticScope.callables(nameFilter)
            // Unlike other classes, objects let you import their members
            if (symbol.classKind == KaClassKind.OBJECT || symbol.classKind == KaClassKind.COMPANION_OBJECT) {
                staticMembers + symbol.declaredMemberScope.callables(nameFilter)
            } else {
                staticMembers
            }
        }

        else -> emptySequence()
    }
    // Other files, like the generated page, can't see private declarations
    // NOTE: The platform uses `createUseSiteVisibilityChecker` in its own code, but that is experimental and only works
    // from within a Kotlin source file. So here, just stripping out private members is a rough, simpler heuristic,
    // worst case giving us completions to internal values from other modules.
    return members.filter { (it as? KaDeclarationSymbol)?.visibility != KaSymbolVisibility.PRIVATE }.toList()
}

/**
 * Returns every direct subpackage of this package.
 *
 * This method must be called inside an `analyze` block.
 */
// This uses the experimental `getPackageSymbols`, as the Analysis API has no stable way to list subpackages. Only
// completion needs it (lookups by name use `findPackage`), so if it ever breaks, checking imports still works.
@OptIn(KaExperimentalApi::class)
context(kaSession: KaSession)
private fun KaPackageSymbol.findAllSubpackages(): Sequence<KaPackageSymbol> = with(kaSession) {
    packageScope.getPackageSymbols()
}
