@file:Suppress("FunctionName", "MayBeConstant")

package com.varabyte.kobweb.intellij.references.markdown.yaml

import com.intellij.codeInsight.TargetElementUtil
import com.intellij.psi.impl.source.tree.injected.InjectedLanguageEditorUtil
import com.intellij.psi.JavaPsiFacade
import com.intellij.psi.PsiNamedElement
import com.intellij.psi.util.PsiTreeUtil
import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*
import org.jetbrains.kotlin.analysis.api.permissions.KaAllowAnalysisOnEdt
import org.jetbrains.kotlin.analysis.api.permissions.allowAnalysisOnEdt
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtObjectDeclaration

class MarkdownImportReferenceTest : KobwebApplicationTestCase() {
    private fun addWidgets(): KtFile {
        return myFixture.addFileToProject(
            "Widgets.kt",
            // language=kotlin
            """
            package $TEST_GROUP.components.widgets

            import androidx.compose.runtime.Composable

            @Composable
            fun Button() {}

            @Composable
            fun Button(label: String) {}

            @Composable
            private fun SecretButton() {}

            object Icons {
                val Home = "home"
            }
            """.trimIndent()
        ) as KtFile
    }

    /**
     * Returns the names of the elements that the import reference at the caret resolves to.
     *
     * Unlike `GotoDeclarationAction.findAllTargetElements`, this includes all targets of a reference with several.
     */
    @OptIn(KaAllowAnalysisOnEdt::class)
    private fun resolvedNamesAtCaret(): List<String?> {
        val editor = InjectedLanguageEditorUtil.getEditorForInjectedLanguageNoCommit(myFixture.editor, myFixture.file)
        val reference = TargetElementUtil.findReference(editor, editor.caretModel.offset) as MarkdownImportReference
        // Resolving runs Kotlin analysis, which IntelliJ normally does off the UI thread
        return allowAnalysisOnEdt {
            reference.multiResolve(false).map { (it.element as? PsiNamedElement)?.name }
        }
    }

    fun testNameLeadsToAllOverloads() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            imports:
              - .components.widgets.But<caret>ton
            ---
            # Index
            """.trimIndent()
        )

        assertThat(resolvedNamesAtCaret()).containsExactly("Button", "Button")
    }

    fun testPackageNameLeadsToPackage() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            imports:
              - .components.wid<caret>gets.*
            ---
            # Index
            """.trimIndent()
        )

        assertThat(resolvedNamesAtCaret()).containsExactly("widgets")
    }

    fun testObjectMemberLeadsToProperty() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            imports:
              - .components.widgets.Icons.Ho<caret>me as HomeIcon
            ---
            # Index
            """.trimIndent()
        )

        assertThat(resolvedNamesAtCaret()).containsExactly("Home")
    }

    fun testCompletionListsImportableMembers() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            imports:
              - .components.widgets.<caret>
            ---
            # Index
            """.trimIndent()
        )

        myFixture.completeBasic()

        assertThat(myFixture.lookupElementStrings!!).containsExactly("Button", "Icons")
    }

    fun testCompletingRelativePackage() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            imports:
              - .comp<caret>
            ---
            # Index
            """.trimIndent()
        )

        myFixture.completeBasic()

        myFixture.checkResult(
            """
            ---
            imports:
              - .components<caret>
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testCompletionListsLibraryDeclarations() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            imports:
              - com.varabyte.kobweb.core.layout.<caret>
            ---
            # Index
            """.trimIndent()
        )

        myFixture.completeBasic()

        assertThat(myFixture.lookupElementStrings!!).containsAllIn("Layout", "NoLayout")
    }

    fun testNoCompletionForOtherKeys() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            tags:
              - .components.widgets.<caret>
            ---
            # Index
            """.trimIndent()
        )

        myFixture.completeBasic()

        assertThat(myFixture.lookupElementStrings.orEmpty()).isEmpty()
    }

    fun testRenamingDeclarationUpdatesImport() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        val widgetsFile = addWidgets()
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            imports:
              - .components.widgets.Icons as Glyphs
            ---
            # Index
            """.trimIndent()
        )

        myFixture.renameElement(PsiTreeUtil.findChildOfType(widgetsFile, KtObjectDeclaration::class.java)!!, "SiteIcons")

        myFixture.checkResult(
            """
            ---
            imports:
              - .components.widgets.SiteIcons as Glyphs
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testRenamingPackageUpdatesImport() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        myFixture.addFileToProject(
            "${TEST_GROUP.replace('.', '/')}/components/widgets/Widgets.kt",
            // language=kotlin
            """
            package $TEST_GROUP.components.widgets

            fun Button() {}
            """.trimIndent()
        )
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            imports:
              - .components.widgets.Button
              - .components.widgets.*
            ---
            # Index
            """.trimIndent()
        )

        myFixture.renameElement(JavaPsiFacade.getInstance(project).findPackage("$TEST_GROUP.components.widgets")!!, "site")

        myFixture.checkResult(
            """
            ---
            imports:
              - .components.site.Button
              - .components.site.*
            ---
            # Index
            """.trimIndent()
        )
    }
}
