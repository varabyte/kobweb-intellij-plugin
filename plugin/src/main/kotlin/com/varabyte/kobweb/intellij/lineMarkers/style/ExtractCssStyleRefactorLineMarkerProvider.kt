package com.varabyte.kobweb.intellij.lineMarkers.style

import com.intellij.codeInsight.daemon.LineMarkerInfo
import com.intellij.codeInsight.daemon.LineMarkerProviderDescriptor
import com.intellij.openapi.util.text.StringUtil
import com.intellij.psi.PsiComment
import com.intellij.psi.PsiElement
import com.intellij.psi.impl.source.tree.LeafPsiElement
import com.intellij.psi.util.PsiEditorUtil
import com.varabyte.kobweb.intellij.util.features.extractCssStyle
import com.varabyte.kobweb.intellij.util.features.toInlineModifierChain
import com.varabyte.kobweb.intellij.util.kobweb.isInWritableKobwebProject
import com.varabyte.kobweb.intellij.util.kobweb.project.KobwebLineMarkerInfo
import com.varabyte.kobweb.intellij.util.kobweb.modifier.MODIFIER_CLASS_ID
import com.varabyte.kobweb.intellij.util.psi.getEntireDotQualifiedExpression
import com.varabyte.kobweb.intellij.util.psi.getRootReceiverExpression
import com.varabyte.kobweb.intellij.util.psi.isInScopeAs
import com.varabyte.kobweb.intellij.util.ux.UxGlobals
import com.varabyte.kobweb.intellij.wizards.style.ExtractCssStyleWizard
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression

class ExtractCssStyleRefactorLineMarkerProvider : LineMarkerProviderDescriptor() {

    @Suppress("DialogTitleCapitalization")
    override fun getName() = "Extract CssStyle"
    override fun getIcon() = UxGlobals.gutterIcon

    override fun getLineMarkerInfo(element: PsiElement): LineMarkerInfo<*>? {
        if (element !is LeafPsiElement) return null // The docs for this class say it should ideally point at leaf elements
        if (!element.isInWritableKobwebProject()) return null
        val modifierChainStart = element.toInlineModifierChain() ?: return null

        return KobwebLineMarkerInfo(
            element,
            ExtractCssStyleWizard.TITLE,
            navHandler = { _, _ ->
                val editor = PsiEditorUtil.findEditor(modifierChainStart) ?: return@KobwebLineMarkerInfo
                modifierChainStart.extractCssStyle(editor)
            },
            presentation = { modifierChainStart.toOneLiner() },
        )
    }
}

// Length chosen after a bit of experimentation. This is long enough to show around two function calls in a modifier
// chain before getting truncated.
private const val MAX_SUMMARY_LENGTH = 64

/**
 * This chain's code on a single line without comments, shortened with an ellipsis if it's long.
 *
 * Nested modifier chains are collapsed into an ellipsis, as they're listed as entries of their own.
 */
private fun KtDotQualifiedExpression.toOneLiner(): String {
    val outerChain = this
    val file = containingKtFile

    fun PsiElement.isNestedModifierChain(): Boolean {
        if (this == outerChain || this !is KtDotQualifiedExpression || getEntireDotQualifiedExpression() != this) return false
        val root = getRootReceiverExpression() as? KtNameReferenceExpression ?: return false
        return file.isInScopeAs(MODIFIER_CLASS_ID.asSingleFqName(), root.getReferencedName())
    }

    val summary = StringBuilder()
    fun PsiElement.appendToSummary() {
        when {
            this is PsiComment -> Unit
            isNestedModifierChain() -> summary.append(StringUtil.ELLIPSIS)
            firstChild == null -> summary.append(text)
            else -> generateSequence(firstChild) { it.nextSibling }.forEach { it.appendToSummary() }
        }
    }
    appendToSummary()

    val oneLine = summary.lines().joinToString("") { it.trim() }
    return StringUtil.shortenTextWithEllipsis(oneLine, MAX_SUMMARY_LENGTH, /* suffixLength = */ 0, /* useEllipsisSymbol = */ true)
}
