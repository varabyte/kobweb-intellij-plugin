package com.varabyte.kobweb.intellij.quickfixes.markdown.yaml

import com.intellij.modcommand.ModPsiUpdater
import com.intellij.modcommand.PsiUpdateModCommandQuickFix
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.varabyte.kobweb.intellij.util.ux.UxGlobals
import org.jetbrains.yaml.YAMLElementGenerator
import org.jetbrains.yaml.psi.YAMLValue

/**
 * Turns a YAML value into a string with the same text, e.g. the map `{id}` into `"{id}"`.
 */
class WrapYamlValueInQuotesQuickFix : PsiUpdateModCommandQuickFix() {
    override fun getFamilyName() = UxGlobals.textBundle.message("quickfixes.wrap_yaml_value_in_quotes.name")

    override fun applyFix(project: Project, element: PsiElement, updater: ModPsiUpdater) {
        val value = element as? YAMLValue ?: return
        val escaped = value.text.replace("\\", "\\\\").replace("\"", "\\\"")
        // The generator can only create a value as part of a key-value pair. Only the value is kept, so the key is
        // arbitrary, which also lets this work on list items.
        val quoted = YAMLElementGenerator.getInstance(project).createYamlKeyValue("discardedKey", "\"$escaped\"").value
            ?: return
        value.replace(quoted)
    }
}
