package com.varabyte.kobweb.intellij.references.markdown

import com.intellij.codeInsight.navigation.actions.GotoDeclarationHandler
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiElement

/**
 * Lets the name of a Kobweb call in Markdown navigate to what it calls, e.g. Ctrl/Cmd+clicking `Button` in
 * `{{{ .components.widgets.Button }}}`.
 */
// Markdown paragraphs don't ask reference contributors for references, so the IDE never finds a
// [MarkdownKobwebCallReference] by itself, and we have to point it at the targets here
class MarkdownKobwebCallGotoDeclarationHandler : GotoDeclarationHandler {
    override fun getGotoDeclarationTargets(sourceElement: PsiElement?, offset: Int, editor: Editor?): Array<PsiElement>? {
        val reference = sourceElement?.let { MarkdownKobwebCallReference.findAt(it, offset) } ?: return null
        return reference.multiResolve(false).mapNotNull { it.element }.toTypedArray().takeIf { it.isNotEmpty() }
    }
}
