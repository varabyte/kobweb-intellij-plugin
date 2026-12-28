package com.varabyte.kobweb.intellij.inspections.markdown.yaml

import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.lang.injection.InjectedLanguageManager
import com.intellij.psi.PsiElementVisitor
import com.varabyte.kobweb.intellij.util.kobweb.markdown.FrontMatterKey
import com.varabyte.kobweb.intellij.util.kobweb.markdown.yaml.isWritableKobwebFrontMatter
import com.varabyte.kobweb.intellij.util.kobweb.route.findPages
import com.varabyte.kobweb.intellij.util.ux.UxGlobals
import org.jetbrains.yaml.psi.YAMLDocument
import org.jetbrains.yaml.psi.YAMLFile
import org.jetbrains.yaml.psi.YAMLKeyValue
import org.jetbrains.yaml.psi.YAMLScalar
import org.jetbrains.yaml.psi.YamlPsiElementVisitor

/**
 * Reports a front matter `routeOverride` that gives the page the same route as another page, which fails the build.
 */
class ConflictingFrontMatterRouteOverrideInspection : LocalInspectionTool() {
    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        if ((holder.file as? YAMLFile)?.isWritableKobwebFrontMatter() != true) return PsiElementVisitor.EMPTY_VISITOR

        return object : YamlPsiElementVisitor() {
            override fun visitKeyValue(keyValue: YAMLKeyValue) {
                if (keyValue.parentMapping?.parent !is YAMLDocument) return
                if (FrontMatterKey.fromText(keyValue.keyText) != FrontMatterKey.ROUTE_OVERRIDE) return
                // Values that aren't strings are reported separately (see WrongFrontMatterTypeInspection)
                val scalar = keyValue.value as? YAMLScalar ?: return

                val markdownFile = InjectedLanguageManager.getInstance(scalar.project).getTopLevelFile(scalar)
                val pages = markdownFile.findPages()
                val route = pages.firstOrNull { it.sourceElement == markdownFile }?.route ?: return
                val others = pages.filter { page -> page.sourceElement != markdownFile && page.route == route }
                if (others.isEmpty()) return

                holder.registerProblem(
                    scalar,
                    UxGlobals.textBundle.message(
                        "inspection.conflicting.routes.page.display.text",
                        route.value,
                        others.joinToString { other -> "`${other.displayName}`" },
                    ),
                )
            }
        }
    }
}
