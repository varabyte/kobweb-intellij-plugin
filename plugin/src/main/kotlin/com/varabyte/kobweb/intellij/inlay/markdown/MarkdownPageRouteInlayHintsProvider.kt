package com.varabyte.kobweb.intellij.inlay.markdown

import com.intellij.codeInsight.hints.declarative.AboveLineIndentedPosition
import com.intellij.codeInsight.hints.declarative.HintFormat
import com.intellij.codeInsight.hints.declarative.InlayHintsCollector
import com.intellij.codeInsight.hints.declarative.InlayHintsProvider
import com.intellij.codeInsight.hints.declarative.InlayTreeSink
import com.intellij.codeInsight.hints.declarative.OwnBypassCollector
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiFile
import com.varabyte.kobweb.intellij.util.kobweb.isInReadableKobwebProject
import com.varabyte.kobweb.intellij.util.kobweb.route.findPages
import com.varabyte.kobweb.intellij.util.ux.UxGlobals

/**
 * Shows the route of the page that Kobweb generates from a Markdown file, at the top of that file.
 */
class MarkdownPageRouteInlayHintsProvider : InlayHintsProvider {
    companion object {
        const val PROVIDER_ID = "kobweb.markdown.page.route.hints"
    }

    override fun createCollector(file: PsiFile, editor: Editor): InlayHintsCollector? {
        if (!file.isInReadableKobwebProject()) return null

        return object : OwnBypassCollector {
            override fun collectHintsForFile(file: PsiFile, sink: InlayTreeSink) {
                val route = file.findPages().firstOrNull { it.sourceElement == file }?.route ?: return

                sink.addPresentation(
                    // Collapsing the file's front matter would hide a hint at the end of the first line, but not above it
                    @Suppress("UnstableApiUsage")
                    AboveLineIndentedPosition(offset = 0),
                    tooltip = UxGlobals.textBundle.message("kobweb.inlay.hints.page.route.tooltip", route.value),
                    hintFormat = HintFormat.default,
                ) {
                    text(route.value)
                }
            }
        }
    }
}
