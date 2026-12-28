@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.inspections.markdown.yaml

import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase

class InvalidFrontMatterRouteOverrideInspectionTest : KobwebApplicationTestCase() {
    private fun runHighlightingTest(test: () -> Unit) =
        runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
            myFixture.enableInspections(InvalidFrontMatterRouteOverrideInspection())
            test()
            myFixture.checkHighlighting()
        }

    private fun runQuickFixTest(before: String, fixName: String, after: String) =
        runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
            myFixture.enableInspections(InvalidFrontMatterRouteOverrideInspection())
            myFixture.addAndOpenResource("markdown/users/Posts.md", before)
            myFixture.launchAction(myFixture.findSingleIntention(fixName))
            myFixture.checkResult(after)
        }

    fun testValidRouteOverridesAreFine() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/users/Posts.md",
            """
            ---
            routeOverride: "{}"
            ---
            # Posts
            """.trimIndent()
        )
        myFixture.addAndOpenResource(
            "markdown/users/Profile.md",
            """
            ---
            routeOverride: /people/{user}/profile
            ---
            # Profile
            """.trimIndent()
        )
        myFixture.addAndOpenResource(
            "markdown/users/Settings.md",
            """
            ---
            routeOverride: ""
            ---
            # Settings
            """.trimIndent()
        )
    }

    fun testMisplacedInferredSegmentIsError() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/users/Posts.md",
            """
            ---
            routeOverride: "<error descr="Only the last segment can be an inferred dynamic segment (`{}`).">{}</error>/posts"
            ---
            # Posts
            """.trimIndent()
        )
    }

    fun testInvalidCharacterInUnquotedValueIsError() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/users/Posts.md",
            """
            ---
            routeOverride: /company/<error descr="`about us` contains characters which can't be part of a URL path as is: a space (`%20`). To include them in the URL, write their percent-encoded value instead.">about us</error>
            ---
            # Posts
            """.trimIndent()
        )
    }

    fun testValueWithEscapesIsHighlightedWhole() = runHighlightingTest {
        // The problem's range is within the unescaped value, so it can't be mapped back onto the text
        myFixture.addAndOpenResource(
            "markdown/users/Posts.md",
            """
            ---
            routeOverride: "<error descr="`about us` contains characters which can't be part of a URL path as is: a space (`%20`). To include them in the URL, write their percent-encoded value instead.">/company/about\x20us</error>"
            ---
            # Posts
            """.trimIndent()
        )
    }

    fun testRouteUnderApiIsError() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/users/Posts.md",
            """
            ---
            routeOverride: <error descr="This page's route (\"/api/posts\") starts with \"api\", which Kobweb reserves for API routes, so it will fail the build. Please choose another route.">/api/posts</error>
            ---
            # Posts
            """.trimIndent()
        )
    }

    fun testRepeatedDynamicNamesAreError() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/users/Posts.md",
            """
            ---
            routeOverride: <error descr="This page's route (\"/users/{id}/{id}\") uses the dynamic segment name(s) \"id\" more than once, so only one of the values can be read. Please rename one of them.">"{id}/{id}"</error>
            ---
            # Posts
            """.trimIndent()
        )
    }

    fun testFilesOutsideMarkdownFoldersAreIgnored() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "docs/Posts.md",
            """
            ---
            routeOverride: "{}/posts"
            ---
            # Posts
            """.trimIndent()
        )
    }

    fun testInvalidCharacterInUnquotedValueCanBePercentEncoded() = runQuickFixTest(
        before = """
            ---
            routeOverride: /company/about<caret> us
            ---
            # Posts
            """.trimIndent(),
        fixName = "Replace with \"/company/about%20us\"",
        after = """
            ---
            routeOverride: /company/about%20us
            ---
            # Posts
            """.trimIndent(),
    )

    fun testMalformedDynamicSegmentInQuotedValueCanBeFixed() = runQuickFixTest(
        before = """
            ---
            routeOverride: "{rest<caret>...}"
            ---
            # Posts
            """.trimIndent(),
        fixName = "Replace with \"{...rest}\"",
        after = """
            ---
            routeOverride: "{...rest}"
            ---
            # Posts
            """.trimIndent(),
    )
}
