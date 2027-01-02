package com.varabyte.kobweb.intellij.inspections.markdown

import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.openapi.module.ModuleUtilCore
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiElementVisitor
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.varabyte.kobweb.intellij.util.compose.isComposableFunctionType
import com.varabyte.kobweb.intellij.util.kobweb.isInWritableKobwebProject
import com.varabyte.kobweb.intellij.util.kobweb.layout.kobwebGroup
import com.varabyte.kobweb.intellij.util.kobweb.markdown.MarkdownKobwebCallCheckFile
import com.varabyte.kobweb.intellij.util.kobweb.markdown.MarkdownKobwebCallOccurrence
import com.varabyte.kobweb.intellij.util.kobweb.markdown.MarkdownKobwebCallParser
import com.varabyte.kobweb.intellij.util.kobweb.markdown.findKobwebCallOccurrences
import com.varabyte.kobweb.intellij.util.kobweb.markdown.findMarkdownImports
import com.varabyte.kobweb.intellij.util.kobweb.markdown.qualifyWith
import com.varabyte.kobweb.intellij.util.kobweb.markdown.segmentRanges
import com.varabyte.kobweb.intellij.util.kobweb.markdown.toImportDirective
import com.varabyte.kobweb.intellij.util.kobweb.resolve
import com.varabyte.kobweb.intellij.util.ux.UxGlobals
import org.intellij.plugins.markdown.lang.psi.impl.MarkdownParagraph
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.projectStructure.KaModule
import org.jetbrains.kotlin.analysis.api.symbols.KaNamedFunctionSymbol
import org.jetbrains.kotlin.idea.base.projectStructure.toKaSourceModuleForProduction

/**
 * Reports Kobweb calls in Markdown that would break the generated page's code.
 */
class InvalidMarkdownKobwebCallInspection : LocalInspectionTool() {
    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        if (!holder.file.isInWritableKobwebProject()) return PsiElementVisitor.EMPTY_VISITOR

        return object : PsiElementVisitor() {
            // Calls are checked together with the calls they're nested in, so the whole file is checked at once
            override fun visitFile(file: PsiFile) {
                val kaModule = ModuleUtilCore.findModuleForPsiElement(file)?.toKaSourceModuleForProduction() ?: return
                KobwebCallChecker(holder, file, kaModule).check()
            }
        }
    }
}

/** A Kobweb call in a Markdown document. */
private class FoundCall(val paragraph: MarkdownParagraph, val occurrence: MarkdownKobwebCallOccurrence) {
    val openingOffset = paragraph.textRange.startOffset + occurrence.openingRange.startOffset
}

private class KobwebCallChecker(private val holder: ProblemsHolder, file: PsiFile, private val kaModule: KaModule) {
    private val group = file.kobwebGroup
    private val imports = file.findMarkdownImports()
    private val fileText = file.viewProvider.contents
    private val calls = PsiTreeUtil.findChildrenOfType(file, MarkdownParagraph::class.java)
        .flatMap { paragraph -> paragraph.findKobwebCallOccurrences().map { FoundCall(paragraph, it) } }

    fun check() {
        val checkableCalls = calls.mapNotNull { found -> found.checkName()?.let { found to it } }.toMap()
        val childrenByParent = findChildrenByParent()

        val foundCalls = mutableMapOf<MarkdownKobwebCallCheckFile.Call, FoundCall>()
        fun FoundCall.toCheckCall(): MarkdownKobwebCallCheckFile.Call? {
            val call = checkableCalls[this] ?: return null
            // Calls nested in one that fails a check are left out, as they'd be missing what it passes to them
            val children = childrenByParent[this].orEmpty().mapNotNull { it.toCheckCall() }
            return MarkdownKobwebCallCheckFile.Call(call.qualifiedName, call.argumentsText, call.wrapsContent, children)
                .also { foundCalls[it] = this }
        }

        val importDirectives = imports.mapNotNull { it.toImportDirective(group) }
        for (root in childrenByParent[null].orEmpty()) {
            val call = root.toCheckCall() ?: continue
            val checkFile = MarkdownKobwebCallCheckFile.create(holder.project, kaModule, call, importDirectives)
            for (error in analyze(checkFile.file) { checkFile.findErrors() }) {
                val found = foundCalls.getValue(error.call)
                val range = error.rangeInArguments?.shiftRight(found.occurrence.argumentsRange.startOffset)
                    ?: found.occurrence.segmentRanges.last()
                holder.registerProblem(found.paragraph, range, error.message)
            }
        }
    }

    /** Groups the calls by the multi-line call whose content they're in, or by null if they aren't in one. */
    private fun findChildrenByParent(): Map<FoundCall?, List<FoundCall>> {
        val multilineCalls = calls.filter { it.occurrence.call.isMultiline }
        val blockEnds = MarkdownKobwebCallParser.findBlockEnds(fileText, multilineCalls.map { it.openingOffset }.toSet())
        val childrenByParent = mutableMapOf<FoundCall?, MutableList<FoundCall>>()
        val openCalls = ArrayDeque<FoundCall>()
        for (call in calls) {
            while (openCalls.isNotEmpty() && call.openingOffset >= blockEnds.getValue(openCalls.last().openingOffset)) {
                openCalls.removeLast()
            }
            childrenByParent.getOrPut(openCalls.lastOrNull()) { mutableListOf() }.add(call)
            if (call.occurrence.call.isMultiline) openCalls.addLast(call)
        }
        return childrenByParent
    }

    /**
     * Reports any problem with this call that can be found without checking its arguments, and returns the call to
     * check them with if there's none.
     */
    private fun FoundCall.checkName(): MarkdownKobwebCallCheckFile.Call? {
        val path = occurrence.call.path
        if (!path.isRelative && path.segments == listOf("")) {
            // Empty blocks won't break the code but there's no reason to write one
            holder.registerProblem(
                paragraph,
                occurrence.openingRange,
                UxGlobals.textBundle.message("inspection.invalid.markdown.kobweb.call.empty.display.text"),
            )
            return null
        }
        // Without the project's group, we can't resolve relative names (see InvalidLayoutPathInspection)
        if (path.isRelative && group == null) return null

        val segmentRanges = occurrence.segmentRanges
        if (path.segments.any { it.isEmpty() }) {
            val nameRange = TextRange(occurrence.pathOffset, segmentRanges.last().endOffset)
            holder.registerProblem(
                paragraph,
                nameRange,
                UxGlobals.textBundle.message(
                    "inspection.invalid.markdown.kobweb.call.malformed.display.text",
                    nameRange.substring(paragraph.text),
                ),
            )
            return null
        }

        val unresolvedIndex = analyze(kaModule) {
            fun qualifiedPrefix(size: Int) = path.take(size).qualifyWith(imports, group)
            if (qualifiedPrefix(path.segments.size) == null) return@analyze null
            path.segments.indices.firstOrNull { qualifiedPrefix(it + 1)?.resolve(group).isNullOrEmpty() }
        }
        if (unresolvedIndex != null) {
            holder.registerProblem(
                paragraph,
                segmentRanges[unresolvedIndex],
                UxGlobals.textBundle.message(
                    "inspection.invalid.markdown.kobweb.call.unresolved.display.text",
                    path.segments[unresolvedIndex],
                ),
            )
            return null
        }

        // Kobweb only passes the content as a trailing lambda if there is some
        val wrapsContent = occurrence.call.isMultiline && MarkdownKobwebCallParser.hasBlockContent(fileText, openingOffset)
        val canWrapContent = !wrapsContent || analyze(kaModule) {
            val targets = path.qualifyWith(imports, group)?.resolve(group).orEmpty()
            // Only functions are checked, so that other targets (e.g. class constructors) never get false errors
            targets.isEmpty() || targets.any { target ->
                target !is KaNamedFunctionSymbol ||
                    target.valueParameters.lastOrNull()?.returnType?.isComposableFunctionType == true
            }
        }
        if (!canWrapContent) {
            holder.registerProblem(
                paragraph,
                segmentRanges.last(),
                UxGlobals.textBundle.message(
                    "inspection.invalid.markdown.kobweb.call.no.content.parameter.display.text",
                    path.segments.last(),
                ),
            )
            return null
        }

        val qualifiedName = analyze(kaModule) { path.qualifyWith(imports, group) }
            ?.segments?.joinToString(".")
            ?: return null
        val call = MarkdownKobwebCallCheckFile.Call(
            qualifiedName,
            occurrence.argumentsRange.substring(paragraph.text),
            wrapsContent,
        )
        val syntaxError = MarkdownKobwebCallCheckFile.findSyntaxError(holder.project, call)
        if (syntaxError != null) {
            // A syntax error often lands past the arguments (e.g. where a missing closing parenthesis should go), so
            // it covers all of them
            val range = occurrence.argumentsRange.takeIf { !it.isEmpty } ?: segmentRanges.last()
            holder.registerProblem(paragraph, range, syntaxError)
            return null
        }
        return call
    }
}
