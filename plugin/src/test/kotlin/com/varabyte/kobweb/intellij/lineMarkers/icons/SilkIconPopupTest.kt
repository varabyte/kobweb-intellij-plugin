package com.varabyte.kobweb.intellij.lineMarkers.icons

import com.intellij.psi.util.PsiTreeUtil
import com.varabyte.kobweb.intellij.services.icons.IconCallPreviews
import com.varabyte.kobweb.intellij.services.icons.IconPreviewService
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase
import com.varabyte.kobweb.intellij.test.util.FontAwesomeSource
import com.varabyte.kobweb.intellij.test.util.addLegacyFaIconsKt
import com.varabyte.kobweb.intellij.test.util.analyzeOnEdt
import com.varabyte.kobweb.intellij.test.util.useFakeFaIconSetForTests
import com.varabyte.kobweb.intellij.util.kobweb.silk.SilkIconSet
import com.varabyte.kobweb.intellij.util.kobweb.silk.SilkIconStyle
import com.varabyte.kobweb.intellij.util.kobweb.silk.SvgIconCall
import com.varabyte.kobweb.intellij.util.kobweb.silk.asSilkIconCall
import com.varabyte.kobweb.intellij.util.kobweb.silk.asSvgIconCall
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*
import org.intellij.lang.annotations.Language
import org.jetbrains.kotlin.psi.KtCallExpression

class SilkIconPopupTest : KobwebApplicationTestCase() {
    private fun faStyle(enumEntry: String): SilkIconStyle =
        SilkIconSet.FONT_AWESOME.styles.single { enumEntry in it.enumEntries }

    override fun onProjectCreated() {
        super.onProjectCreated()

        IconPreviewService.instance.useFakeFaIconSetForTests(
            FontAwesomeSource.V7,
            regularIcons = listOf("square"),
            solidIcons = emptyList(),
            testRootDisposable,
        )
    }

    /** Choose [targetStyle] (or "Default", if null) for the `FaSquare` call in [code], and check the result. */
    private fun doTest(
        @Language("kotlin") code: String,
        targetStyle: SilkIconStyle?,
        @Language("kotlin") expected: String,
    ) {
        myFixture.configureByText("PopupTest.kt", code)
        val call = PsiTreeUtil.findChildrenOfType(myFixture.file, KtCallExpression::class.java)
            .single { it.calleeExpression?.text == "FaSquare" }
        val iconCall = analyzeOnEdt(call) { call.asSilkIconCall() } ?: error("Not an icon call")
        val previews = IconCallPreviews.find(iconCall) ?: error("No previews")
        SilkIconPopup(call, previews).setStyle(targetStyle)

        myFixture.checkResult(expected)
    }

    fun testChoosingStyleAddsArgument() = runProjectTest {
        doTest(
            """
            import com.varabyte.kobweb.silk.components.icons.fa.*

            fun test() { FaSquare() }
            """.trimIndent(),
            targetStyle = faStyle("SOLID"),
            """
            import com.varabyte.kobweb.silk.components.icons.fa.*

            fun test() { FaSquare(style = FaIconStyle.SOLID) }
            """.trimIndent(),
        )
    }

    fun testChoosingStyleAddsImportIfNeeded() = runProjectTest {
        doTest(
            """
            import com.varabyte.kobweb.silk.components.icons.fa.FaSquare

            fun test() { FaSquare() }
            """.trimIndent(),
            targetStyle = faStyle("SOLID"),
            """
            import com.varabyte.kobweb.silk.components.icons.fa.FaIconStyle
            import com.varabyte.kobweb.silk.components.icons.fa.FaSquare

            fun test() { FaSquare(style = FaIconStyle.SOLID) }
            """.trimIndent(),
        )
    }

    fun testChoosingStyleReplacesArgument() = runProjectTest {
        doTest(
            """
            import com.varabyte.kobweb.silk.components.icons.fa.*

            fun test() { FaSquare(style = FaIconStyle.SOLID) }
            """.trimIndent(),
            targetStyle = faStyle("REGULAR"),
            """
            import com.varabyte.kobweb.silk.components.icons.fa.*

            fun test() { FaSquare(style = FaIconStyle.REGULAR) }
            """.trimIndent(),
        )
    }

    fun testChoosingStyleUsesOldEntries() = runProjectTest {
        myFixture.addLegacyFaIconsKt("Square")
        IconPreviewService.instance.useFakeFaIconSetForTests(
            FontAwesomeSource.V6,
            regularIcons = listOf("square"),
            solidIcons = emptyList(),
            testRootDisposable,
        )

        doTest(
            """
            import com.varabyte.kobweb.silk.components.icons.fa.*

            fun test() { FaSquare(style = IconStyle.OUTLINE) }
            """.trimIndent(),
            targetStyle = faStyle("FILLED"),
            """
            import com.varabyte.kobweb.silk.components.icons.fa.*

            fun test() { FaSquare(style = IconStyle.FILLED) }
            """.trimIndent(),
        )
    }

    fun testChoosingStyleReplacesPositionalArgument() = runProjectTest {
        doTest(
            """
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.silk.components.icons.fa.*

            fun test() { FaSquare(Modifier, FaIconStyle.SOLID) }
            """.trimIndent(),
            targetStyle = faStyle("REGULAR"),
            """
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.silk.components.icons.fa.*

            fun test() { FaSquare(Modifier, FaIconStyle.REGULAR) }
            """.trimIndent(),
        )
    }

    fun testChoosingDefaultRemovesArgument() = runProjectTest {
        doTest(
            """
            import com.varabyte.kobweb.silk.components.icons.fa.*

            fun test() { FaSquare(style = FaIconStyle.SOLID) }
            """.trimIndent(),
            targetStyle = null,
            """
            import com.varabyte.kobweb.silk.components.icons.fa.*

            fun test() { FaSquare() }
            """.trimIndent(),
        )
    }

    fun testChoosingDefaultNamesFollowingArguments() = runProjectTest {
        doTest(
            """
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.silk.components.icons.fa.*

            fun test() { FaSquare(Modifier, FaIconStyle.SOLID, FaIconSize.LG) }
            """.trimIndent(),
            targetStyle = null,
            """
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.silk.components.icons.fa.*

            fun test() { FaSquare(Modifier, size = FaIconSize.LG) }
            """.trimIndent(),
        )
    }

    fun testSvgIconLinksToItsSource() = runProjectTest {
        myFixture.configureByText(
            "PopupTest.kt",
            """
            import com.varabyte.kobweb.silk.components.icons.*

            fun test() { EyeIcon() }
            """.trimIndent()
        )
        val call = PsiTreeUtil.findChildrenOfType(myFixture.file, KtCallExpression::class.java)
            .single { it.calleeExpression?.text == "EyeIcon" }

        assertThat((call.asSvgIconCall() as? SvgIconCall.SilkIcon)?.sourceUrl).isEqualTo(
            "https://github.com/varabyte/kobweb/blob/main/frontend/silk-widgets/src/jsMain/kotlin/" +
                "com/varabyte/kobweb/silk/components/icons/EyeIcon.kt"
        )
    }
}
