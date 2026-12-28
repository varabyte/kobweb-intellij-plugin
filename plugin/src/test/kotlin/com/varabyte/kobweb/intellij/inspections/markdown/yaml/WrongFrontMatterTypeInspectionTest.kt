@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.inspections.markdown.yaml

import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase

class WrongFrontMatterTypeInspectionTest : KobwebApplicationTestCase() {
    private fun runInspectionTest(test: () -> Unit) = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        myFixture.enableInspections(WrongFrontMatterTypeInspection())
        test()
    }

    private fun runHighlightingTest(test: () -> Unit) = runInspectionTest {
        test()
        myFixture.checkHighlighting()
    }

    fun testValuesOfRightTypeAreValid() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            root: .components.layouts.BlogRoot
            layout: ".components.layouts.BlogLayout"
            funName:
            routeOverride: "{id}"
            imports: [".components.widgets.*"]
            tags: {kotlin: yes}
            author:
              name: Jane
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testStringKeysWithMapsOrListsAreErrors() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            routeOverride: <error descr="Front matter `routeOverride` must be a string, but YAML parsed it as a map. Wrap the value in quotes to keep it as text.">{id}</error>
            funName: <error descr="Front matter `funName` must be a string, but YAML parsed it as a list. Wrap the value in quotes to keep it as text.">[Index]</error>
            layout:
              <error descr="Front matter `layout` must be a string, but YAML parsed it as a list. Wrap the value in quotes to keep it as text.">- .components.layouts.BlogLayout</error>
            ---
            """.trimIndent()
        )
    }

    fun testImportsThatAreNotListAreErrors() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            imports: <error descr="Front matter `imports` must be a list of strings, but YAML parsed it as a string.">.components.widgets.*</error>
            ---
            """.trimIndent()
        )
    }

    fun testImportsItemsThatAreNotStringsAreErrors() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            imports:
              - .components.widgets.*
              - <error descr="Front matter `imports` must be a list of strings, but YAML parsed this item as a map.">{.components.layouts}</error>
              - <error descr="Front matter `imports` must be a list of strings, but YAML parsed this item as a list.">[.components.sections]</error>
            ---
            """.trimIndent()
        )
    }

    fun testEmptyImportsAreValid() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            imports:
            ---
            """.trimIndent()
        )
    }

    fun testFilesOutsideMarkdownFoldersAreLeftAlone() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "notes/Ideas.md",
            """
            ---
            routeOverride: {id}
            ---
            """.trimIndent()
        )
    }

    fun testYamlCodeFencesAreLeftAlone() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            routeOverride: "{id}"
            ---
            # Index

            ```yaml
            routeOverride: {id}
            ```
            """.trimIndent()
        )
    }

    fun testWrapInQuotesQuickFix() = runInspectionTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            routeOverride: {<caret>}
            ---
            """.trimIndent()
        )

        myFixture.launchAction(myFixture.findSingleIntention("Wrap in quotes"))

        myFixture.checkResult(
            """
            ---
            routeOverride: "{}"
            ---
            """.trimIndent()
        )
    }

    fun testWrapInQuotesQuickFixOnImportsItem() = runInspectionTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            imports:
              - .components.widgets.*
              - {.components.<caret>layouts}
            ---
            """.trimIndent()
        )

        myFixture.launchAction(myFixture.findSingleIntention("Wrap in quotes"))

        myFixture.checkResult(
            """
            ---
            imports:
              - .components.widgets.*
              - "{.components.layouts}"
            ---
            """.trimIndent()
        )
    }

    fun testWrapInQuotesIsNotOfferedForMultiLineValues() = runInspectionTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            layout:
              - .components.<caret>layouts.BlogLayout
            ---
            """.trimIndent()
        )

        assertEmpty(myFixture.filterAvailableIntentions("Wrap in quotes"))
    }
}
