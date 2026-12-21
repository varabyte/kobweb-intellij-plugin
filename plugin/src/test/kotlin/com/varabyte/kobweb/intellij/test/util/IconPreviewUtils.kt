package com.varabyte.kobweb.intellij.test.util

import com.intellij.openapi.Disposable
import com.intellij.testFramework.fixtures.CodeInsightTestFixture
import com.varabyte.kobweb.intellij.iconpreviews.IconShape
import com.varabyte.kobweb.intellij.iconpreviews.PreviewIconSet
import com.varabyte.kobweb.intellij.iconpreviews.PreviewIconStyle
import com.varabyte.kobweb.intellij.services.icons.IconPreviewService
import com.varabyte.kobweb.intellij.util.kobweb.silk.SilkIconSet
import java.awt.geom.Path2D
import java.awt.geom.Rectangle2D

/** Where a test's Font Awesome icon calls come from, which decides the version of Font Awesome they're previewed as. */
enum class FontAwesomeSource(val previewId: String) {
    V7("fa7"),

    /**
     * Without metadata saying otherwise, icons are assumed to be Font Awesome 6.
     *
     * This is because Kobweb used FA6 for years, but only changed to FA7 _after_ adding metadata.
     */
    V6("fa6"),
}

/**
 * A font-awesome-specific convenience wrapper for [useIconSetForTests].
 *
 * For example, `solidIcons = listOf("square", "anchor")` provides solid square and anchor icons.
 *
 * This method assumes that only the names and styles of the icons matter, so every icon gets the same placeholder
 * outline.
 */
fun IconPreviewService.useFakeFaIconSetForTests(
    source: FontAwesomeSource,
    regularIcons: List<String>,
    solidIcons: List<String>,
    brandIcons: List<String>,
    parentDisposable: Disposable,
) {
    val iconsByStyle = mapOf(
        "far" to regularIcons,
        "fas" to solidIcons,
        "fab" to brandIcons,
    )
    val styles = iconsByStyle.map { (style, names) ->
        PreviewIconStyle(style, names.map { IconShape(it, 1f, Path2D.Float(Rectangle2D.Float(0f, 0f, 1f, 1f))) })
    }
    useIconSetForTests(SilkIconSet.FONT_AWESOME, PreviewIconSet(source.previewId, styles), parentDisposable)
}

fun IconPreviewService.useFakeFaIconSetForTests(
    source: FontAwesomeSource,
    regularIcons: List<String>,
    solidIcons: List<String>,
    parentDisposable: Disposable,
) = useFakeFaIconSetForTests(source, regularIcons, solidIcons, emptyList(), parentDisposable)

/**
 * Adds a stand-in for legacy versions of `silk-icons-fa` to the project, declaring an icon function for each name.
 *
 * For example, `addLegacyFaIconsKt("Square")` declares `FaSquare`.
 *
 * Their style enum had different entries, and was called simply `IconStyle`, not `FaIconStyle`.
 */
fun CodeInsightTestFixture.addLegacyFaIconsKt(vararg iconNames: String) {
    val text = buildString {
        appendLine(
            """
            package com.varabyte.kobweb.silk.components.icons.fa

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier

            enum class IconStyle { FILLED, OUTLINE }
            """.trimIndent()
        )
        for (name in iconNames) {
            appendLine()
            appendLine("@Composable")
            appendLine("fun Fa$name(style: IconStyle, modifier: Modifier = Modifier) {}")
        }
    }
    addFileToProject("silk/FaIcons.kt", text)
}
