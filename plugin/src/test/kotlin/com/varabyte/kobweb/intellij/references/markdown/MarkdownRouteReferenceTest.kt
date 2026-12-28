@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.references.markdown

import com.intellij.openapi.actionSystem.IdeActions
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.refactoring.move.moveFilesOrDirectories.MoveFilesOrDirectoriesProcessor
import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*

class MarkdownRouteReferenceTest : KobwebApplicationTestCase() {
    private fun runMarkdownTest(test: () -> Unit) =
        runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) { test() }

    // Ctrl+Clicks the caret, then returns the name of the file that's open afterwards. This runs the real action, as
    // the Markdown plugin's own (unresolved) file references share the link with ours, and lower-level APIs that only
    // look at the first reference IntelliJ picks would miss ours.
    private fun navigateFromCaret(): String {
        myFixture.performEditorAction(IdeActions.ACTION_GOTO_DECLARATION)
        return FileEditorManager.getInstance(project).selectedFiles.single().name
    }

    fun testLinkLeadsToMarkdownPage() = runMarkdownTest {
        myFixture.addResource("markdown/About.md", "# About")
        myFixture.addAndOpenResource("markdown/Index.md", "[About](/ab<caret>out)")

        assertThat(navigateFromCaret()).isEqualTo("About.md")
    }

    fun testLinkLeadsToKotlinPage() = runMarkdownTest {
        myFixture.addFileToProject(
            "pages/Contact.kt",
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            @Page
            @Composable
            fun ContactPage() {
            }
            """.trimIndent()
        )
        myFixture.addAndOpenResource("markdown/Index.md", "[Contact](/con<caret>tact?ref=index#form)")

        assertThat(navigateFromCaret()).isEqualTo("Contact.kt")
    }

    fun testLinkLeadsToPublicFile() = runMarkdownTest {
        // A text file rather than a PDF, as the test editor can't open binary files
        myFixture.addResource("public/docs/license.txt", "MIT")
        myFixture.addAndOpenResource("markdown/About.md", "[License](/docs/lic<caret>ense.txt)")

        assertThat(navigateFromCaret()).isEqualTo("license.txt")
    }

    fun testImageLeadsToPublicFile() = runMarkdownTest {
        // An SVG rather than a PNG, as the test editor can't open binary files
        myFixture.addResource("public/images/logo.svg", "<svg/>")
        myFixture.addAndOpenResource("markdown/About.md", "![Logo](/images/lo<caret>go.svg)")

        assertThat(navigateFromCaret()).isEqualTo("logo.svg")
    }

    fun testLinkLeadsToPageOverPublicFolderWithSameRoute() = runMarkdownTest {
        myFixture.addResource("markdown/Docs.md", "# Docs")
        myFixture.addResource("public/docs/diagram.svg", "<svg/>")
        myFixture.addAndOpenResource("markdown/Index.md", "[Docs](/do<caret>cs)")

        assertThat(navigateFromCaret()).isEqualTo("Docs.md")
    }

    fun testImageLeadsToPublicFileOverPageWithSameRoute() = runMarkdownTest {
        myFixture.addResource("markdown/Logo.md", "# Logo")
        myFixture.addResource("public/logo", "")
        myFixture.addAndOpenResource("markdown/Index.md", "![Logo](/lo<caret>go)")

        assertThat(navigateFromCaret()).isEqualTo("logo")
    }

    fun testLinksOutsideOfMarkdownFoldersHaveNoRouteReferences() = runMarkdownTest {
        myFixture.addResource("markdown/About.md", "# About")
        myFixture.addAndOpenResource("notes/Ideas.md", "[About](/ab<caret>out)")

        assertThat(navigateFromCaret()).isEqualTo("Ideas.md")
    }

    fun testRenamingAndMovingPublicFileUpdatesLinks() = runMarkdownTest {
        val logo = myFixture.addResource("public/images/logo.png", "")
        val iconsFolder = myFixture.psiManager.findDirectory(myFixture.findOrCreateResourceDir("public/icons"))!!
        val about = myFixture.addResource("markdown/About.md", "![Logo](/images/logo.png)")

        myFixture.renameElement(logo, "brand.png")
        // Moved directly, as `myFixture.moveFile` would try to open the image in an editor
        MoveFilesOrDirectoriesProcessor(project, arrayOf(logo), iconsFolder, false, false, null, null).run()

        assertThat(about.text).isEqualTo("![Logo](/icons/brand.png)")
    }

    fun testMovingPublicFolderUpdatesLinks() = runMarkdownTest {
        myFixture.addResource("public/docs/diagram.png", "")
        val docsFolder = myFixture.psiManager.findDirectory(myFixture.findOrCreateResourceDir("public/docs"))!!
        val archiveFolder = myFixture.psiManager.findDirectory(myFixture.findOrCreateResourceDir("public/archive"))!!
        val about = myFixture.addResource("markdown/About.md", "[Docs](/docs)")

        MoveFilesOrDirectoriesProcessor(project, arrayOf(docsFolder), archiveFolder, false, false, null, null).run()

        assertThat(about.text).isEqualTo("[Docs](/archive/docs)")
    }

    fun testRenamingPublicFolderLeavesLinksToPageWithSameRouteAlone() = runMarkdownTest {
        myFixture.addResource("markdown/Docs.md", "# Docs")
        myFixture.addResource("public/docs/diagram.png", "")
        val docsFolder = myFixture.psiManager.findDirectory(myFixture.findOrCreateResourceDir("public/docs"))!!
        val index = myFixture.addResource("markdown/Index.md", "[Docs](/docs)")

        myFixture.renameElement(docsFolder, "guides")

        assertThat(index.text).isEqualTo("[Docs](/docs)")
    }
}
