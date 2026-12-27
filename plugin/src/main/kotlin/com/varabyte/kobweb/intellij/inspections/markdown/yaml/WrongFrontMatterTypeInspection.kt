package com.varabyte.kobweb.intellij.inspections.markdown.yaml

import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.LocalQuickFix
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElementVisitor
import com.varabyte.kobweb.intellij.quickfixes.markdown.yaml.WrapYamlValueInQuotesQuickFix
import com.varabyte.kobweb.intellij.util.kobweb.markdown.FrontMatterKey
import com.varabyte.kobweb.intellij.util.kobweb.markdown.FrontMatterKey.ValueType
import com.varabyte.kobweb.intellij.util.kobweb.markdown.yaml.isWritableKobwebFrontMatter
import com.varabyte.kobweb.intellij.util.ux.UxGlobals
import org.jetbrains.yaml.psi.YAMLDocument
import org.jetbrains.yaml.psi.YAMLFile
import org.jetbrains.yaml.psi.YAMLKeyValue
import org.jetbrains.yaml.psi.YAMLMapping
import org.jetbrains.yaml.psi.YAMLScalar
import org.jetbrains.yaml.psi.YAMLSequence
import org.jetbrains.yaml.psi.YAMLValue
import org.jetbrains.yaml.psi.YamlPsiElementVisitor

/**
 * Reports front matter keys read by Kobweb whose values have the wrong type, which fails the build.
 *
 * This mirrors `reportWrongTypes` in Kobweb's `KotlinRenderer`.
 */
class WrongFrontMatterTypeInspection : LocalInspectionTool() {
    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        if ((holder.file as? YAMLFile)?.isWritableKobwebFrontMatter() != true) return PsiElementVisitor.EMPTY_VISITOR

        return object : YamlPsiElementVisitor() {
            override fun visitKeyValue(keyValue: YAMLKeyValue) {
                if (keyValue.parentMapping?.parent !is YAMLDocument) return
                // An empty value is YAML null, which Kobweb reads as an empty string
                val value = keyValue.value ?: return

                val key = FrontMatterKey.fromText(keyValue.keyText) ?: return
                when (key.valueType) {
                    ValueType.STRING -> if (value.isMapOrList()) {
                        holder.registerProblem(
                            value,
                            UxGlobals.textBundle.message(
                                "inspection.wrong.front.matter.type.string.display.text",
                                key.text,
                                value.typeName(),
                            ),
                            *value.createQuoteFixes(),
                        )
                    }
                    ValueType.STRING_LIST -> when {
                        value is YAMLSequence -> {
                            // Kobweb skips items that aren't strings, so an item written as `{...}` would vanish
                            for (item in value.items.mapNotNull { it.value }.filter { it.isMapOrList() }) {
                                holder.registerProblem(
                                    item,
                                    UxGlobals.textBundle.message(
                                        "inspection.wrong.front.matter.type.list.item.display.text",
                                        key.text,
                                        item.typeName(),
                                    ),
                                    *item.createQuoteFixes(),
                                )
                            }
                        }
                        !value.isEmptyScalar() -> holder.registerProblem(
                            value,
                            UxGlobals.textBundle.message(
                                "inspection.wrong.front.matter.type.list.display.text",
                                key.text,
                                value.typeName(),
                            ),
                        )
                    }
                }
            }
        }
    }
}

private fun YAMLValue.isMapOrList() = this is YAMLMapping || this is YAMLSequence

private fun YAMLValue.isEmptyScalar() = this is YAMLScalar && textValue.isEmpty()

/**
 * Offers to quote this value only if it's unquoted text like `{id}`, which was likely meant as a string. Quoting a
 * block list (e.g. "- a" on its own line) would keep its dash as part of the text.
 */
private fun YAMLValue.createQuoteFixes(): Array<LocalQuickFix> {
    val isFlowStyle = text.startsWith('{') || text.startsWith('[')
    return if (isFlowStyle && '\n' !in text) arrayOf(WrapYamlValueInQuotesQuickFix()) else emptyArray()
}

private fun YAMLValue.typeName() = when (this) {
    is YAMLMapping -> "map"
    is YAMLSequence -> "list"
    else -> "string"
}
