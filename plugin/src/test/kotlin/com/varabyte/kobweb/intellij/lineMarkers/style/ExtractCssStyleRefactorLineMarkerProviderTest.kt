@file:Suppress("FunctionName", "OverrideOnly", "LocalVariableName")

package com.varabyte.kobweb.intellij.lineMarkers.style

import com.intellij.codeInsight.daemon.MergeableLineMarkerInfo
import com.intellij.testFramework.TestActionEvent
import com.varabyte.kobweb.intellij.lineMarkers.KobwebLineMarkerTestBase
import com.varabyte.kobweb.intellij.wizards.style.ExtractCssStyleWizard
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*

class ExtractCssStyleRefactorLineMarkerProviderTest : KobwebLineMarkerTestBase() {
    fun testGutterIconShownForInlineModifierChain() = runProjectTest {
        doTest(
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.*
            import com.varabyte.kobweb.compose.ui.graphics.*
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.silk.style.*
            import org.jetbrains.compose.web.css.*

            val NO_GUTTER_MODIFIER_PROPERTY = Modifier.fillMaxWidth().color(Colors.Green)

            val SomeStyle = CssStyle(extraModifier = { Modifier.id("hi") }) { // No gutter
                base {
                    Modifier.fillMaxWidth().color(Colors.Green) // No gutter
                }
            }

            @Composable
            fun SomePage() {
                Modifier.fillMaxWidth().color(Colors.Green) $GUTTER_TAG
                val id = "id"
                Modifier.id(id).borderRadius(5.px) $GUTTER_TAG
            }
            """.trimIndent(),
            acceptLineMarker = { it.lineMarkerTooltip == ExtractCssStyleWizard.TITLE }
        )
    }

    fun testMultipleModifiersAreSupportedBySingleMergedGutterIcon() = runProjectTest {
        // Intentionally add an underscore to the ID value to ensure that it doesn't get converted into a mnemonic
        doTest(
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.*
            import com.varabyte.kobweb.compose.ui.graphics.*
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.silk.style.*
            import org.jetbrains.compose.web.css.*

            @Composable
            fun SomePage() {
                Modifier.color(Colors.Green).then(Modifier $GUTTER_TAG
                    .id("my_id")
                    .borderRadius(5.px)).fillMaxWidth()
            }
            """.trimIndent(),
            acceptLineMarker = { MergeableLineMarkerInfo.getMergedMarkers(it).isNotEmpty() },
            assertLineMarker = { _, marker ->
                val menuEntries = marker.createGutterRenderer().popupMenuActions!!.getChildren(null)
                    .map { action -> TestActionEvent.createTestEvent(action).also { action.update(it) }.presentation.text }
                assertThat(menuEntries).containsExactly(
                    "Modifier.color(Colors.Green).then(…).fillMaxWidth()",
                    "Modifier.id(\"my_id\").borderRadius(5.px)",
                ).inOrder()
            }
        )
    }

    fun testMergedGutterIconCollapsesAliasedModifierChains() = runProjectTest {
        doTest(
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.Modifier as Moddy
            import com.varabyte.kobweb.compose.ui.graphics.*
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import org.jetbrains.compose.web.css.*

            @Composable
            fun SomePage() {
                Moddy.color(Colors.Green).then(Moddy.id("hi")) $GUTTER_TAG
            }
            """.trimIndent(),
            acceptLineMarker = { MergeableLineMarkerInfo.getMergedMarkers(it).isNotEmpty() },
            assertLineMarker = { _, marker ->
                val menuEntries = marker.createGutterRenderer().popupMenuActions!!.getChildren(null)
                    .map { action -> TestActionEvent.createTestEvent(action).also { action.update(it) }.presentation.text }
                assertThat(menuEntries).containsExactly(
                    "Moddy.color(Colors.Green).then(…)",
                    "Moddy.id(\"hi\")",
                ).inOrder()
            }
        )
    }

    fun testGutterIconExcludedFromNonComposableBlocks() = runProjectTest {
        doTest(
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.*
            import com.varabyte.kobweb.compose.ui.graphics.*
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.silk.style.*
            import org.jetbrains.compose.web.css.*

            fun nonComposableBlock(block: () -> Modifier) {
                block()
            }

            @Composable
            fun SomePage() {
                Modifier.color(Colors.Green) $GUTTER_TAG
                nonComposableBlock { Modifier.color(Colors.Red) }
            }
            """.trimIndent(),
            acceptLineMarker = { it.lineMarkerTooltip == ExtractCssStyleWizard.TITLE }
        )
    }

    fun testInlineLambdasAllowGutterIconsToShowUp() = runProjectTest {
        doTest(
            """
            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.compose.ui.*
            import com.varabyte.kobweb.compose.ui.graphics.*
            import com.varabyte.kobweb.compose.ui.modifiers.*
            import com.varabyte.kobweb.silk.style.*
            import org.jetbrains.compose.web.css.*

            @Composable
            fun SomePage() {
                Modifier.color(Colors.Green) $GUTTER_TAG
                run {
                    with(Unit) {
                        Modifier.color(Colors.Green) $GUTTER_TAG
                    }
                }
            }
            """.trimIndent(),
            acceptLineMarker = { it.lineMarkerTooltip == ExtractCssStyleWizard.TITLE }
        )
    }
}
