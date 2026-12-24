package com.varabyte.kobweb.intellij.inspections.markdown.yaml

import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.LocalQuickFix
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.lang.injection.InjectedLanguageManager
import com.intellij.openapi.module.ModuleUtilCore
import com.intellij.psi.PsiElementVisitor
import com.varabyte.kobweb.intellij.quickfixes.markdown.yaml.WrapYamlValueInQuotesQuickFix
import com.varabyte.kobweb.intellij.util.kobweb.isInWritableKobwebProject
import com.varabyte.kobweb.intellij.util.kobweb.markdown.MarkdownText
import com.varabyte.kobweb.intellij.util.kobweb.markdown.findMarkdownFolderContaining
import com.varabyte.kobweb.intellij.util.ux.UxGlobals
import org.intellij.plugins.markdown.lang.psi.impl.MarkdownFile
import org.jetbrains.yaml.psi.YAMLDocument
import org.jetbrains.yaml.psi.YAMLKeyValue
import org.jetbrains.yaml.psi.YAMLMapping
import org.jetbrains.yaml.psi.YAMLScalar
import org.jetbrains.yaml.psi.YAMLSequence
import org.jetbrains.yaml.psi.YAMLValue
import org.jetbrains.yaml.psi.YamlPsiElementVisitor

private val STRING_KEYS = setOf("root", "layout", "funName", "routeOverride")
private const val IMPORTS_KEY = "imports"

/**
 * Reports front matter keys read by Kobweb whose values have the wrong type, which fails the build.
 *
 * This mirrors `reportWrongTypes` in Kobweb's `KotlinRenderer`.
 */
class WrongFrontMatterTypeInspection : LocalInspectionTool() {
    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        val host = InjectedLanguageManager.getInstance(holder.project).getInjectionHost(holder.file)
            ?: return PsiElementVisitor.EMPTY_VISITOR
        val markdownFile = host.containingFile as? MarkdownFile ?: return PsiElementVisitor.EMPTY_VISITOR
        // The Markdown plugin's front matter PSI is experimental, so tell it apart from YAML code fences by its text
        if (!MarkdownText(host.text).hasFrontMatter()) return PsiElementVisitor.EMPTY_VISITOR
        if (!markdownFile.isInWritableKobwebProject()) return PsiElementVisitor.EMPTY_VISITOR
        val module = ModuleUtilCore.findModuleForPsiElement(markdownFile) ?: return PsiElementVisitor.EMPTY_VISITOR
        // Only files in Markdown folders get converted
        module.findMarkdownFolderContaining(markdownFile.virtualFile ?: return PsiElementVisitor.EMPTY_VISITOR)
            ?: return PsiElementVisitor.EMPTY_VISITOR

        return object : YamlPsiElementVisitor() {
            override fun visitKeyValue(keyValue: YAMLKeyValue) {
                if (keyValue.parentMapping?.parent !is YAMLDocument) return
                // An empty value is YAML null, which Kobweb reads as an empty string
                val value = keyValue.value ?: return

                val key = keyValue.keyText
                when (key) {
                    in STRING_KEYS if value.isMapOrList() -> holder.registerProblem(
                        value,
                        UxGlobals.textBundle.message(
                            "inspection.wrong.front.matter.type.string.display.text",
                            key,
                            value.typeName(),
                        ),
                        *value.createQuoteFixes(),
                    )
                    IMPORTS_KEY if value is YAMLSequence -> {
                        // Kobweb skips items that aren't strings, so an import written as `{...}` would vanish
                        for (item in value.items.mapNotNull { it.value }.filter { it.isMapOrList() }) {
                            holder.registerProblem(
                                item,
                                UxGlobals.textBundle.message(
                                    "inspection.wrong.front.matter.type.imports.item.display.text",
                                    item.typeName(),
                                ),
                                *item.createQuoteFixes(),
                            )
                        }
                    }
                    IMPORTS_KEY if !value.isEmptyScalar() -> holder.registerProblem(
                        value,
                        UxGlobals.textBundle.message(
                            "inspection.wrong.front.matter.type.imports.display.text",
                            value.typeName(),
                        ),
                    )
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
