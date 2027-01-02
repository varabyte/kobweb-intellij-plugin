package com.varabyte.kobweb.intellij.actions.markdown

import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionPromoter
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.psi.PsiDocumentManager
import com.varabyte.kobweb.intellij.references.markdown.MarkdownKobwebCallReference
import org.intellij.plugins.markdown.lang.psi.impl.MarkdownFile

/**
 * Lets the shortcut for going to a declaration do that on a Kobweb call's name in Markdown, rather than make it bold.
 */
class MarkdownKobwebCallActionPromoter : ActionPromoter {
    companion object {
        // Markdown's own promoter puts its styling actions first in Markdown files, so suppressing the bold action is
        // what lets the platform's go-to-declaration action run instead
        private const val TOGGLE_BOLD_ACTION_ID = "org.intellij.plugins.markdown.ui.actions.styling.ToggleBoldAction"
    }

    override fun suppress(actions: List<AnAction>, context: DataContext): List<AnAction>? {
        val toggleBold = actions.filter { ActionManager.getInstance().getId(it) == TOGGLE_BOLD_ACTION_ID }
        if (toggleBold.isEmpty()) return null

        val editor = context.getData(CommonDataKeys.EDITOR) ?: return null
        val project = editor.project ?: return null
        // Promoters must be fast, so only look at the file if it's already up to date with what's typed
        val documentManager = PsiDocumentManager.getInstance(project)
        if (!documentManager.isCommitted(editor.document)) return null
        val file = documentManager.getCachedPsiFile(editor.document) as? MarkdownFile ?: return null

        val offset = editor.caretModel.offset
        val element = file.findElementAt(offset) ?: return null
        return toggleBold.takeIf { MarkdownKobwebCallReference.findAt(element, offset) != null }
    }
}
