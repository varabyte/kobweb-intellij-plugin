package com.varabyte.kobweb.intellij.quickfixes.markdown

import com.intellij.modcommand.ModPsiUpdater
import com.intellij.modcommand.PsiUpdateModCommandQuickFix
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.TextRange
import com.intellij.psi.ElementManipulators
import com.intellij.psi.PsiElement
import com.varabyte.kobweb.intellij.util.ux.UxGlobals

/**
 * Replaces the path of a Markdown link with [newPath], keeping any query or fragment after it.
 *
 * @param pathRange Where the path is inside the link destination element.
 */
class ReplaceMarkdownLinkPathQuickFix(
    private val pathRange: TextRange,
    private val newPath: String,
) : PsiUpdateModCommandQuickFix() {
    override fun getFamilyName() = UxGlobals.textBundle.message("quickfixes.replace_markdown_link_path.name", newPath)

    override fun applyFix(project: Project, element: PsiElement, updater: ModPsiUpdater) {
        ElementManipulators.handleContentChange(element, pathRange, newPath)
    }
}
