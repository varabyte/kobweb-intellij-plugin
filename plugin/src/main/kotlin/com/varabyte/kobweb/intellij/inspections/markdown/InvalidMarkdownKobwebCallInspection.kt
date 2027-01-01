package com.varabyte.kobweb.intellij.inspections.markdown

import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.openapi.module.ModuleUtilCore
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiElementVisitor
import com.varabyte.kobweb.intellij.util.kobweb.isInWritableKobwebProject
import com.varabyte.kobweb.intellij.util.kobweb.layout.kobwebGroup
import com.varabyte.kobweb.intellij.util.kobweb.markdown.findKobwebCallOccurrences
import com.varabyte.kobweb.intellij.util.kobweb.markdown.findMarkdownImports
import com.varabyte.kobweb.intellij.util.kobweb.markdown.qualifyWith
import com.varabyte.kobweb.intellij.util.kobweb.markdown.segmentRanges
import com.varabyte.kobweb.intellij.util.kobweb.resolve
import com.varabyte.kobweb.intellij.util.ux.UxGlobals
import org.intellij.plugins.markdown.lang.psi.MarkdownElementVisitor
import org.intellij.plugins.markdown.lang.psi.impl.MarkdownParagraph
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.idea.base.projectStructure.toKaSourceModuleForProduction

/**
 * Reports Kobweb calls in Markdown whose names don't point at anything, which breaks the generated page's code.
 */
class InvalidMarkdownKobwebCallInspection : LocalInspectionTool() {
    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        if (!holder.file.isInWritableKobwebProject()) return PsiElementVisitor.EMPTY_VISITOR
        val group = holder.file.kobwebGroup
        val imports = holder.file.findMarkdownImports()

        return object : MarkdownElementVisitor() {
            override fun visitParagraph(paragraph: MarkdownParagraph) {
                val occurrences = paragraph.findKobwebCallOccurrences()
                if (occurrences.isEmpty()) return
                val kaModule = ModuleUtilCore.findModuleForPsiElement(paragraph)?.toKaSourceModuleForProduction()
                    ?: return

                for (occurrence in occurrences) {
                    val path = occurrence.call.path
                    if (!path.isRelative && path.segments == listOf("")) {
                        // Empty blocks won't break the code but there's no reason to write one
                        holder.registerProblem(
                            paragraph,
                            occurrence.openingRange,
                            UxGlobals.textBundle.message("inspection.invalid.markdown.kobweb.call.empty.display.text"),
                        )
                        continue
                    }
                    // Without the project's group, we can't resolve relative names (see InvalidLayoutPathInspection)
                    if (path.isRelative && group == null) continue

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
                        continue
                    }

                    val unresolvedIndex = analyze(kaModule) {
                        fun qualifiedPrefix(size: Int) = path.take(size).qualifyWith(imports, group)
                        if (qualifiedPrefix(path.segments.size) == null) return@analyze null
                        path.segments.indices.firstOrNull { qualifiedPrefix(it + 1)?.resolve(group).isNullOrEmpty() }
                    } ?: continue
                    holder.registerProblem(
                        paragraph,
                        segmentRanges[unresolvedIndex],
                        UxGlobals.textBundle.message(
                            "inspection.invalid.markdown.kobweb.call.unresolved.display.text",
                            path.segments[unresolvedIndex],
                        ),
                    )
                }
            }
        }
    }
}
