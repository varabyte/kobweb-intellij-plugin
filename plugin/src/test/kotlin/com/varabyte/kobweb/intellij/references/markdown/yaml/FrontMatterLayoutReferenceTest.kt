@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.references.markdown.yaml

import com.intellij.codeInsight.navigation.actions.GotoDeclarationAction
import com.intellij.psi.util.PsiTreeUtil
import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*
import org.intellij.lang.annotations.Language
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNamedFunction

class FrontMatterLayoutReferenceTest : KobwebApplicationTestCase() {
    private fun addLayout(pkg: String, name: String): KtFile {
        @Language("kotlin")
        val code = """
            package $pkg

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.layout.Layout

            @Layout
            @Composable
            fun $name(content: @Composable () -> Unit) {
                content()
            }
        """.trimIndent()

        return myFixture.addFileToProject("$name.kt", code) as KtFile
    }

    /**
     * Returns the names of the functions that Ctrl/Cmd+clicking at the caret navigates to.
     */
    private fun navigationTargetsAtCaret(): List<String?> {
        return GotoDeclarationAction.findAllTargetElements(project, myFixture.editor, myFixture.caretOffset)
            .map { target -> (target as? KtNamedFunction)?.name }
    }

    fun testCompletingLayoutNameInsertsRelativePath() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders),
    ) {
        addLayout("$TEST_GROUP.components.layouts", "PageLayout")
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            layout: PageLa<caret>
            ---
            # Index
            """.trimIndent()
        )

        myFixture.completeBasic()

        myFixture.checkResult(
            """
            ---
            layout: .components.layouts.PageLayout<caret>
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testCompletingPartiallyTypedPathReplacesWholePath() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders),
    ) {
        addLayout("$TEST_GROUP.components.layouts", "PageLayout")
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            layout: .components.layouts.PageLa<caret>
            ---
            # Index
            """.trimIndent()
        )

        myFixture.completeBasic()

        myFixture.checkResult(
            """
            ---
            layout: .components.layouts.PageLayout<caret>
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testCompletionListsAllLayouts() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addLayout("$TEST_GROUP.components.layouts", "PageLayout")
        addLayout("$TEST_GROUP.components.layouts", "BlogLayout")
        addLayout("org.other.layouts", "OtherLayout")
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            layout: <caret>
            ---
            # Index
            """.trimIndent()
        )

        myFixture.completeBasic()

        assertThat(myFixture.lookupElementStrings!!).containsExactly(
            ".components.layouts.PageLayout",
            ".components.layouts.BlogLayout",
            "org.other.layouts.OtherLayout",
        )
    }

    fun testNoCompletionForOtherKeys() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addLayout("$TEST_GROUP.components.layouts", "PageLayout")
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            author: PageLa<caret>
            ---
            # Index
            """.trimIndent()
        )

        myFixture.completeBasic()

        assertThat(myFixture.lookupElementStrings.orEmpty()).isEmpty()
    }

    fun testNoCompletionOutsideMarkdownFolders() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addLayout("$TEST_GROUP.components.layouts", "PageLayout")
        myFixture.addAndOpenResource(
            "other/Index.md",
            """
            ---
            layout: PageLa<caret>
            ---
            # Index
            """.trimIndent()
        )

        myFixture.completeBasic()

        assertThat(myFixture.lookupElementStrings.orEmpty()).isEmpty()
    }

    fun testUnquotedPathLeadsToLayout() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addLayout("$TEST_GROUP.components.layouts", "PageLayout")
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            layout: .compo<caret>nents.layouts.PageLayout
            ---
            # Index
            """.trimIndent()
        )

        assertThat(navigationTargetsAtCaret()).containsExactly("PageLayout")
    }

    fun testQuotedPathLeadsToLayout() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addLayout("$TEST_GROUP.components.layouts", "PageLayout")
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            layout: ".components.layouts.Page<caret>Layout"
            ---
            # Index
            """.trimIndent()
        )

        assertThat(navigationTargetsAtCaret()).containsExactly("PageLayout")
    }

    fun testRenamingLayoutUpdatesPath() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        val layoutFile = addLayout("$TEST_GROUP.components.layouts", "PageLayout")
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            layout: .components.layouts.PageLayout
            ---
            # Index
            """.trimIndent()
        )

        myFixture.renameElement(PsiTreeUtil.findChildOfType(layoutFile, KtNamedFunction::class.java)!!, "SiteLayout")

        myFixture.checkResult(
            """
            ---
            layout: .components.layouts.SiteLayout
            ---
            # Index
            """.trimIndent()
        )
    }
}
