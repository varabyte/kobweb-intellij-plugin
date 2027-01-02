@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.findUsages.markdown

import com.intellij.psi.JavaPsiFacade
import com.intellij.psi.util.PsiTreeUtil
import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*
import org.intellij.plugins.markdown.lang.MarkdownFileType
import org.intellij.plugins.markdown.lang.psi.impl.MarkdownParagraph
import org.jetbrains.kotlin.analysis.api.permissions.KaAllowAnalysisOnEdt
import org.jetbrains.kotlin.analysis.api.permissions.allowAnalysisOnEdt
import org.jetbrains.kotlin.idea.k2.codeinsight.inspections.UnusedSymbolInspection
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNamedFunction

@OptIn(KaAllowAnalysisOnEdt::class)
class MarkdownKobwebCallReferencesSearcherTest : KobwebApplicationTestCase() {
    private fun addWidgets(): KtFile {
        return myFixture.addFileToProject(
            "${TEST_GROUP.replace('.', '/')}/components/widgets/Widgets.kt",
            // language=kotlin
            """
            package $TEST_GROUP.components.widgets

            fun Button() {}
            """.trimIndent()
        ) as KtFile
    }

    private fun KtFile.findFunction(name: String): KtNamedFunction {
        return PsiTreeUtil.findChildrenOfType(this, KtNamedFunction::class.java).single { it.name == name }
    }

    fun testFindUsagesIncludesMarkdownCalls() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        val widgets = addWidgets()
        myFixture.addResource(
            "markdown/Index.md",
            $$"""
            {{{ .components.widgets.Button }}}

            Press ${.components.widgets.Button} to continue.
            """.trimIndent()
        )

        // Resolving runs Kotlin analysis, which IntelliJ normally does off the UI thread
        val usages = allowAnalysisOnEdt { myFixture.findUsages(widgets.findFunction("Button")) }

        assertThat(usages.filter { it.file?.fileType == MarkdownFileType.INSTANCE }.size).isEqualTo(2)
    }

    fun testFindUsagesIncludesCallsThroughFrontMatterAlias() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders),
    ) {
        val widgets = addWidgets()
        myFixture.addResource(
            "markdown/Index.md",
            $$"""
            ---
            imports:
              - .components.widgets.Button as Push
            ---
            {{{ Push }}}

            Press ${Push} to continue.
            """.trimIndent()
        )

        val usages = allowAnalysisOnEdt { myFixture.findUsages(widgets.findFunction("Button")) }

        assertThat(usages.filter { it.element is MarkdownParagraph }.size).isEqualTo(2)
    }

    fun testFindUsagesIncludesCallsThroughBuildScriptAlias() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders, imports = listOf(".components.widgets.Button as Push")),
    ) {
        val widgets = addWidgets()
        myFixture.addResource("markdown/Index.md", "{{{ Push }}}")

        val usages = allowAnalysisOnEdt { myFixture.findUsages(widgets.findFunction("Button")) }

        assertThat(usages.filter { it.element is MarkdownParagraph }.size).isEqualTo(1)
    }

    fun testRenamingFunctionUpdatesCalls() =runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        val widgets = addWidgets()
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            $$"""
            {{{ .components.widgets.Button("Hi") }}}

            Press ${.components.widgets.Button} to continue.
            """.trimIndent()
        )

        allowAnalysisOnEdt { myFixture.renameElement(widgets.findFunction("Button"), "Btn") }

        myFixture.checkResult(
            $$"""
            {{{ .components.widgets.Btn("Hi") }}}

            Press ${.components.widgets.Btn} to continue.
            """.trimIndent()
        )
    }

    fun testRenamingFunctionUpdatesShortNames() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders, imports = listOf(".components.widgets.*")),
    ) {
        val widgets = addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ Button }}}")

        allowAnalysisOnEdt { myFixture.renameElement(widgets.findFunction("Button"), "Btn") }

        myFixture.checkResult("{{{ Btn }}}")
    }

    fun testRenamingFunctionKeepsAlias() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        val widgets = addWidgets()
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            imports:
              - .components.widgets.Button as Push
            ---
            {{{ Push }}}
            """.trimIndent()
        )

        allowAnalysisOnEdt { myFixture.renameElement(widgets.findFunction("Button"), "Btn") }

        myFixture.checkResult(
            """
            ---
            imports:
              - .components.widgets.Btn as Push
            ---
            {{{ Push }}}
            """.trimIndent()
        )
    }

    fun testRenamingFunctionKeepsBuildScriptAlias() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders, imports = listOf(".components.widgets.Button as Push")),
    ) {
        val widgets = addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ Push }}}")

        allowAnalysisOnEdt { myFixture.renameElement(widgets.findFunction("Button"), "Btn") }

        myFixture.checkResult("{{{ Push }}}")
    }

    fun testRenamingPackageUpdatesCalls() =runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ .components.widgets.Button }}}")

        allowAnalysisOnEdt {
            myFixture.renameElement(
                JavaPsiFacade.getInstance(project).findPackage("$TEST_GROUP.components.widgets")!!,
                "controls",
            )
        }

        myFixture.checkResult("{{{ .components.controls.Button }}}")
    }

    fun testFunctionsOnlyCalledFromMarkdownAreNotUnused() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders)
    ) {
        myFixture.enableInspections(UnusedSymbolInspection())
        myFixture.addResource("markdown/Index.md", "{{{ .components.widgets.Button }}}")
        myFixture.configureByText(
            "Widgets.kt",
            // language=kotlin
            """
            package $TEST_GROUP.components.widgets

            fun Button() {}

            fun Unused() {}
            """.trimIndent()
        )

        val unusedNames = allowAnalysisOnEdt { myFixture.doHighlighting() }
            .filter { it.description?.contains("never used") == true }
            .map { it.text }

        assertThat(unusedNames).containsExactly("Unused")
    }
}
