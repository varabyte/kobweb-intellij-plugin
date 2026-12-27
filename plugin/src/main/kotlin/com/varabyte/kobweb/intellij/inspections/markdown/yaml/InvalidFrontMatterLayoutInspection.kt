package com.varabyte.kobweb.intellij.inspections.markdown.yaml

import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElementVisitor
import com.varabyte.kobweb.intellij.references.layout.LayoutPathReference
import com.varabyte.kobweb.intellij.util.kobweb.markdown.yaml.isWritableKobwebFrontMatter
import com.varabyte.kobweb.intellij.util.kobweb.project.findKobwebProject
import com.varabyte.kobweb.intellij.util.ux.UxGlobals
import org.jetbrains.yaml.psi.YAMLFile
import org.jetbrains.yaml.psi.YAMLScalar
import org.jetbrains.yaml.psi.YamlPsiElementVisitor

/**
 * Reports a front matter `layout` that doesn't point at a layout, which fails the build.
 */
class InvalidFrontMatterLayoutInspection : LocalInspectionTool() {
    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        if ((holder.file as? YAMLFile)?.isWritableKobwebFrontMatter() != true) return PsiElementVisitor.EMPTY_VISITOR

        return object : YamlPsiElementVisitor() {
            override fun visitScalar(scalar: YAMLScalar) {
                val reference = scalar.references.filterIsInstance<LayoutPathReference>().firstOrNull() ?: return
                // An empty layout opts the page out of its default layout
                if (reference.path.isEmpty()) return
                // Without the project's group, we can't resolve relative paths (see InvalidLayoutPathInspection)
                if (reference.path.startsWith('.') && scalar.findKobwebProject()?.group == null) return

                if (reference.resolveLayout() == null) {
                    holder.registerProblem(
                        scalar,
                        reference.pathRange,
                        UxGlobals.textBundle.message(
                            "inspection.invalid.layout.path.not.found.display.text",
                            reference.path,
                        ),
                    )
                }
            }
        }
    }
}
