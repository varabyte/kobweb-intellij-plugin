package com.varabyte.kobweb.intellij.inspections.markdown.yaml

import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.ElementManipulators
import com.intellij.psi.PsiElementVisitor
import com.varabyte.kobweb.intellij.references.markdown.yaml.MarkdownImportReference
import com.varabyte.kobweb.intellij.util.kobweb.layout.kobwebGroup
import com.varabyte.kobweb.intellij.util.kobweb.markdown.yaml.isWritableKobwebFrontMatter
import com.varabyte.kobweb.intellij.util.kobweb.markdown.yaml.markdownModule
import com.varabyte.kobweb.intellij.util.kobweb.resolve
import com.varabyte.kobweb.intellij.util.kobweb.segmentRanges
import com.varabyte.kobweb.intellij.util.ux.UxGlobals
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.idea.base.projectStructure.toKaSourceModuleForProduction
import org.jetbrains.yaml.psi.YAMLFile
import org.jetbrains.yaml.psi.YAMLScalar
import org.jetbrains.yaml.psi.YamlPsiElementVisitor

/**
 * Reports front matter `imports` entries that don't point at anything, which breaks the generated page's code.
 */
class InvalidFrontMatterImportInspection : LocalInspectionTool() {
    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        val file = holder.file as? YAMLFile ?: return PsiElementVisitor.EMPTY_VISITOR
        if (!file.isWritableKobwebFrontMatter()) return PsiElementVisitor.EMPTY_VISITOR
        val kaModule = file.markdownModule?.toKaSourceModuleForProduction() ?: return PsiElementVisitor.EMPTY_VISITOR
        val group = file.kobwebGroup

        return object : YamlPsiElementVisitor() {
            override fun visitScalar(scalar: YAMLScalar) {
                val import = scalar.references.filterIsInstance<MarkdownImportReference>().firstOrNull()?.import
                    ?: return
                val path = import.path
                // Without the project's group, we can't resolve relative imports (see InvalidLayoutPathInspection)
                if (path.isRelative && group == null) return

                val valueRange = ElementManipulators.getValueTextRange(scalar)
                if (path.segments.any { it.isEmpty() }) {
                    holder.registerProblem(
                        scalar,
                        valueRange,
                        UxGlobals.textBundle.message(
                            "inspection.invalid.front.matter.import.malformed.display.text",
                            import.text,
                        ),
                    )
                    return
                }

                val unresolvedIndex = analyze(kaModule) {
                    path.segments.indices.firstOrNull { path.take(it + 1).resolve(group).isEmpty() }
                } ?: return
                holder.registerProblem(
                    scalar,
                    import.path.segmentRanges[unresolvedIndex].shiftRight(valueRange.startOffset),
                    UxGlobals.textBundle.message(
                        "inspection.invalid.front.matter.import.unresolved.display.text",
                        path.segments[unresolvedIndex],
                    ),
                )
            }
        }
    }
}
