@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.references.markdown

import com.intellij.codeInsight.navigation.actions.GotoDeclarationAction
import com.intellij.psi.PsiNamedElement
import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.model.MarkdownFeatures
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*
import org.jetbrains.kotlin.analysis.api.permissions.KaAllowAnalysisOnEdt
import org.jetbrains.kotlin.analysis.api.permissions.allowAnalysisOnEdt

class MarkdownKobwebCallReferenceTest : KobwebApplicationTestCase() {
    private fun addWidgets() {
        myFixture.addFileToProject(
            "Widgets.kt",
            // language=kotlin
            """
            package $TEST_GROUP.components.widgets

            import androidx.compose.runtime.Composable

            @Composable
            fun Button() {}

            @Composable
            fun Button(label: String) {}
            """.trimIndent()
        )
    }

    /** Returns the names of the elements that Ctrl/Cmd+clicking at the caret navigates to. */
    @OptIn(KaAllowAnalysisOnEdt::class)
    private fun navigationTargetsAtCaret(): List<String?> {
        // Resolving runs Kotlin analysis, which IntelliJ normally does off the UI thread
        return allowAnalysisOnEdt {
            GotoDeclarationAction.findAllTargetElements(project, myFixture.editor, myFixture.caretOffset)
                .map { (it as? PsiNamedElement)?.name }
        }
    }

    fun testBlockCallLeadsToAllOverloads() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ .components.widgets.But<caret>ton(\"Hi\") }}}")

        assertThat(navigationTargetsAtCaret()).containsExactly("Button", "Button")
    }

    fun testPackageSegmentLeadsToPackage() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ .components.wid<caret>gets.Button }}}")

        assertThat(navigationTargetsAtCaret()).containsExactly("widgets")
    }

    fun testFullyQualifiedCallLeadsToFunction() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            "{{{ $TEST_GROUP.components.widgets.But<caret>ton }}}",
        )

        assertThat(navigationTargetsAtCaret()).containsExactly("Button", "Button")
    }

    fun testMultilineCallLeadsToFunction() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            # Index

            {{{ .components.widgets.But<caret>ton

            Some *content*

            }}}
            """.trimIndent()
        )

        assertThat(navigationTargetsAtCaret()).containsExactly("Button", "Button")
    }

    fun testInlineCallLeadsToFunction() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            $$"Press ${.components.widgets.Button} or ${.components.widgets.But<caret>ton(\"Hi\")} to continue.",
        )

        assertThat(navigationTargetsAtCaret()).containsExactly("Button", "Button")
    }

    fun testArgumentsDoNotNavigate() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ .components.widgets.Button(\"Bu<caret>tton\") }}}")

        assertThat(navigationTargetsAtCaret()).isEmpty()
    }

    fun testCallsInCodeDoNotNavigate() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            $$"Write `Press ${.components.widgets.But<caret>ton}` for a button.",
        )

        assertThat(navigationTargetsAtCaret()).isEmpty()
    }

    fun testCallsAreIgnoredWhenFeatureIsOff() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders, features = MarkdownFeatures(kobwebCall = false))
    ) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ .components.widgets.But<caret>ton }}}")

        assertThat(navigationTargetsAtCaret()).isEmpty()
    }

    fun testShortNameLeadsThroughFrontMatterImport() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            imports:
              - .components.widgets.Button
            ---
            {{{ But<caret>ton }}}
            """.trimIndent()
        )

        assertThat(navigationTargetsAtCaret()).containsExactly("Button", "Button")
    }

    fun testAliasLeadsToImportedFunction() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            imports:
              - .components.widgets.Button as Btn
            ---
            {{{ Bt<caret>n }}}
            """.trimIndent()
        )

        assertThat(navigationTargetsAtCaret()).containsExactly("Button", "Button")
    }

    fun testShortNameLeadsThroughBuildScriptWildcardImport() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders, imports = listOf(".components.widgets.*")),
    ) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", $$"Press ${But<caret>ton} to continue.")

        assertThat(navigationTargetsAtCaret()).containsExactly("Button", "Button")
    }

    fun testWildcardImportDoesNotBringInSubpackages() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders, imports = listOf(".components.*")),
    ) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ wid<caret>gets.Button }}}")

        assertThat(navigationTargetsAtCaret()).isEmpty()
    }

    fun testExplicitImportWinsOverWildcardImport() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders, imports = listOf(".components.widgets.*")),
    ) {
        addWidgets()
        myFixture.addFileToProject(
            "OtherWidgets.kt",
            // language=kotlin
            """
            package $TEST_GROUP.components.other

            import androidx.compose.runtime.Composable

            @Composable
            fun Button(onClick: () -> Unit) {}
            """.trimIndent()
        )
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            imports:
              - .components.other.Button
            ---
            {{{ But<caret>ton }}}
            """.trimIndent()
        )

        // The other package has a single overload, unlike `widgets`
        assertThat(navigationTargetsAtCaret()).containsExactly("Button")
    }

    fun testFilesOutsideOfMarkdownFoldersAreIgnored() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders)
    ) {
        addWidgets()
        myFixture.addAndOpenResource("README.md", "{{{ .components.widgets.But<caret>ton }}}")

        assertThat(navigationTargetsAtCaret()).isEmpty()
    }
}
