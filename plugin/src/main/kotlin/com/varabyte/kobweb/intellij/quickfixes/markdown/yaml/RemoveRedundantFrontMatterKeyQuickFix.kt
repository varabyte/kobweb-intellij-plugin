package com.varabyte.kobweb.intellij.quickfixes.markdown.yaml

import com.intellij.modcommand.ModPsiUpdater
import com.intellij.modcommand.PsiUpdateModCommandQuickFix
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.varabyte.kobweb.intellij.util.kobweb.markdown.FrontMatterKey
import com.varabyte.kobweb.intellij.util.ux.UxGlobals
import org.jetbrains.yaml.psi.YAMLKeyValue

/**
 * Removes a front matter [key] whose value has the same effect as leaving it out.
 *
 * Register this on the key's [YAMLKeyValue].
 */
class RemoveRedundantFrontMatterKeyQuickFix(private val key: FrontMatterKey) : PsiUpdateModCommandQuickFix() {
    override fun getFamilyName() =
        UxGlobals.textBundle.message("quickfixes.remove_redundant_front_matter_key.name", key.text)

    override fun applyFix(project: Project, element: PsiElement, updater: ModPsiUpdater) {
        val keyValue = element as? YAMLKeyValue ?: return
        keyValue.parentMapping?.deleteKeyValue(keyValue)
    }
}
