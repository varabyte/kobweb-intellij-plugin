package com.varabyte.kobweb.intellij.inspections.supressors

import com.intellij.openapi.application.WriteAction
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase
import com.varabyte.kobweb.intellij.test.util.configureByTextAndHighlight
import org.jetbrains.kotlin.analysis.api.KaPlatformInterface
import org.jetbrains.kotlin.analysis.api.platform.modification.publishGlobalSourceModuleStateModificationEvent
import org.jetbrains.kotlin.idea.k2.codeinsight.inspections.UnusedSymbolInspection

class UnusedInspectionSuppressorApplicationTest : KobwebApplicationTestCase() {
    override fun onProjectCreated() {
        super.onProjectCreated()
        myFixture.enableInspections(UnusedSymbolInspection())
    }

    fun testFunctionsCalledByGeneratedCodeAreNotReportedAsUnused() = runProjectTest {
        // Kobweb generates code that calls functions with these annotations
        myFixture.configureByTextAndHighlight(
            "Index.kt",
            // language=kotlin
            """
            package com.example

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.App
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.init.InitKobweb
            import com.varabyte.kobweb.core.init.InitKobwebContext
            import com.varabyte.kobweb.silk.init.InitSilk
            import com.varabyte.kobweb.silk.init.InitSilkContext

            @App
            @Composable
            fun AppEntry(content: @Composable () -> Unit) {
                content()
            }

            @Page
            @Composable
            fun HomePage() {}

            @InitKobweb
            fun initKobweb(ctx: InitKobwebContext) {
                println(ctx)
            }

            @InitSilk
            fun initSilk(ctx: InitSilkContext) {
                println(ctx)
            }
            """.trimIndent()
        )
    }

    fun testFunctionsCalledByGeneratedCodeAreStillNotReportedAfterEdits() = runProjectTest {
        myFixture.configureByTextAndHighlight(
            "Index.kt",
            // language=kotlin
            """
            package com.example

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            @Page
            @Composable
            fun HomePage() {}<caret>
            """.trimIndent()
        )

        // Make sure we don't hold onto the analysis session that the first highlighting pass used (e.g. inside a cached
        // value), by invalidating that session and then editing the file (which invalidates any cached values).
        @OptIn(KaPlatformInterface::class)
        WriteAction.run<Throwable> { project.publishGlobalSourceModuleStateModificationEvent() }
        myFixture.type("\n")
        myFixture.checkHighlighting()
    }

    // Control test, to ensure that our other test is genuinely suppressing unused warnings
    fun testUnusedCodeIsBeingReported() = runProjectTest {
        myFixture.configureByTextAndHighlight(
            "Utils.kt",
            // language=kotlin
            """
            package com.example

            internal fun <warning>helper</warning>() {}
            """.trimIndent()
        )
    }
}
