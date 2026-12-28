@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.inspections.markdown

import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.model.MarkdownFolder
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase

class InvalidMarkdownLinkInspectionTest : KobwebApplicationTestCase() {
    // Tests are expected to add Markdown resources that link to each other, with inspection messages embedded in them
    // that should get surfaced by highlighting checks. Those checks will be run by this method.
    private fun runInspectionTest(markdownFolders: List<MarkdownFolder>, test: () -> Unit) =
        runProjectTest(markdown = MarkdownBlock(markdownFolders)) {
            myFixture.enableInspections(InvalidMarkdownLinkInspection())
            test()
            myFixture.checkHighlighting()
        }

    fun testLinksToPagesAreValid() = runInspectionTest(markdownFolders = defaultMarkdownFolders) {
        myFixture.addResource("markdown/About.md", "# About")
        myFixture.addResource("markdown/blog/Post.md", "# Post")
        myFixture.addAndOpenResource(
            "markdown/blog/Index.md",
            """
            [Post](Post.md)
            [Post](<Post.md>)
            [Post](Post.md#intro)
            [Post](/blog/Post.md?ref=index)
            [About](../About.md)
            [Missing](Missing.md)
            [Other site](https://example.com/Post.md)
            """.trimIndent()
        )
    }

    fun testLinkToMarkdownFileThatIsNotPageIsError() = runInspectionTest(
        markdownFolders = listOf(
            myFixture.findOrCreateMarkdownFolder("markdown", targetPackage = ".pages"),
            myFixture.findOrCreateMarkdownFolder("widgets", targetPackage = ".components"),
        )
    ) {
        myFixture.addResource("widgets/Card.md", "# Card")
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            [Card](<error descr="This Markdown file isn't a page (its package isn't under the pages package), so it has no route to link to, which will fail the build.">/Card.md</error>#top)
            [Card](<<error descr="This Markdown file isn't a page (its package isn't under the pages package), so it has no route to link to, which will fail the build.">Card.md</error>>)
            """.trimIndent()
        )
    }

    fun testLinkToPageWithDynamicRouteIsError() = runInspectionTest(markdownFolders = defaultMarkdownFolders) {
        myFixture.addResource(
            "markdown/users/Profile.md",
            """
            ---
            routeOverride: "{id}"
            ---
            """.trimIndent()
        )
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """[Profile](<error descr="This Markdown file's route (\"/users/{id}\") is dynamic, so there's no single URL to link to, which will fail the build.">users/Profile.md</error>)"""
        )
    }

    fun testLinkThatOnlyIntelliJResolvesIsWarning() = runInspectionTest(markdownFolders = defaultMarkdownFolders) {
        myFixture.addResource("markdown/blog/Post.md", "# Post")
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """[Post](<warning descr="Kobweb can't resolve this path.">/markdown/blog/Post.md</warning>#intro)"""
        )
    }

    fun testReplaceMarkdownLinkPathQuickFix() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        myFixture.enableInspections(InvalidMarkdownLinkInspection())
        myFixture.addResource("markdown/blog/Post.md", "# Post")
        myFixture.addAndOpenResource("markdown/Index.md", "[Post](/markdown/blog/Po<caret>st.md#intro)")

        myFixture.launchAction(myFixture.findSingleIntention("Replace with `/blog/Post.md`"))

        myFixture.checkResult("[Post](/blog/Post.md#intro)")
    }

    fun testReplaceMarkdownLinkPathIsNotOfferedIfKobwebWouldFindAnotherFile() = runInspectionTest(
        markdownFolders = listOf(
            myFixture.findOrCreateMarkdownFolder("markdown", targetPackage = ".pages"),
            myFixture.findOrCreateMarkdownFolder("articles", targetPackage = ".pages.articles"),
        )
    ) {
        myFixture.addResource("markdown/blog/Post.md", "# Post")
        myFixture.addResource("articles/blog/Post.md", "# Article")
        // "/blog/Post.md" would lead to markdown/blog/Post.md, as Kobweb searches the Markdown folders in order
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """[Article](<warning descr="Kobweb can't resolve this path.">/articles/blog/Po<caret>st.md</warning>)"""
        )

        assertEmpty(myFixture.filterAvailableIntentions("Replace with"))
    }

    fun testImagesAreLeftAlone() = runInspectionTest(
        markdownFolders = listOf(
            myFixture.findOrCreateMarkdownFolder("markdown", targetPackage = ".pages"),
            myFixture.findOrCreateMarkdownFolder("widgets", targetPackage = ".components"),
        )
    ) {
        myFixture.addResource("widgets/Card.md", "# Card")
        myFixture.addAndOpenResource("markdown/Index.md", "![Card](/Card.md)")
    }

    fun testLinksLeavingMarkdownFoldersAreLeftAlone() = runInspectionTest(markdownFolders = defaultMarkdownFolders) {
        myFixture.addResource("public/License.md", "# License")
        myFixture.addAndOpenResource("markdown/Index.md", "[License](../public/License.md)")
    }
}
