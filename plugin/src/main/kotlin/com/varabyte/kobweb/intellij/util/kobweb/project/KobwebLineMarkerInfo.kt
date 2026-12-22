package com.varabyte.kobweb.intellij.util.kobweb.project

import com.intellij.codeInsight.daemon.GutterIconNavigationHandler
import com.intellij.codeInsight.daemon.MergeableLineMarkerInfo
import com.intellij.openapi.editor.markup.GutterIconRenderer
import com.intellij.openapi.util.TextRange
import com.intellij.openapi.util.text.StringUtil
import com.intellij.psi.PsiElement
import com.intellij.ui.LayeredIcon
import com.intellij.ui.scale.JBUIScale
import com.intellij.util.IconUtil
import com.varabyte.kobweb.intellij.util.ux.UxGlobals
import javax.swing.JLabel
import javax.swing.SwingConstants

/** Font size of the count shown on merged markers. */
private const val BADGE_FONT_SIZE = 7.5f

/**
 * A line marker shown with the Kobweb gutter icon.
 *
 * Markers with the same [name] on the same line merge into a single icon. Clicking it opens a menu with one entry per
 * marker, labeled by [presentation].
 */
class KobwebLineMarkerInfo<E : PsiElement>(
    element: E,
    private val name: String,
    navHandler: GutterIconNavigationHandler<E>,
    presentation: () -> String,
    textRange: TextRange = element.textRange,
) : MergeableLineMarkerInfo<E>(
    element,
    textRange,
    UxGlobals.gutterIcon,
    /* tooltipProvider = */ { name },
    // The menu treats the first `_` or `&` as a mnemonic marker and hides it, e.g. in `MY_COLOR`
    /* presentationProvider = */ { StringUtil.escapeMnemonics(presentation()) },
    navHandler,
    GutterIconRenderer.Alignment.RIGHT,
    /* accessibleNameProvider = */ { name },
) {
    override fun canMergeWith(info: MergeableLineMarkerInfo<*>) = info is KobwebLineMarkerInfo<*> && info.name == name

    // We didn't use `IconUtil.addText` because its font was too small to read in the gutter
    override fun getCommonIcon(infos: List<MergeableLineMarkerInfo<*>>) = LayeredIcon(2).apply {
        setIcon(UxGlobals.gutterIcon, 0)
        val count = IconUtil.textToIcon(infos.size.toString(), JLabel(), JBUIScale.scale(BADGE_FONT_SIZE))
        setIcon(count, 1, SwingConstants.SOUTH_EAST)
    }

    // Overridden to match ExtractCssStyleRefactorLineMarkerProvider
    override fun getCommonIconAlignment(infos: List<MergeableLineMarkerInfo<*>>) = GutterIconRenderer.Alignment.RIGHT
}
