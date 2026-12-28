package com.varabyte.kobweb.intellij.inspections.markdown.yaml

import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemHighlightType
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.lang.injection.InjectedLanguageManager
import com.intellij.openapi.module.ModuleUtilCore
import com.intellij.psi.PsiElementVisitor
import com.varabyte.kobweb.intellij.quickfixes.markdown.yaml.RemoveRedundantFrontMatterKeyQuickFix
import com.varabyte.kobweb.intellij.quickfixes.route.ReplaceRouteValueQuickFix
import com.varabyte.kobweb.intellij.util.kobweb.markdown.FrontMatterKey
import com.varabyte.kobweb.intellij.util.kobweb.markdown.resolveMarkdownRoute
import com.varabyte.kobweb.intellij.util.kobweb.markdown.yaml.isWritableKobwebFrontMatter
import com.varabyte.kobweb.intellij.util.kobweb.route.RouteValueProblem
import com.varabyte.kobweb.intellij.util.kobweb.route.RouteValueSimplification
import com.varabyte.kobweb.intellij.util.ux.UxGlobals
import org.jetbrains.yaml.psi.YAMLDocument
import org.jetbrains.yaml.psi.YAMLFile
import org.jetbrains.yaml.psi.YAMLKeyValue
import org.jetbrains.yaml.psi.YAMLScalar
import org.jetbrains.yaml.psi.YamlPsiElementVisitor

/**
 * Reports a front matter `routeOverride` that doesn't change the page's route, or that could be written more simply.
 */
class RedundantFrontMatterRouteOverrideInspection : LocalInspectionTool() {
    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        if ((holder.file as? YAMLFile)?.isWritableKobwebFrontMatter() != true) return PsiElementVisitor.EMPTY_VISITOR

        return object : YamlPsiElementVisitor() {
            override fun visitKeyValue(keyValue: YAMLKeyValue) {
                if (keyValue.parentMapping?.parent !is YAMLDocument) return
                if (FrontMatterKey.fromText(keyValue.keyText) != FrontMatterKey.ROUTE_OVERRIDE) return
                // Values that aren't strings are reported separately (see WrongFrontMatterTypeInspection)
                val scalar = keyValue.value as? YAMLScalar ?: return
                val routeOverride = scalar.textValue
                // Invalid overrides are reported separately, so don't pile on
                if (RouteValueProblem.findIn(routeOverride).isNotEmpty()) return

                val markdownFile = InjectedLanguageManager.getInstance(scalar.project).getTopLevelFile(scalar)
                val file = markdownFile.virtualFile ?: return
                val module = ModuleUtilCore.findModuleForPsiElement(markdownFile) ?: return
                val simplification = RouteValueSimplification.forRouteOverride(
                    file.nameWithoutExtension,
                    routeOverride,
                ) { override -> module.resolveMarkdownRoute(file, override) }
                when (simplification) {
                    RouteValueSimplification.Redundant -> holder.registerProblem(
                        keyValue,
                        UxGlobals.textBundle.message(
                            "inspection.redundant.route.override.display.text",
                            module.resolveMarkdownRoute(file, routeOverride = null)?.value.orEmpty(),
                        ),
                        ProblemHighlightType.LIKE_UNUSED_SYMBOL,
                        RemoveRedundantFrontMatterKeyQuickFix(FrontMatterKey.ROUTE_OVERRIDE),
                    )

                    is RouteValueSimplification.Shorten -> holder.registerProblem(
                        scalar,
                        UxGlobals.textBundle.message(
                            "inspection.redundant.route.shorten.display.text",
                            simplification.simplerValue,
                        ),
                        ReplaceRouteValueQuickFix(simplification.simplerValue),
                    )

                    null -> {}
                }
            }
        }
    }
}
