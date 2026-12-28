@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.inlay.markdown

import com.intellij.testFramework.EditorTestUtil
import com.varabyte.kobweb.intellij.inlay.KobwebInlayHintsTestBase
import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*

class MarkdownPageRouteInlayHintsProviderTest : KobwebInlayHintsTestBase() {
    override fun produceInlayProvider() = MarkdownPageRouteInlayHintsProvider()

    /** Checks the hints in a Markdown file, and then runs [extraChecks] with that file still open in the editor. */
    private fun runMarkdownTest(filePath: String, text: String, extraChecks: () -> Unit = {}) {
        runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
            doTest(text, filePath = filePath)
            extraChecks()
        }
    }

    fun testPageShowsRouteFromFolderAndFileName() = runMarkdownTest(
        "resources/markdown/blog/MyPost.md",
        """
        /*<# block [/blog/my-post] #>*/
        # My Post

        Hello!
        """.trimIndent()
    )

    fun testPageShowsRouteWithOverride() = runMarkdownTest(
        "resources/markdown/blog/MyPost.md",
        """
        /*<# block [/blog/first-post] #>*/
        ---
        routeOverride: first-post
        ---

        # My Post
        """.trimIndent()
    )

    fun testHintIsVisibleWhenFrontMatterIsCollapsed() = runMarkdownTest(
        "resources/markdown/About.md",
        """
        /*<# block [/about-us] #>*/
        ---
        routeOverride: /about-us
        ---

        # About
        """.trimIndent()
    ) {
        val editor = myFixture.editor
        EditorTestUtil.buildInitialFoldingsInBackground(editor)
        val frontMatterRegion = editor.foldingModel.allFoldRegions.single()
        editor.foldingModel.runBatchFoldingOperation { frontMatterRegion.isExpanded = false }
        // This is what would hide a hint at the end of the first line
        assertThat(editor.foldingModel.isOffsetCollapsed(editor.document.getLineEndOffset(0))).isTrue()

        val hint = editor.inlayModel.getBlockElementsInRange(0, 0).single()
        // IntelliJ returns no bounds for hints that are hidden inside a collapsed region
        assertThat(hint.bounds).isNotNull()
    }

    fun testNoHintForMarkdownFilesThatAreNotPages() = runMarkdownTest(
        "resources/notes/Ideas.md",
        "# Ideas"
    )

    fun testNoHintWithoutKobwebsMarkdownPlugin() = runProjectTest(markdown = null) {
        doTest("# About", filePath = "resources/markdown/About.md")
    }
}
