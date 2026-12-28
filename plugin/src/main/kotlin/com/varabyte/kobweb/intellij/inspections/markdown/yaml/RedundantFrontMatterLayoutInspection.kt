package com.varabyte.kobweb.intellij.inspections.markdown.yaml

import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemHighlightType
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.lang.injection.InjectedLanguageManager
import com.intellij.openapi.module.ModuleUtilCore
import com.intellij.psi.PsiElementVisitor
import com.varabyte.kobweb.intellij.quickfixes.markdown.yaml.RemoveRedundantFrontMatterKeyQuickFix
import com.varabyte.kobweb.intellij.references.layout.LayoutPathReference
import com.varabyte.kobweb.intellij.util.kobweb.PackageShortcuts
import com.varabyte.kobweb.intellij.util.kobweb.layout.displayPath
import com.varabyte.kobweb.intellij.util.kobweb.layout.findDefaultLayoutForPackage
import com.varabyte.kobweb.intellij.util.kobweb.layout.kobwebGroup
import com.varabyte.kobweb.intellij.util.kobweb.markdown.FrontMatterKey
import com.varabyte.kobweb.intellij.util.kobweb.markdown.yaml.isWritableKobwebFrontMatter
import com.varabyte.kobweb.intellij.util.kobweb.project.findKobwebProject
import com.varabyte.kobweb.intellij.util.kobweb.route.findPages
import com.varabyte.kobweb.intellij.util.ux.UxGlobals
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.yaml.psi.YAMLFile
import org.jetbrains.yaml.psi.YAMLKeyValue
import org.jetbrains.yaml.psi.YAMLScalar
import org.jetbrains.yaml.psi.YamlPsiElementVisitor

/**
 * Reports a front matter `layout` that points at the layout the page would use anyway.
 *
 * Like [com.varabyte.kobweb.intellij.inspections.layout.RedundantLayoutInspection], this is only a weak warning, as
 * some users may prefer to be explicit.
 */
class RedundantFrontMatterLayoutInspection : LocalInspectionTool() {
    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        if ((holder.file as? YAMLFile)?.isWritableKobwebFrontMatter() != true) return PsiElementVisitor.EMPTY_VISITOR

        return object : YamlPsiElementVisitor() {
            override fun visitScalar(scalar: YAMLScalar) {
                val reference = scalar.references.filterIsInstance<LayoutPathReference>().firstOrNull() ?: return
                val keyValue = scalar.parent as? YAMLKeyValue ?: return
                val layoutFqn = reference.resolveLayout()?.fqn ?: return

                val markdownFile = InjectedLanguageManager.getInstance(scalar.project).getTopLevelFile(scalar)
                val page = markdownFile.findPages().firstOrNull { it.sourceElement == markdownFile } ?: return

                val buildScriptDefault = scalar.findKobwebProject()?.markdown?.defaultLayout
                val message = if (buildScriptDefault != null) {
                    val defaultFqn = PackageShortcuts(scalar.kobwebGroup).resolve(buildScriptDefault) ?: return
                    if (defaultFqn.asString() != layoutFqn) return
                    UxGlobals.textBundle.message("inspection.redundant.front.matter.layout.build.script.display.text")
                } else {
                    val module = ModuleUtilCore.findModuleForPsiElement(markdownFile) ?: return
                    val defaultLayout = module.findDefaultLayoutForPackage(FqName(page.fqn).parent()) ?: return
                    if (defaultLayout.layout.fqn != layoutFqn) return
                    UxGlobals.textBundle.message(
                        "inspection.redundant.front.matter.layout.default.layout.display.text",
                        defaultLayout.displayPath,
                    )
                }

                holder.registerProblem(
                    keyValue,
                    message,
                    ProblemHighlightType.LIKE_UNUSED_SYMBOL,
                    RemoveRedundantFrontMatterKeyQuickFix(FrontMatterKey.LAYOUT),
                )
            }
        }
    }
}
