@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.inspections.markdown

import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase

class DisallowedMarkdownRouteDestinationInspectionTest : KobwebApplicationTestCase() {
    private fun runInspectionTest(test: () -> Unit) = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        myFixture.enableInspections(DisallowedMarkdownRouteDestinationInspection())
        test()
        myFixture.checkHighlighting()
    }

    fun testImagesThatLeadToPagesAreReported() = runInspectionTest {
        myFixture.addResource("markdown/About.md", "# About")
        myFixture.addResource("public/images/logo.png", "")
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ![Logo](/images/logo.png)
            ![About](<warning descr="This route leads to a page, which isn't allowed here.">/about</warning>)
            [About](/about)
            """.trimIndent()
        )
    }

    fun testImagesThatLeadToPublicFilesShadowedByPagesAreFine() = runInspectionTest {
        // The browser loads images from the server, which serves the file even though a page has the same route
        myFixture.addResource("markdown/Logo.md", "# Logo")
        myFixture.addResource("public/logo", "")
        myFixture.addAndOpenResource("markdown/Index.md", "![Logo](/logo)")
    }
}
