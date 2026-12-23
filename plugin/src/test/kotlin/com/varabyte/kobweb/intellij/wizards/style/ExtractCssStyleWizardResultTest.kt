@file:Suppress("FunctionName", "LocalVariableName")

package com.varabyte.kobweb.intellij.wizards.style

import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase
import com.varabyte.kobweb.intellij.test.util.analyzeOnEdt
import com.varabyte.kobweb.intellij.test.util.checkResultAndHighlight
import com.varabyte.kobweb.intellij.test.util.configureByTextAndHighlight
import com.varabyte.kobweb.intellij.test.util.elementUnderCaret
import com.varabyte.kobweb.intellij.util.psi.getEntireDotQualifiedExpression
import org.intellij.lang.annotations.Language
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression

class ExtractCssStyleWizardResultTest : KobwebApplicationTestCase() {
    private fun KtDotQualifiedExpression.createResult(
        styleName: String,
        useConciseSyntax: Boolean,
        extractAttributes: Boolean = false,
    ): ExtractCssStyleWizard.Result {
        val ktDotExpr = this
        val extractionSupport = analyzeOnEdt(ktDotExpr) { ktDotExpr.toModifierChainInfo().toExtractionSupport() }

        return object : ExtractCssStyleWizard.Result {
            override val styleName = styleName
            override val extractionSupport = extractionSupport
            override val extractAttributes = extractAttributes
            override val useConciseSyntax = useConciseSyntax
        }
    }

    private fun doTest(
        produceResult: KtDotQualifiedExpression.() -> ExtractCssStyleWizard.Result,
        @Language("kotlin")
        before: String,
        @Language("kotlin")
        after: String,
    ) {
        myFixture.configureByTextAndHighlight("SomePage.kt", before)

        val ktDotExpr = myFixture.elementUnderCaret.getEntireDotQualifiedExpression()!!
        val result = produceResult(ktDotExpr)
        result.performRefactoring(ktDotExpr)

        myFixture.checkResultAndHighlight(after)
    }

    fun testExtractConciseCssStyle() = runProjectTest {
        doTest(
            produceResult = { createResult("MyStyle", useConciseSyntax = true) },
            // Before
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.compose.ui.graphics.Colors
            import org.jetbrains.compose.web.css.percent

            @Composable
            fun SomePage() {
                M<caret>odifier.width(70.percent).color(Colors.Green)
            }
            """.trimIndent(),
            // After
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.compose.ui.graphics.Colors
            import com.varabyte.kobweb.silk.style.CssStyle
            import com.varabyte.kobweb.silk.style.base
            import com.varabyte.kobweb.silk.style.toModifier
            import org.jetbrains.compose.web.css.percent

            val MyStyle = CssStyle.base {
                Modifier
                    .width(70.percent)
                    .color(Colors.Green)
            }

            @Composable
            fun SomePage() {
                MyStyle.toModifier()
            }
            """.trimIndent()
        )
    }

    fun testExtractExpandedCssStyle() = runProjectTest {
        doTest(
            produceResult = { createResult("MyStyle", useConciseSyntax = false) },
            // Before
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.compose.ui.graphics.Colors
            import org.jetbrains.compose.web.css.percent

            @Composable
            fun SomePage() {
                M<caret>odifier.width(70.percent).color(Colors.Green)
            }
            """.trimIndent(),
            // After
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.compose.ui.graphics.Colors
            import com.varabyte.kobweb.silk.style.CssStyle
            import com.varabyte.kobweb.silk.style.toModifier
            import org.jetbrains.compose.web.css.percent

            val MyStyle = CssStyle {
                base {
                    Modifier
                        .width(70.percent)
                        .color(Colors.Green)
                }
            }

            @Composable
            fun SomePage() {
                MyStyle.toModifier()
            }
            """.trimIndent()
        )
    }

    fun testTopLevelStyleValuesCanBeExtracted() = runProjectTest {
        doTest(
            produceResult = { createResult("MyStyle", useConciseSyntax = true) },
            // Before
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.compose.ui.graphics.Colors
            import org.jetbrains.compose.web.css.percent

            fun produceSize() = 70.percent
            val THEME_COLOR = Colors.Green

            @Composable
            fun SomePage() {
                M<caret>odifier.width(produceSize()).color(THEME_COLOR)
            }
            """.trimIndent(),
            // After
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.compose.ui.graphics.Colors
            import com.varabyte.kobweb.silk.style.CssStyle
            import com.varabyte.kobweb.silk.style.base
            import com.varabyte.kobweb.silk.style.toModifier
            import org.jetbrains.compose.web.css.percent

            fun produceSize() = 70.percent
            val THEME_COLOR = Colors.Green

            val MyStyle = CssStyle.base {
                Modifier
                    .width(produceSize())
                    .color(THEME_COLOR)
            }

            @Composable
            fun SomePage() {
                MyStyle.toModifier()
            }
            """.trimIndent()
        )
    }

    // Previously, we broke on values defined in the user's source code. Using values from the external Kobweb library
    // was fine, but locally defined values would confuse the extraction flow, causing it to declare an unnecessary
    // style variable. Ironically, this meant Kobweb development (which happens in a `playground` project which uses
    // includeBuild on Kobweb, so all of its libraries were treated as source) broke regularly.
    fun testCompanionValuesFromSourceCanBeExtracted() = runProjectTest {
        myFixture.addFileToProject(
            "Palette.kt",
            // language=kotlin
            """
            import com.varabyte.kobweb.compose.ui.graphics.Colors

            class Palette {
                companion object {
                    val Accent = Colors.Green
                }
            }
            """.trimIndent(),
        )

        doTest(
            produceResult = { createResult("MyStyle", useConciseSyntax = true) },
            // Before
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*

            @Composable
            fun SomePage() {
                M<caret>odifier.color(Palette.Accent)
            }
            """.trimIndent(),
            // After
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.silk.style.CssStyle
            import com.varabyte.kobweb.silk.style.base
            import com.varabyte.kobweb.silk.style.toModifier

            val MyStyle = CssStyle.base {
                Modifier.color(Palette.Accent)
            }

            @Composable
            fun SomePage() {
                MyStyle.toModifier()
            }
            """.trimIndent()
        )
    }

    fun testExtractStylesWithLocalBounds() = runProjectTest {
        doTest(
            produceResult = { createResult("MyStyle", useConciseSyntax = false) },
            // Before
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.compose.ui.graphics.Colors
            import org.jetbrains.compose.web.css.percent

            @Composable
            fun SomePage() {
                val w = 70.percent
                val c = Colors.Green
                
                M<caret>odifier.width(w).color(c)
            }
            """.trimIndent(),
            // After
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.css.CSSLengthOrPercentageNumericValue
            import com.varabyte.kobweb.compose.css.StyleVariable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.compose.ui.graphics.Colors
            import com.varabyte.kobweb.silk.style.CssStyle
            import com.varabyte.kobweb.silk.style.toModifier
            import org.jetbrains.compose.web.css.CSSColorValue
            import org.jetbrains.compose.web.css.percent
            
            private val MyStyle_WidthVar by StyleVariable<CSSLengthOrPercentageNumericValue>()
            private val MyStyle_ColorVar by StyleVariable<CSSColorValue>()
            val MyStyle = CssStyle {
                base {
                    Modifier
                        .width(MyStyle_WidthVar.value())
                        .color(MyStyle_ColorVar.value())
                }
            }
            
            @Composable
            fun SomePage() {
                val w = 70.percent
                val c = Colors.Green
            
                MyStyle.toModifier()
                    .setVariable(MyStyle_WidthVar, w)
                    .setVariable(MyStyle_ColorVar, c)
            }
            """.trimIndent()
        )
    }

    fun testDeterminingLocallyBoundParametersAppliesToClassMembers() = runProjectTest {
        doTest(
            produceResult = { createResult("MyStyle", useConciseSyntax = false) },
            // Before
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.compose.ui.graphics.Colors
            import org.jetbrains.compose.web.css.percent
            import org.jetbrains.compose.web.css.px

            abstract class MyWidgetBase {
                val height = 100.px
            }

            class MyWidget : MyWidgetBase() {
                val padding = 10.percent
                val br = 5.px

                @Composable
                fun Render() {
                    M<caret>odifier
                        .padding(padding)
                        .borderRadius(this.br)
                        .height(super.height)
                }
            }
            """.trimIndent(),
            // After
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.css.CSSLengthOrPercentageNumericValue
            import com.varabyte.kobweb.compose.css.StyleVariable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.compose.ui.graphics.Colors
            import com.varabyte.kobweb.silk.style.CssStyle
            import com.varabyte.kobweb.silk.style.toModifier
            import org.jetbrains.compose.web.css.percent
            import org.jetbrains.compose.web.css.px
            
            abstract class MyWidgetBase {
                val height = 100.px
            }

            private val MyStyle_PaddingVar by StyleVariable<CSSLengthOrPercentageNumericValue>()
            private val MyStyle_BorderRadiusVar by StyleVariable<CSSLengthOrPercentageNumericValue>()
            private val MyStyle_HeightVar by StyleVariable<CSSLengthOrPercentageNumericValue>()
            val MyStyle = CssStyle {
                base {
                    Modifier
                        .padding(MyStyle_PaddingVar.value())
                        .borderRadius(MyStyle_BorderRadiusVar.value())
                        .height(MyStyle_HeightVar.value())
                }
            }

            class MyWidget : MyWidgetBase() {
                val padding = 10.percent
                val br = 5.px

                @Composable
                fun Render() {
                    MyStyle.toModifier()
                        .setVariable(MyStyle_PaddingVar, padding)
                        .setVariable(MyStyle_BorderRadiusVar, this.br)
                        .setVariable(MyStyle_HeightVar, super.height)
                }
            }
            """.trimIndent()
        )
    }


    fun testExtractAttributes() = runProjectTest {
        doTest(
            produceResult = { createResult("MyStyle", useConciseSyntax = false, extractAttributes = true) },
            // Before
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import org.jetbrains.compose.web.css.percent

            @Composable
            fun SomePage() {
                M<caret>odifier.id("hi").width(50.percent).tabIndex(0)
            }
            """.trimIndent(),
            // After
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.silk.style.CssStyle
            import com.varabyte.kobweb.silk.style.toModifier
            import org.jetbrains.compose.web.css.percent

            val MyStyle = CssStyle(extraModifier = { Modifier.id("hi").tabIndex(0) }) {
                base {
                    Modifier.width(50.percent)
                }
            }
            
            @Composable
            fun SomePage() {
                MyStyle.toModifier()
            }
            """.trimIndent()
        )
    }

    fun testLeaveAttributesInline() = runProjectTest {
        doTest(
            produceResult = { createResult("MyStyle", useConciseSyntax = false, extractAttributes = false) },
            // Before
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import org.jetbrains.compose.web.css.percent

            @Composable
            fun SomePage() {
                M<caret>odifier.id("hi").width(50.percent).tabIndex(0)
            }
            """.trimIndent(),
            // After
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.silk.style.CssStyle
            import com.varabyte.kobweb.silk.style.toModifier
            import org.jetbrains.compose.web.css.percent

            val MyStyle = CssStyle {
                base {
                    Modifier.width(50.percent)
                }
            }
            
            @Composable
            fun SomePage() {
                MyStyle.toModifier()
                    .id("hi")
                    .tabIndex(0)
            }
            """.trimIndent()
        )
    }

    fun testAttributesExtractedOnlyIfPossible() = runProjectTest {
        doTest(
            produceResult = { createResult("MyStyle", useConciseSyntax = false, extractAttributes = true) },
            // Before,
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import org.jetbrains.compose.web.css.percent

            @Composable
            fun SomePage() {
                val tabIndex = 0
                M<caret>odifier.id("hi").width(50.percent).tabIndex(tabIndex)
            }
            """.trimIndent(),
            // After
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.silk.style.CssStyle
            import com.varabyte.kobweb.silk.style.toModifier
            import org.jetbrains.compose.web.css.percent

            val MyStyle = CssStyle(extraModifier = { Modifier.id("hi") }) {
                base {
                    Modifier.width(50.percent)
                }
            }
            
            @Composable
            fun SomePage() {
                val tabIndex = 0
                MyStyle.toModifier().tabIndex(tabIndex)
            }
            """.trimIndent()
        )
    }

    fun testAttributesWithComposableValuesAreExtracted() = runProjectTest {
        doTest(
            produceResult = { createResult("MyStyle", useConciseSyntax = true, extractAttributes = true) },
            // Before
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.silk.theme.colors.ColorMode
            import org.jetbrains.compose.web.css.percent

            @Composable
            fun produceId() = "hi"

            @Composable
            fun SomePage() {
                M<caret>odifier
                    .id(produceId())
                    .title(if (ColorMode.current.isDark) "Dark" else "Light")
                    .width(50.percent)
            }
            """.trimIndent(),
            // After
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.silk.style.CssStyle
            import com.varabyte.kobweb.silk.style.base
            import com.varabyte.kobweb.silk.style.toModifier
            import com.varabyte.kobweb.silk.theme.colors.ColorMode
            import org.jetbrains.compose.web.css.percent

            @Composable
            fun produceId() = "hi"

            val MyStyle = CssStyle.base(extraModifier = {
                Modifier.id(produceId()).title(if (ColorMode.current.isDark) "Dark" else "Light")
            }) {
                Modifier.width(50.percent)
            }

            @Composable
            fun SomePage() {
                MyStyle.toModifier()
            }
            """.trimIndent()
        )
    }

    // A modifier the plugin can't trace to `styleModifier` or `attrsModifier` has an unknown type, so the wizard can't
    // tell where it belongs and leaves it at the call site
    fun testModifiersOfUnknownTypeAreNotExtracted() = runProjectTest {
        doTest(
            produceResult = { createResult("MyStyle", useConciseSyntax = true, extractAttributes = true) },
            // Before
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import org.jetbrains.compose.web.css.percent

            fun Modifier.unchanged(): Modifier = this

            @Composable
            fun SomePage() {
                M<caret>odifier.unchanged().width(50.percent)
            }
            """.trimIndent(),
            // After
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.silk.style.CssStyle
            import com.varabyte.kobweb.silk.style.base
            import com.varabyte.kobweb.silk.style.toModifier
            import org.jetbrains.compose.web.css.percent

            fun Modifier.unchanged(): Modifier = this

            val MyStyle = CssStyle.base {
                Modifier.width(50.percent)
            }

            @Composable
            fun SomePage() {
                MyStyle.toModifier().unchanged()
            }
            """.trimIndent()
        )
    }

    fun testExtractModifierWithDefaultValues() = runProjectTest {
        doTest(
            produceResult = { createResult("MyStyle", useConciseSyntax = true) },
            // Before
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import org.jetbrains.compose.web.css.px

            @Composable
            fun SomePage() {
                val marginTop = 5.px
                M<caret>odifier
                    .padding(right = 10.px)
                    .margin(top = marginTop)
            }
            """.trimIndent(),
            // After
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.css.CSSLengthOrPercentageNumericValue
            import com.varabyte.kobweb.compose.css.StyleVariable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.silk.style.CssStyle
            import com.varabyte.kobweb.silk.style.base
            import com.varabyte.kobweb.silk.style.toModifier
            import org.jetbrains.compose.web.css.px

            private val MyStyle_MarginTopVar by StyleVariable<CSSLengthOrPercentageNumericValue>()
            val MyStyle = CssStyle.base {
                Modifier
                    .padding(right = 10.px)
                    .margin(top = MyStyle_MarginTopVar.value())
            }

            @Composable
            fun SomePage() {
                val marginTop = 5.px
                MyStyle.toModifier().setVariable(MyStyle_MarginTopVar, marginTop)
            }
            """.trimIndent(),
        )
    }

    fun testExtractModifierWithVarArgValues() = runProjectTest {
        doTest(
            produceResult = { createResult("MyStyle", useConciseSyntax = true) },
            // Before
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*

            @Composable
            fun SomePage() {
                M<caret>odifier.fontFamily("Arial", "Helvetica", "sans-serif")
            }
            """.trimIndent(),
            // After
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.silk.style.CssStyle
            import com.varabyte.kobweb.silk.style.base
            import com.varabyte.kobweb.silk.style.toModifier

            val MyStyle = CssStyle.base {
                Modifier.fontFamily("Arial", "Helvetica", "sans-serif")
            }

            @Composable
            fun SomePage() {
                MyStyle.toModifier()
            }
            """.trimIndent(),
        )
    }

    fun testLocallyBoundVarargStyleModifierCannotBeExtracted() = runProjectTest {
        // NOTE: We might someday decide to support non-spread vararg parameters, as in:
        // ```
        // // Before
        // val font1 = "Arial"
        // val font2 = "Helvectica"
        // fontFamily(font1, font2)
        //
        // // After
        // private val MyStyle_FontFamily1Var by StyleProperty<String>()
        // private val MyStyle_FontFamily2Var by StyleProperty<String>()
        // ...
        //
        // MyStyle.toModifier()
        //   .setVariable(MyStyle_FontFamily1Var, font1)
        //   .setVariable(MyStyle_FontFamily2Var, font2)
        // ```
        // but that will add a fair amount of complexity to our code gen code, and it's probably not something anyone
        // will actually do in practice. So for now we just refuse to extract it.
        //
        // No matter what, we will never be able to extract the spread operator version, as we can't set StyleProperty
        // to type Array<T> or whatever.

        doTest(
            produceResult = { createResult("MyStyle", useConciseSyntax = true) },
            // Before
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*

            @Composable
            fun SomePage() {
                val fonts = arrayOf("Arial", "Helvetica", "sans-serif")
                val willChangeLeft = "Left"
                val willChangeTop = "Top"
                Modifie<caret>r
                    .fontFamily(*fonts)
                    .willChange(willChangeLeft, willChangeTop)
            }
            """.trimIndent(),
            // After
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.silk.style.CssStyle
            import com.varabyte.kobweb.silk.style.base
            import com.varabyte.kobweb.silk.style.toModifier

            val MyStyle = CssStyle.base {
                Modifier
            }

            @Composable
            fun SomePage() {
                val fonts = arrayOf("Arial", "Helvetica", "sans-serif")
                val willChangeLeft = "Left"
                val willChangeTop = "Top"
                MyStyle.toModifier()
                    .fontFamily(*fonts)
                    .willChange(willChangeLeft, willChangeTop)
            }
            """.trimIndent(),
        )
    }

    fun testComposableValuesCannotBeExtracted() = runProjectTest {
        doTest(
            produceResult = { createResult("MyStyle", useConciseSyntax = true) },
            // Before
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import org.jetbrains.compose.web.css.px

            @get:Composable
            private val PADDING_RIGHT get() = 10.px
            
            @Composable
            private fun produceMarginTop() = 5.px

            @Composable
            fun SomePage() {
                M<caret>odifier
                    .padding(right = PADDING_RIGHT)
                    .margin(top = produceMarginTop())
            }
            """.trimIndent(),
            // After
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.css.CSSLengthOrPercentageNumericValue
            import com.varabyte.kobweb.compose.css.StyleVariable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.silk.style.CssStyle
            import com.varabyte.kobweb.silk.style.base
            import com.varabyte.kobweb.silk.style.toModifier
            import org.jetbrains.compose.web.css.px

            @get:Composable
            private val PADDING_RIGHT get() = 10.px
            
            @Composable
            private fun produceMarginTop() = 5.px

            private val MyStyle_PaddingRightVar by StyleVariable<CSSLengthOrPercentageNumericValue>()
            private val MyStyle_MarginTopVar by StyleVariable<CSSLengthOrPercentageNumericValue>()
            val MyStyle = CssStyle.base {
                Modifier
                    .padding(right = MyStyle_PaddingRightVar.value())
                    .margin(top = MyStyle_MarginTopVar.value())
            }

            @Composable
            fun SomePage() {
                MyStyle.toModifier()
                    .setVariable(MyStyle_PaddingRightVar, PADDING_RIGHT)
                    .setVariable(MyStyle_MarginTopVar, produceMarginTop())
            }
            """.trimIndent(),
        )
    }

    fun testColorModeReferencesConvertedToStyleBlockColorModeProperty() = runProjectTest {
        // There are four ways to reference ColorMode inside a modifier chain while inside a composable context...
        // 1) Directly (ColorMode.current)
        // 2) By state value (ColorMode.currentState.value)
        // 3) Indirectly via a variable (val colorMode = ColorMode.current)
        // 4) Indirectly via state delegate (val colorMode by ColorMode.currentState)
        // Our extract logic should intercept all of them.
        doTest(
            produceResult = { createResult("MyStyle", useConciseSyntax = true) },
            // Before
            """
            import androidx.compose.runtime.*
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.compose.ui.graphics.Colors
            import com.varabyte.kobweb.silk.theme.colors.ColorMode
            import org.jetbrains.compose.web.css.CSSColorValue
            import org.jetbrains.compose.web.css.px

            @Composable
            fun SomePage() {
                val borderWidth = 1.px
                var colorByState by ColorMode.currentState
                val colorMode = ColorMode.current
                M<caret>odifier
                    .border(borderWidth, color = if (colorByState.isDark) Colors.White else Colors.Black)
                    .color(if (colorMode.isDark) Colors.Green else Colors.Red)
                    .backgroundColor(if (ColorMode.current.isDark) Colors.Red else Colors.Green)
                    .accentColor(if (ColorMode.currentState.value.isDark) Colors.Magenta else Colors.Purple)
            }
            """.trimIndent(),
            // After
            """
            import androidx.compose.runtime.*
            import com.varabyte.kobweb.compose.css.CSSLengthNumericValue
            import com.varabyte.kobweb.compose.css.StyleVariable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.compose.ui.graphics.Colors
            import com.varabyte.kobweb.silk.style.CssStyle
            import com.varabyte.kobweb.silk.style.base
            import com.varabyte.kobweb.silk.style.toModifier
            import com.varabyte.kobweb.silk.theme.colors.ColorMode
            import org.jetbrains.compose.web.css.CSSColorValue
            import org.jetbrains.compose.web.css.px

            private val MyStyle_BorderWidthVar by StyleVariable<CSSLengthNumericValue>()
            val MyStyle = CssStyle.base {
                Modifier
                    .border(MyStyle_BorderWidthVar.value(), color = if (colorMode.isDark) Colors.White else Colors.Black)
                    .color(if (colorMode.isDark) Colors.Green else Colors.Red)
                    .backgroundColor(if (colorMode.isDark) Colors.Red else Colors.Green)
                    .accentColor(if (colorMode.isDark) Colors.Magenta else Colors.Purple)
            }

            @Composable
            fun SomePage() {
                val borderWidth = 1.px
                var colorByState by ColorMode.currentState
                val colorMode = ColorMode.current
                MyStyle.toModifier().setVariable(MyStyle_BorderWidthVar, borderWidth)
            }
            """.trimIndent(),
        )
    }

    // We need to be careful that we aren't too aggressive in converting colormode variables into `colorMode`.
    fun testColorModeVariableMayStillNeedToBeSetByStyleVariable() = runProjectTest {
        doTest(
            produceResult = { createResult("MyStyle", useConciseSyntax = true) },
            // Before
            """
            import androidx.compose.runtime.*
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.compose.ui.graphics.Colors
            import com.varabyte.kobweb.silk.theme.colors.ColorMode
            import kotlin.random.Random
            import org.jetbrains.compose.web.css.CSSColorValue

            @Composable
            fun SomePage() {
                fun ColorMode.toColor(): CSSColorValue {
                    return when (this) {
                        ColorMode.LIGHT -> Colors.Black
                        ColorMode.DARK -> Colors.White
                    }
                }

                val color = ColorMode.current.toColor()
                val colorModeOrLight = if (Random.nextBoolean()) ColorMode.current else ColorMode.LIGHT
                M<caret>odifier
                    .color(color)
                    .backgroundColor(colorModeOrLight.toColor())
            }
            """.trimIndent(),
            // After
            """
            import androidx.compose.runtime.*
            import com.varabyte.kobweb.compose.css.StyleVariable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.compose.ui.graphics.Colors
            import com.varabyte.kobweb.silk.style.CssStyle
            import com.varabyte.kobweb.silk.style.base
            import com.varabyte.kobweb.silk.style.toModifier
            import com.varabyte.kobweb.silk.theme.colors.ColorMode
            import kotlin.random.Random
            import org.jetbrains.compose.web.css.CSSColorValue

            private val MyStyle_ColorVar by StyleVariable<CSSColorValue>()
            private val MyStyle_BackgroundColorVar by StyleVariable<CSSColorValue>()
            val MyStyle = CssStyle.base {
                Modifier
                    .color(MyStyle_ColorVar.value())
                    .backgroundColor(MyStyle_BackgroundColorVar.value())
            }

            @Composable
            fun SomePage() {
                fun ColorMode.toColor(): CSSColorValue {
                    return when (this) {
                        ColorMode.LIGHT -> Colors.Black
                        ColorMode.DARK -> Colors.White
                    }
                }

                val color = ColorMode.current.toColor()
                val colorModeOrLight = if (Random.nextBoolean()) ColorMode.current else ColorMode.LIGHT
                MyStyle.toModifier()
                    .setVariable(MyStyle_ColorVar, color)
                    .setVariable(MyStyle_BackgroundColorVar, colorModeOrLight.toColor())
            }
            """.trimIndent(),
        )
    }

    // `colorMode` only exists inside the style block, so values set at the call site must keep their ColorMode
    // references as written
    fun testColorModeReferencesAreKeptInStyleVariableValues() = runProjectTest {
        doTest(
            produceResult = { createResult("MyStyle", useConciseSyntax = true) },
            // Before
            """
            import androidx.compose.runtime.*
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.compose.ui.graphics.Colors
            import com.varabyte.kobweb.silk.theme.colors.ColorMode
            import org.jetbrains.compose.web.css.CSSColorValue

            @Composable
            fun SomePage() {
                val darkColor = Colors.Red
                M<caret>odifier.color(if (ColorMode.current.isDark) darkColor else Colors.Blue)
            }
            """.trimIndent(),
            // After
            """
            import androidx.compose.runtime.*
            import com.varabyte.kobweb.compose.css.StyleVariable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.compose.ui.graphics.Colors
            import com.varabyte.kobweb.silk.style.CssStyle
            import com.varabyte.kobweb.silk.style.base
            import com.varabyte.kobweb.silk.style.toModifier
            import com.varabyte.kobweb.silk.theme.colors.ColorMode
            import org.jetbrains.compose.web.css.CSSColorValue

            private val MyStyle_ColorVar by StyleVariable<CSSColorValue>()
            val MyStyle = CssStyle.base {
                Modifier.color(MyStyle_ColorVar.value())
            }

            @Composable
            fun SomePage() {
                val darkColor = Colors.Red
                MyStyle.toModifier().setVariable(MyStyle_ColorVar, if (ColorMode.current.isDark) darkColor else Colors.Blue)
            }
            """.trimIndent(),
        )
    }

    // `colorMode` doesn't exist in `extraModifier`, so attribute modifiers that use a local ColorMode stay inline
    fun testAttributesThatReferenceLocalColorModeAreNotExtracted() = runProjectTest {
        doTest(
            produceResult = { createResult("MyStyle", useConciseSyntax = true, extractAttributes = true) },
            // Before
            """
            import androidx.compose.runtime.*
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.silk.theme.colors.ColorMode
            import org.jetbrains.compose.web.css.percent

            @Composable
            fun SomePage() {
                val colorMode = ColorMode.current
                M<caret>odifier.id(if (colorMode.isDark) "dark" else "light").width(50.percent)
            }
            """.trimIndent(),
            // After
            """
            import androidx.compose.runtime.*
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.silk.style.CssStyle
            import com.varabyte.kobweb.silk.style.base
            import com.varabyte.kobweb.silk.style.toModifier
            import com.varabyte.kobweb.silk.theme.colors.ColorMode
            import org.jetbrains.compose.web.css.percent

            val MyStyle = CssStyle.base {
                Modifier.width(50.percent)
            }

            @Composable
            fun SomePage() {
                val colorMode = ColorMode.current
                MyStyle.toModifier().id(if (colorMode.isDark) "dark" else "light")
            }
            """.trimIndent(),
        )
    }

    fun testUnrelatedMutableStateValueIsNotColorMode() = runProjectTest {
        doTest(
            produceResult = { createResult("MyStyle", useConciseSyntax = true) },
            // Before
            """
            import androidx.compose.runtime.Composable
            import androidx.compose.runtime.MutableState
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.compose.ui.graphics.Colors
            import org.jetbrains.compose.web.css.CSSColorValue
    
            val activeColorState = object : MutableState<CSSColorValue> {
                override var value: CSSColorValue = Colors.Red
                override fun component1() = value
                override fun component2(): (CSSColorValue) -> Unit = { value = it }
            }
    
            @Composable
            fun SomePage() {
                M<caret>odifier.color(activeColorState.value)
            }
            """.trimIndent(),
            // After
            """
            import androidx.compose.runtime.Composable
            import androidx.compose.runtime.MutableState
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.compose.ui.graphics.Colors
            import com.varabyte.kobweb.silk.style.CssStyle
            import com.varabyte.kobweb.silk.style.base
            import com.varabyte.kobweb.silk.style.toModifier
            import org.jetbrains.compose.web.css.CSSColorValue
    
            val activeColorState = object : MutableState<CSSColorValue> {
                override var value: CSSColorValue = Colors.Red
                override fun component1() = value
                override fun component2(): (CSSColorValue) -> Unit = { value = it }
            }
    
            val MyStyle = CssStyle.base {
                Modifier.color(activeColorState.value)
            }
    
            @Composable
            fun SomePage() {
                MyStyle.toModifier()
            }
            """.trimIndent(),
        )
    }

    fun testExtractionBringsCommentsAlong() = runProjectTest {
        doTest(
            produceResult = { createResult("MyStyle", useConciseSyntax = true) },
            // Before
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.compose.ui.graphics.Colors
            import org.jetbrains.compose.web.css.percent

            @Composable
            fun SomePage() {
                M<caret>odifier
                    // Overhead comment
                    // Multiple lines
                    .width(70.percent)
                    .height(30.percent) // Trailing comment
                    // Overhead comment and...
                    .color(Colors.Green) // ... trailing comment
            }
            """.trimIndent(),
            // After
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.compose.ui.graphics.Colors
            import com.varabyte.kobweb.silk.style.CssStyle
            import com.varabyte.kobweb.silk.style.base
            import com.varabyte.kobweb.silk.style.toModifier
            import org.jetbrains.compose.web.css.percent

            val MyStyle = CssStyle.base {
                Modifier
                    // Overhead comment
                    // Multiple lines
                    .width(70.percent)
                    .height(30.percent) // Trailing comment
                    // Overhead comment and...
                    .color(Colors.Green) // ... trailing comment
            }

            @Composable
            fun SomePage() {
                MyStyle.toModifier()
            }
            """.trimIndent(),
        )
    }

    fun testExtractionBringsCommentsAlong_OverheadCommentForcesNewlineAboveSingleModifierCase() = runProjectTest {
        // Normally, extract CSS style logic for single modifiers uses a one-liner concise syntax, but if we have an
        // overhead comment, it forces the less concise syntax so it has a place to add the comment.

        doTest(
            produceResult = { createResult("MyStyle", useConciseSyntax = true) },
            // Before
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import org.jetbrains.compose.web.css.percent

            @Composable
            fun SomePage() {
                M<caret>odifier
                    // Overhead comment
                    .width(70.percent)
            }
            """.trimIndent(),
            // After
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.silk.style.CssStyle
            import com.varabyte.kobweb.silk.style.base
            import com.varabyte.kobweb.silk.style.toModifier
            import org.jetbrains.compose.web.css.percent

            val MyStyle = CssStyle.base {
                Modifier
                    // Overhead comment
                    .width(70.percent)
            }

            @Composable
            fun SomePage() {
                MyStyle.toModifier()
            }
            """.trimIndent(),
        )
    }

    fun testExtractionMovesCommentsForAttributeModifiers() = runProjectTest {
        doTest(
            produceResult = { createResult("MyStyle", useConciseSyntax = true, extractAttributes = true) },
            // Before
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import org.jetbrains.compose.web.css.percent

            @Composable
            fun SomePage() {
                M<caret>odifier
                    // Overhead comment
                    .id("hi") // Trailing comment
                    // Overhead comment #2
                    .tabIndex(0) // Trailing comment #2
            }
            """.trimIndent(),
            // After
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.silk.style.CssStyle
            import com.varabyte.kobweb.silk.style.base
            import com.varabyte.kobweb.silk.style.toModifier
            import org.jetbrains.compose.web.css.percent

            val MyStyle = CssStyle.base(extraModifier = {
                Modifier
                    // Overhead comment
                    .id("hi") // Trailing comment
                    // Overhead comment #2
                    .tabIndex(0) // Trailing comment #2
            }) {
                Modifier
            }

            @Composable
            fun SomePage() {
                MyStyle.toModifier()
            }
            """.trimIndent(),
        )
    }

    fun testExtractionDoesNotDeleteFinalTrailingCommentIfAssociatedModifierIsNotExtracted() = runProjectTest {
        doTest(
            produceResult = { createResult("MyStyle", useConciseSyntax = true) },
            // Before
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import org.jetbrains.compose.web.css.percent

            @Composable
            fun SomePage() {
                val id = "hi"
                M<caret>odifier
                    .width(70.percent) // Trailing comment moved
                    .id(id) // Trailing comment left in place
            }
            """.trimIndent(),
            // After
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.silk.style.CssStyle
            import com.varabyte.kobweb.silk.style.base
            import com.varabyte.kobweb.silk.style.toModifier
            import org.jetbrains.compose.web.css.percent

            val MyStyle = CssStyle.base {
                Modifier.width(70.percent) // Trailing comment moved
            }

            @Composable
            fun SomePage() {
                val id = "hi"
                MyStyle.toModifier().id(id) // Trailing comment left in place
            }
            """.trimIndent(),
        )
    }

    // Kotlin imports system classes by default, so we don't need to manually add imports for those cases
    fun testDefaultImportsAreNotAdded() = runProjectTest {
        doTest(
            produceResult = { createResult("MyStyle", useConciseSyntax = true) },
            // Before
            """
            import androidx.compose.runtime.*
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*

            @Composable
            fun SomePage() {
                val opacity = 0.5
                M<caret>odifier.opacity(opacity)
            }
            """.trimIndent(),
            // After
            """
            import androidx.compose.runtime.*
            import com.varabyte.kobweb.compose.css.StyleVariable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.silk.style.CssStyle
            import com.varabyte.kobweb.silk.style.base
            import com.varabyte.kobweb.silk.style.toModifier

            private val MyStyle_OpacityVar by StyleVariable<Number>()
            val MyStyle = CssStyle.base {
                Modifier.opacity(MyStyle_OpacityVar.value())
            }

            @Composable
            fun SomePage() {
                val opacity = 0.5
                MyStyle.toModifier().setVariable(MyStyle_OpacityVar, opacity)
            }
            """.trimIndent(),
        )
    }

    // Kobweb's StyleVariables can only hold CSS property values, numbers, and strings, so a locally bound value of any
    // other type has to stay at the call site
    fun testStyleModifiersWithValuesAStyleVariableCannotHoldAreNotExtracted() = runProjectTest {
        myFixture.addFileToProject(
            "Highlighted.kt",
            """
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.styleModifier

            fun Modifier.highlighted(enabled: Boolean) = styleModifier {
                property("outline-style", if (enabled) "solid" else "none")
            }
            """.trimIndent(),
        )

        doTest(
            produceResult = { createResult("MyStyle", useConciseSyntax = true) },
            // Before
            """
            import androidx.compose.runtime.*
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import org.jetbrains.compose.web.css.percent

            @Composable
            fun SomePage(enabled: Boolean) {
                M<caret>odifier.width(70.percent).highlighted(enabled)
            }
            """.trimIndent(),
            // After
            """
            import androidx.compose.runtime.*
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.silk.style.CssStyle
            import com.varabyte.kobweb.silk.style.base
            import com.varabyte.kobweb.silk.style.toModifier
            import org.jetbrains.compose.web.css.percent

            val MyStyle = CssStyle.base {
                Modifier.width(70.percent)
            }

            @Composable
            fun SomePage(enabled: Boolean) {
                MyStyle.toModifier().highlighted(enabled)
            }
            """.trimIndent(),
        )
    }

    fun testRepeatedModifiersGetUniqueStyleVariableNames() = runProjectTest {
        doTest(
            produceResult = { createResult("MyStyle", useConciseSyntax = true) },
            // Before
            """
            import androidx.compose.runtime.*
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.compose.ui.graphics.Colors

            @Composable
            fun SomePage() {
                val a = Colors.Red
                val b = Colors.Green
                val c = Colors.Blue
                M<caret>odifier.color(a).color(b).color(c)
            }
            """.trimIndent(),
            // After
            """
            import androidx.compose.runtime.*
            import com.varabyte.kobweb.compose.css.StyleVariable
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.compose.ui.graphics.Colors
            import com.varabyte.kobweb.silk.style.CssStyle
            import com.varabyte.kobweb.silk.style.base
            import com.varabyte.kobweb.silk.style.toModifier
            import org.jetbrains.compose.web.css.CSSColorValue

            private val MyStyle_ColorVar by StyleVariable<CSSColorValue>()
            private val MyStyle_Color2Var by StyleVariable<CSSColorValue>()
            private val MyStyle_Color3Var by StyleVariable<CSSColorValue>()
            val MyStyle = CssStyle.base {
                Modifier
                    .color(MyStyle_ColorVar.value())
                    .color(MyStyle_Color2Var.value())
                    .color(MyStyle_Color3Var.value())
            }

            @Composable
            fun SomePage() {
                val a = Colors.Red
                val b = Colors.Green
                val c = Colors.Blue
                MyStyle.toModifier()
                    .setVariable(MyStyle_ColorVar, a)
                    .setVariable(MyStyle_Color2Var, b)
                    .setVariable(MyStyle_Color3Var, c)
            }
            """.trimIndent(),
        )
    }

    fun testCallsAfterTheModifierChainEndsAreKept() = runProjectTest {
        myFixture.addFileToProject(
            "Describe.kt",
            """
            import com.varabyte.kobweb.compose.ui.Modifier

            fun Modifier.describe() = toString()
            """.trimIndent(),
        )

        doTest(
            produceResult = { createResult("MyStyle", useConciseSyntax = true) },
            // Before
            """
            import androidx.compose.runtime.*
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.graphics.Colors
            import com.varabyte.kobweb.compose.ui.modifiers.*

            @Composable
            fun SomePage() {
                val description = M<caret>odifier.color(Colors.Red).describe().uppercase()
            }
            """.trimIndent(),
            // After
            """
            import androidx.compose.runtime.*
            import com.varabyte.kobweb.compose.ui.Modifier
            import com.varabyte.kobweb.compose.ui.graphics.Colors
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.silk.style.CssStyle
            import com.varabyte.kobweb.silk.style.base
            import com.varabyte.kobweb.silk.style.toModifier

            val MyStyle = CssStyle.base {
                Modifier.color(Colors.Red)
            }

            @Composable
            fun SomePage() {
                val description = MyStyle.toModifier().describe().uppercase()
            }
            """.trimIndent(),
        )
    }
}
