@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.completion.markdown.yaml

import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase
import com.varabyte.kobweb.intellij.util.kobweb.markdown.FrontMatterKey
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*

class FrontMatterKeyCompletionTest : KobwebApplicationTestCase() {
    companion object {
        private val LEGACY_KEYS: List<String>
        private val SUGGESTED_KEYS: List<String>
        init {
            val (legacyKeys, suggestedKeys) = FrontMatterKey.entries.partition { it.isLegacy }
            LEGACY_KEYS = legacyKeys.map { it.text }
            SUGGESTED_KEYS = suggestedKeys.map { it.text }

            assertThat(LEGACY_KEYS).isNotEmpty()
            assertThat(SUGGESTED_KEYS).isNotEmpty()
        }
    }

    /**
     * Opens [text] (with a `<caret>`) as a Markdown file at [relativePath] in the resources, runs basic completion, and
     * returns the suggestions, or null if a single suggestion was inserted right away.
     */
    private fun complete(relativePath: String, text: String): List<String>? {
        myFixture.addAndOpenResource(relativePath, text)
        return myFixture.completeBasic()?.map { it.lookupString }
    }

    fun testKnownKeysAreSuggested() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        val suggestions = complete(
            "markdown/Index.md",
            """
            ---
            <caret>
            ---
            # Index
            """.trimIndent()
        )

        assertThat(suggestions!!).containsExactly(SUGGESTED_KEYS)
    }

    fun testLegacyKeysAreNotSuggested() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        val suggestions = complete(
            "markdown/Index.md",
            """
            ---
            <caret>
            ---
            # Index
            """.trimIndent()
        )

        assertThat(suggestions!!).containsNoneIn(LEGACY_KEYS)
    }

    fun testKeysAlreadySetAreNotSuggested() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        val suggestions = complete(
            "markdown/Index.md",
            """
            ---
            layout: .components.layouts.BlogLayout
            <caret>
            imports:
              - .components.widgets.*
            ---
            # Index
            """.trimIndent()
        )

        val existingKeys = setOf("layout", "imports")
        val remainingKeys = SUGGESTED_KEYS - existingKeys

        assertThat(suggestions!!).containsAllIn(remainingKeys)
        assertThat(suggestions).containsNoneIn(existingKeys)
    }

    fun testSingleMatchIsInsertedWithColon() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        assertThat(
            complete(
                "markdown/Index.md",
                """
                ---
                title: Hello
                rou<caret>
                ---
                """.trimIndent()
            )
        ).isNull()

        myFixture.checkResult(
            """
            ---
            title: Hello
            routeOverride: <caret>
            ---
            """.trimIndent()
        )
    }

    fun testExistingColonIsKept() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        assertThat(
            complete(
                "markdown/Index.md",
                """
                ---
                rou<caret>: /hello
                ---
                """.trimIndent()
            )
        ).isNull()

        myFixture.checkResult(
            """
            ---
            routeOverride<caret>: /hello
            ---
            """.trimIndent()
        )
    }

    fun testNestedKeysAreNotSuggested() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        val suggestions = complete(
            "markdown/Index.md",
            """
            ---
            author:
              name: Jane
              <caret>
            ---
            """.trimIndent()
        )

        assertThat(suggestions.orEmpty()).containsNoneIn(SUGGESTED_KEYS)
    }

    fun testValuesAreNotSuggested() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        val suggestions = complete(
            "markdown/Index.md",
            """
            ---
            title: <caret>
            ---
            """.trimIndent()
        )

        assertThat(suggestions.orEmpty()).containsNoneIn(SUGGESTED_KEYS)
    }

    fun testYamlCodeFencesAreNotCompleted() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        val suggestions = complete(
            "markdown/Index.md",
            """
            # Index

            ```yaml
            <caret>
            ```
            """.trimIndent()
        )

        assertThat(suggestions.orEmpty()).containsNoneIn(SUGGESTED_KEYS)
    }

    fun testFilesOutsideMarkdownFoldersAreNotCompleted() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders),
    ) {
        val suggestions = complete(
            "other/Index.md",
            """
            ---
            <caret>
            ---
            """.trimIndent()
        )

        // The Markdown plugin's own front matter schema suggests "layout" here
        assertThat(suggestions.orEmpty()).containsNoneIn("funName", "imports", "routeOverride")
    }
}
