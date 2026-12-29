package com.varabyte.kobweb.intellij.inspections.markdown.yaml

import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElementVisitor
import com.varabyte.kobweb.intellij.util.kobweb.markdown.FrontMatterKey
import com.varabyte.kobweb.intellij.util.kobweb.markdown.yaml.isWritableKobwebFrontMatter
import com.varabyte.kobweb.intellij.util.ux.UxGlobals
import org.jetbrains.kotlin.psi.psiUtil.isIdentifier
import org.jetbrains.yaml.psi.YAMLDocument
import org.jetbrains.yaml.psi.YAMLFile
import org.jetbrains.yaml.psi.YAMLKeyValue
import org.jetbrains.yaml.psi.YAMLScalar
import org.jetbrains.yaml.psi.YamlPsiElementVisitor

/**
 * Reports a front matter `funName` that can't be the name of the generated page function.
 */
// Kobweb pastes the name into the generated code as is (e.g. `fun MyPage()` and `fun initMyPage(...)`), so a name that
// needs backticks fails too, as does an empty one.
class InvalidFrontMatterFunNameInspection : LocalInspectionTool() {
    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        if ((holder.file as? YAMLFile)?.isWritableKobwebFrontMatter() != true) return PsiElementVisitor.EMPTY_VISITOR

        return object : YamlPsiElementVisitor() {
            override fun visitKeyValue(keyValue: YAMLKeyValue) {
                if (keyValue.parentMapping?.parent !is YAMLDocument) return
                if (FrontMatterKey.fromText(keyValue.keyText) != FrontMatterKey.FUN_NAME) return

                val value = keyValue.value
                if (value == null || (value as? YAMLScalar)?.textValue?.isEmpty() == true) {
                    holder.registerProblem(
                        keyValue,
                        UxGlobals.textBundle.message("inspection.invalid.front.matter.fun.name.empty.display.text"),
                    )
                    return
                }
                // Values that aren't strings are reported separately (see WrongFrontMatterTypeInspection)
                val funName = (value as? YAMLScalar)?.textValue ?: return
                if (!funName.isIdentifier() || funName.startsWith('`')) {
                    holder.registerProblem(
                        value,
                        UxGlobals.textBundle.message("inspection.invalid.front.matter.fun.name.display.text", funName),
                    )
                }
            }
        }
    }
}
