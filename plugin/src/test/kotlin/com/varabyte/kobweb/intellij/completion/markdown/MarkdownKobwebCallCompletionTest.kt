@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.completion.markdown

import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.model.MarkdownFeatures
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*

class MarkdownKobwebCallCompletionTest : KobwebApplicationTestCase() {
    private fun addWidgets() {
        myFixture.addFileToProject(
            "Widgets.kt",
            // language=kotlin
            """
            package $TEST_GROUP.components.widgets

            import androidx.compose.runtime.Composable

            @Composable
            fun Button() {}

            @Composable
            fun Button(label: String) {}

            @Composable
            fun Badge() {}
            """.trimIndent()
        )
    }

    fun testBlockCallListsMembers() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ .components.widgets.<caret> }}}")

        myFixture.completeBasic()

        assertThat(myFixture.lookupElementStrings!!).containsExactly("Badge", "Button")
    }

    fun testCompletingPackageSegment() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ .components.wid<caret> }}}")

        myFixture.completeBasic()

        myFixture.checkResult("{{{ .components.widgets<caret> }}}")
    }

    fun testCompletingAtEndOfMultilineCallLine() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            {{{ .components.widgets.<caret>

            Some *content*

            }}}
            """.trimIndent()
        )

        myFixture.completeBasic()

        assertThat(myFixture.lookupElementStrings!!).containsExactly("Badge", "Button")
    }

    fun testCompletingAfterShortName() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders, imports = listOf(".components.widgets.Icons")),
    ) {
        myFixture.addFileToProject(
            "Icons.kt",
            // language=kotlin
            """
            package $TEST_GROUP.components.widgets

            import androidx.compose.runtime.Composable

            object Icons {
                @Composable
                fun Home() {}
            }
            """.trimIndent()
        )
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ Icons.Ho<caret> }}}")

        myFixture.completeBasic()

        myFixture.checkResult("{{{ Icons.Home<caret> }}}")
    }

    fun testFirstSegmentListsExplicitImportsByName() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders, imports = listOf(".components.widgets.Badge")),
    ) {
        addWidgets()
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            imports:
              - .components.widgets.Button as Btn
            ---
            {{{ B<caret> }}}
            """.trimIndent()
        )

        myFixture.completeBasic()

        val lookupStrings = myFixture.lookupElementStrings!!
        assertThat(lookupStrings).containsAllIn("Badge", "Btn")
        assertThat(lookupStrings).doesNotContain("Button")
    }

    fun testFirstSegmentListsWildcardImportMembersWithoutSubpackages() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders, imports = listOf(".components.widgets.*")),
    ) {
        addWidgets()
        myFixture.addFileToProject(
            "Buttons.kt",
            // language=kotlin
            """
            package $TEST_GROUP.components.widgets.buttons

            import androidx.compose.runtime.Composable

            @Composable
            fun BigButton() {}
            """.trimIndent()
        )
        myFixture.addAndOpenResource("markdown/Index.md", $$"Press ${B<caret>} to continue.")

        myFixture.completeBasic()

        val lookupStrings = myFixture.lookupElementStrings!!
        assertThat(lookupStrings).containsAllIn("Badge", "Button")
        assertThat(lookupStrings).doesNotContain("buttons")
    }

    fun testFirstSegmentStillListsTopLevelPackages() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders, imports = listOf(".components.widgets.*")),
    ) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ co<caret> }}}")

        myFixture.completeBasic()

        myFixture.checkResult("{{{ com<caret> }}}")
    }

    fun testFirstSegmentDoesNotListUnimportedDeclarations() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders),
    ) {
        myFixture.addFileToProject(
            "Root.kt",
            // language=kotlin
            """
            import androidx.compose.runtime.Composable

            @Composable
            fun Banner() {}
            """.trimIndent()
        )
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ B<caret> }}}")

        myFixture.completeBasic()

        assertThat(myFixture.lookupElementStrings.orEmpty()).doesNotContain("Banner")
        // A single match would have been inserted right away, skipping the lookup list checked above
        myFixture.checkResult("{{{ B<caret> }}}")
    }

    fun testOnlyComposableFunctionsAreListed() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        myFixture.addFileToProject(
            "Widgets.kt",
            // language=kotlin
            """
            package $TEST_GROUP.components.widgets

            import androidx.compose.runtime.Composable

            @Composable
            fun Button() {}

            fun buttonLabel() = "Go"

            val buttonCount = 1

            object Icons
            """.trimIndent()
        )
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ .components.widgets.<caret> }}}")

        myFixture.completeBasic()

        assertThat(myFixture.lookupElementStrings!!).containsExactly("Button", "Icons")
    }

    fun testOnlyComposableFunctionsAreListedAsShortNames() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders, imports = listOf(".components.widgets.*", ".util.ButtonSize")),
    ) {
        myFixture.addFileToProject(
            "Widgets.kt",
            // language=kotlin
            """
            package $TEST_GROUP.components.widgets

            import androidx.compose.runtime.Composable

            @Composable
            fun Button() {}

            fun ButtonLabel() = "Go"
            """.trimIndent()
        )
        myFixture.addFileToProject(
            "Util.kt",
            // language=kotlin
            """
            package $TEST_GROUP.util

            fun ButtonSize() = 1
            """.trimIndent()
        )
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ Bu<caret> }}}")

        myFixture.completeBasic()

        // `Button` is the only match, so it's inserted right away
        myFixture.checkResult("{{{ Button<caret> }}}")
    }

    fun testRelativeFirstSegmentDoesNotListShortNames() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders, imports = listOf(".components.widgets.*")),
    ) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ .<caret> }}}")

        myFixture.completeBasic()

        val lookupStrings = myFixture.lookupElementStrings!!
        assertThat(lookupStrings).contains("components")
        assertThat(lookupStrings).doesNotContain("Button")
    }

    fun testEmptyBlockCallListsShortNamesAndTopLevelPackages() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders, imports = listOf(".components.widgets.*")),
    ) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ <caret> }}}")

        myFixture.completeBasic()

        assertThat(myFixture.lookupElementStrings!!).containsAllIn("Badge", "Button", "com")
    }

    fun testEmptyMultilineBlockCallListsShortNames() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders, imports = listOf(".components.widgets.*")),
    ) {
        addWidgets()
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            {{{ <caret>

            Some *content*

            }}}
            """.trimIndent()
        )

        myFixture.completeBasic()

        assertThat(myFixture.lookupElementStrings!!).containsAllIn("Badge", "Button")
    }

    fun testEmptyInlineCallListsShortNames() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders, imports = listOf(".components.widgets.*")),
    ) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", $$"Press ${<caret>} to continue.")

        myFixture.completeBasic()

        assertThat(myFixture.lookupElementStrings!!).containsAllIn("Badge", "Button")
    }

    fun testNoCompletionAfterBlockOpeningMidLine() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders, imports = listOf(".components.widgets.*")),
    ) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", "Some text {{{ <caret> }}}")

        myFixture.completeBasic()

        assertThat(myFixture.lookupElementStrings.orEmpty()).isEmpty()
    }

    fun testCompletingInlineCall() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", $$"Press ${.components.widgets.Bu<caret>} to continue.")

        myFixture.completeBasic()

        myFixture.checkResult($$"Press ${.components.widgets.Button<caret>} to continue.")
    }

    fun testCompletingSegmentBeforeArguments() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ .components.widgets.Ba<caret>(\"Hi\") }}}")

        myFixture.completeBasic()

        myFixture.checkResult("{{{ .components.widgets.Badge<caret>(\"Hi\") }}}")
    }

    fun testNoCompletionInCode() = runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", $$"Write `${.components.widgets.<caret>}` for a widget.")

        myFixture.completeBasic()

        assertThat(myFixture.lookupElementStrings.orEmpty()).isEmpty()
    }

    fun testNoCompletionWhenFeatureIsOff() = runProjectTest(
        markdown = MarkdownBlock(defaultMarkdownFolders, features = MarkdownFeatures(kobwebCall = false))
    ) {
        addWidgets()
        myFixture.addAndOpenResource("markdown/Index.md", "{{{ .components.widgets.<caret> }}}")

        myFixture.completeBasic()

        assertThat(myFixture.lookupElementStrings.orEmpty()).isEmpty()
    }
}
