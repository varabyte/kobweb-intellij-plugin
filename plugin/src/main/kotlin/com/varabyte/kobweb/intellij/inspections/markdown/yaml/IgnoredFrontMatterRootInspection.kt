package com.varabyte.kobweb.intellij.inspections.markdown.yaml

import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemHighlightType
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElementVisitor
import com.varabyte.kobweb.intellij.quickfixes.markdown.yaml.RemoveRedundantFrontMatterKeyQuickFix
import com.varabyte.kobweb.intellij.util.kobweb.markdown.FrontMatterKey
import com.varabyte.kobweb.intellij.util.kobweb.markdown.yaml.isWritableKobwebFrontMatter
import com.varabyte.kobweb.intellij.util.kobweb.project.findKobwebProject
import com.varabyte.kobweb.intellij.util.ux.UxGlobals
import org.jetbrains.yaml.psi.YAMLDocument
import org.jetbrains.yaml.psi.YAMLFile
import org.jetbrains.yaml.psi.YAMLKeyValue
import org.jetbrains.yaml.psi.YamlPsiElementVisitor

/**
 * Reports a front matter `root` that has no effect because the page also has a layout.
 */
class IgnoredFrontMatterRootInspection : LocalInspectionTool() {
    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        if ((holder.file as? YAMLFile)?.isWritableKobwebFrontMatter() != true) return PsiElementVisitor.EMPTY_VISITOR

        return object : YamlPsiElementVisitor() {
            override fun visitKeyValue(keyValue: YAMLKeyValue) {
                if (keyValue.keyText != FrontMatterKey.ROOT.text) return
                val mapping = keyValue.parentMapping ?: return
                if (mapping.parent !is YAMLDocument || keyValue.valueText.isBlank()) return

                val messageKey = when {
                    mapping.getKeyValueByKey(FrontMatterKey.LAYOUT.text) != null ->
                        "inspection.ignored.front.matter.root.layout.display.text"
                    keyValue.findKobwebProject()?.markdown?.defaultLayout != null ->
                        "inspection.ignored.front.matter.root.build.script.display.text"
                    else -> return
                }
                holder.registerProblem(
                    keyValue,
                    UxGlobals.textBundle.message(messageKey),
                    ProblemHighlightType.LIKE_UNUSED_SYMBOL,
                    RemoveRedundantFrontMatterKeyQuickFix(FrontMatterKey.ROOT),
                )
            }
        }
    }
}
