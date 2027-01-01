package com.varabyte.kobweb.intellij.completion.markdown

import com.intellij.codeInsight.AutoPopupController
import com.intellij.codeInsight.CodeInsightSettings
import com.intellij.codeInsight.editorActions.TypedHandlerDelegate
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiFile
import com.intellij.psi.util.parentOfType
import com.varabyte.kobweb.intellij.util.kobweb.markdown.findKobwebCallOccurrences
import org.intellij.plugins.markdown.lang.psi.impl.MarkdownFile
import org.intellij.plugins.markdown.lang.psi.impl.MarkdownParagraph

/**
 * Inserts the closing brace and shows the completion popup when `${` is typed to start an inline Kobweb call in
 * Markdown.
 */
class MarkdownKobwebCallTypedHandler : TypedHandlerDelegate() {
    override fun charTyped(c: Char, project: Project, editor: Editor, file: PsiFile): Result {
        if (c != '{' || file !is MarkdownFile || !CodeInsightSettings.getInstance().AUTOINSERT_PAIR_BRACKET) {
            return Result.CONTINUE
        }

        val document = editor.document
        val offset = editor.caretModel.offset
        val dollarOffset = offset - 2
        if (document.charsSequence.getOrNull(dollarOffset) != '$') return Result.CONTINUE
        // Text right after the caret would become the call's name, which the user may not want
        if (document.charsSequence.getOrNull(offset)?.isWhitespace() == false) return Result.CONTINUE

        // Without the closing brace, the text isn't a call yet, so add it and then check whether it is one. This keeps
        // all the rules about where calls are allowed (e.g. not in code spans) in one place.
        document.insertString(offset, "}")
        val documentManager = PsiDocumentManager.getInstance(project)
        documentManager.commitDocument(document)
        val paragraph = file.findElementAt(dollarOffset)?.parentOfType<MarkdownParagraph>(withSelf = true)
        val isCall = paragraph != null && paragraph.findKobwebCallOccurrences().any {
            it.openingRange.startOffset == dollarOffset - paragraph.textRange.startOffset
        }
        if (isCall) {
            AutoPopupController.getInstance(project).scheduleAutoPopup(editor)
            return Result.STOP
        }

        document.deleteString(offset, offset + 1)
        documentManager.commitDocument(document)
        return Result.CONTINUE
    }
}
