package com.varabyte.kobweb.intellij.inspections.markdown.yaml

import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.lang.injection.InjectedLanguageManager
import com.intellij.psi.PsiElementVisitor
import com.varabyte.kobweb.intellij.inspections.route.reportAll
import com.varabyte.kobweb.intellij.util.kobweb.markdown.FrontMatterKey
import com.varabyte.kobweb.intellij.util.kobweb.markdown.yaml.isWritableKobwebFrontMatter
import com.varabyte.kobweb.intellij.util.kobweb.route.RouteValueProblem
import com.varabyte.kobweb.intellij.util.kobweb.route.findPages
import com.varabyte.kobweb.intellij.util.kobweb.route.repeatedDynamicNames
import com.varabyte.kobweb.intellij.util.kobweb.route.segments
import com.varabyte.kobweb.intellij.util.psi.ElementValue
import com.varabyte.kobweb.intellij.util.ux.UxGlobals
import org.jetbrains.yaml.psi.YAMLDocument
import org.jetbrains.yaml.psi.YAMLFile
import org.jetbrains.yaml.psi.YAMLKeyValue
import org.jetbrains.yaml.psi.YAMLScalar
import org.jetbrains.yaml.psi.YamlPsiElementVisitor

/**
 * Reports a front matter `routeOverride` that Kobweb will reject when building the site.
 */
class InvalidFrontMatterRouteOverrideInspection : LocalInspectionTool() {
    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        if ((holder.file as? YAMLFile)?.isWritableKobwebFrontMatter() != true) return PsiElementVisitor.EMPTY_VISITOR

        return object : YamlPsiElementVisitor() {
            override fun visitKeyValue(keyValue: YAMLKeyValue) {
                if (keyValue.parentMapping?.parent !is YAMLDocument) return
                if (FrontMatterKey.fromText(keyValue.keyText) != FrontMatterKey.ROUTE_OVERRIDE) return
                // Values that aren't strings are reported separately (see WrongFrontMatterTypeInspection)
                val scalar = keyValue.value as? YAMLScalar ?: return
                // Kobweb treats blank overrides the same as no override
                val routeOverride = ElementValue.tryCreate(scalar) { textValue.takeIf { it.isNotBlank() } } ?: return

                val problems = RouteValueProblem.findIn(routeOverride.value)
                if (problems.isNotEmpty()) {
                    problems.reportAll(holder, routeOverride)
                    return
                }

                val markdownFile = InjectedLanguageManager.getInstance(scalar.project).getTopLevelFile(scalar)
                val route = markdownFile.findPages().firstOrNull { it.sourceElement == markdownFile }?.route ?: return
                if (route.segments.first() == "api") {
                    holder.registerProblem(
                        scalar,
                        UxGlobals.textBundle.message("inspection.invalid.route.reserved.api.display.text", route.value),
                    )
                }

                // Dynamic values are read by name, so only one of each repeated name's values can be read
                val repeatedNames = route.repeatedDynamicNames
                if (repeatedNames.isNotEmpty()) {
                    holder.registerProblem(
                        scalar,
                        UxGlobals.textBundle.message(
                            "inspection.invalid.route.repeated.dynamic.names.display.text",
                            route.value,
                            repeatedNames.joinToString { "\"$it\"" },
                        ),
                    )
                }
            }
        }
    }
}
