@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.inspections.markdown.yaml

import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase

class RedundantFrontMatterRouteOverrideInspectionTest : KobwebApplicationTestCase() {
    private fun runHighlightingTest(test: () -> Unit) =
        runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
            myFixture.enableInspections(RedundantFrontMatterRouteOverrideInspection())
            test()
            myFixture.checkHighlighting()
        }

    private fun runQuickFixTest(before: String, fixName: String, after: String) =
        runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
            myFixture.enableInspections(RedundantFrontMatterRouteOverrideInspection())
            myFixture.addAndOpenResource("markdown/blog/Post.md", before)
            myFixture.launchAction(myFixture.findSingleIntention(fixName))
            myFixture.checkResult(after)
        }

    fun testRelativeOverrideMatchingDefaultRouteIsRedundant() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/blog/Post.md",
            """
            ---
            <weak_warning descr="Kobweb would generate the same route (\"/blog/post\") without this override, so it's redundant.">routeOverride: post</weak_warning>
            ---
            # Post
            """.trimIndent()
        )
    }

    fun testAbsoluteOverrideMatchingDefaultRouteIsRedundant() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/blog/Post.md",
            """
            ---
            <weak_warning descr="Kobweb would generate the same route (\"/blog/post\") without this override, so it's redundant.">routeOverride: /blog/post</weak_warning>
            ---
            # Post
            """.trimIndent()
        )
    }

    fun testBlankOverrideIsRedundant() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/blog/Post.md",
            """
            ---
            <weak_warning descr="Kobweb would generate the same route (\"/blog/post\") without this override, so it's redundant.">routeOverride: ""</weak_warning>
            ---
            # Post
            """.trimIndent()
        )
    }

    fun testDynamicSegmentNamedAfterFileCanBeInferred() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/blog/Post.md",
            """
            ---
            routeOverride: <weak_warning descr="Can be simplified to \"{}\", which Kobweb expands to the same route.">"{post}"</weak_warning>
            ---
            # Post
            """.trimIndent()
        )
    }

    fun testOverridesThatChangeTheRouteAreFine() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/blog/Post.md",
            """
            ---
            routeOverride: /articles/post
            ---
            # Post
            """.trimIndent()
        )
        myFixture.addAndOpenResource(
            "markdown/blog/Entry.md",
            """
            ---
            routeOverride: "{id}"
            ---
            # Entry
            """.trimIndent()
        )
    }

    fun testFolderNamesAreUsedAsWritten() = runHighlightingTest {
        // Unlike Kotlin packages, Markdown folder names aren't converted to kebab-case in routes
        myFixture.addAndOpenResource(
            "markdown/OurTeam/Post.md",
            """
            ---
            routeOverride: /our-team/post
            ---
            # Post
            """.trimIndent()
        )
        myFixture.addAndOpenResource(
            "markdown/OurTeam/Entry.md",
            """
            ---
            <weak_warning descr="Kobweb would generate the same route (\"/OurTeam/entry\") without this override, so it's redundant.">routeOverride: /OurTeam/entry</weak_warning>
            ---
            # Entry
            """.trimIndent()
        )
    }

    fun testInvalidOverridesAreIgnored() = runHighlightingTest {
        // They're reported by InvalidFrontMatterRouteOverrideInspection instead
        myFixture.addAndOpenResource(
            "markdown/blog/Post.md",
            """
            ---
            routeOverride: "{}/post"
            ---
            # Post
            """.trimIndent()
        )
    }

    fun testRedundantOverrideCanBeRemoved() = runQuickFixTest(
        before = """
            ---
            title: Post
            route<caret>Override: post
            author: Jane
            ---
            # Post
            """.trimIndent(),
        fixName = "Remove redundant `routeOverride`",
        after = """
            ---
            title: Post
            author: Jane
            ---
            # Post
            """.trimIndent(),
    )

    fun testOverrideCanBeShortened() = runQuickFixTest(
        before = """
            ---
            routeOverride: "{po<caret>st}"
            ---
            # Post
            """.trimIndent(),
        fixName = "Replace with \"{}\"",
        after = """
            ---
            routeOverride: "{}"
            ---
            # Post
            """.trimIndent(),
    )
}
