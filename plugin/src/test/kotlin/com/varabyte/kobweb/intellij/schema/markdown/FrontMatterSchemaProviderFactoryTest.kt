@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.schema.markdown

import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*

class FrontMatterSchemaProviderFactoryTest : KobwebApplicationTestCase() {
    fun testGenericFrontMatterKeysAreNotSuggestedInKobwebMarkdown() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders)
    ) {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            <caret>
            ---
            """.trimIndent()
        )

        assertThat(myFixture.completeBasic().orEmpty().map { it.lookupString }).doesNotContain("permalink")
    }

    fun testGenericFrontMatterKeysAreSuggestedInOtherMarkdown() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders)
    ) {
        myFixture.addAndOpenResource(
            "other/Index.md",
            """
            ---
            <caret>
            ---
            """.trimIndent()
        )

        assertThat(myFixture.completeBasic().orEmpty().map { it.lookupString }).contains("permalink")
    }
}
