@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.actions.markdown

import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionPromoter
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.IdeActions
import com.intellij.openapi.actionSystem.KeyboardShortcut
import com.intellij.openapi.actionSystem.PlatformCoreDataKeys
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.openapi.actionSystem.impl.rearrangeByPromotersImpl
import com.intellij.openapi.fileEditor.impl.text.TextEditorProvider
import com.intellij.openapi.keymap.KeymapManager
import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*

class MarkdownKobwebCallActionPromoterTest : KobwebApplicationTestCase() {
    companion object {
        private const val TOGGLE_BOLD_ACTION_ID = "org.intellij.plugins.markdown.ui.actions.styling.ToggleBoldAction"
    }

    /**
     * Returns whichever of the go-to-declaration and bold actions pressing the shortcut they share at the caret tries,
     * in the order it tries them.
     */
    private fun findActionsForGotoDeclarationShortcut(): List<String?> {
        val keymap = KeymapManager.getInstance().activeKeymap
        val shortcut = keymap.getShortcuts(IdeActions.ACTION_GOTO_DECLARATION)
            .filterIsInstance<KeyboardShortcut>()
            .first()
        val actionManager = ActionManager.getInstance()
        val actions = keymap.getActionIdList(shortcut).mapNotNull { actionManager.getAction(it) }
        val context = SimpleDataContext.builder()
            .add(CommonDataKeys.EDITOR, myFixture.editor)
            .add(PlatformCoreDataKeys.FILE_EDITOR, TextEditorProvider.getInstance().getTextEditor(myFixture.editor))
            .build()
        return rearrangeByPromotersImpl(actions, context, ActionPromoter.EP_NAME.extensionList)
            .map { actionManager.getId(it) }
            // Other plugins' actions can share the shortcut too, but they don't run in Markdown files
            .filter { it == IdeActions.ACTION_GOTO_DECLARATION || it == TOGGLE_BOLD_ACTION_ID }
    }

    fun testShortcutGoesToDeclarationOnCallName() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ .components.widgets.But<caret>ton }}}")

        assertThat(findActionsForGotoDeclarationShortcut()).containsExactly(IdeActions.ACTION_GOTO_DECLARATION)
    }

    fun testShortcutStillMakesOtherTextBold() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            {{{ .components.widgets.Button }}}

            Some te<caret>xt
            """.trimIndent()
        )

        assertThat(findActionsForGotoDeclarationShortcut())
            .containsExactly(TOGGLE_BOLD_ACTION_ID, IdeActions.ACTION_GOTO_DECLARATION).inOrder()
    }
}
