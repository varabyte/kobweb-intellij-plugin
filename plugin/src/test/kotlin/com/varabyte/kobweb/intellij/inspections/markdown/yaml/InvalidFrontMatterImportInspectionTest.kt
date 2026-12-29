@file:Suppress("FunctionName", "MayBeConstant")

package com.varabyte.kobweb.intellij.inspections.markdown.yaml

import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase

class InvalidFrontMatterImportInspectionTest : KobwebApplicationTestCase() {
    override fun onProjectCreated() {
        super.onProjectCreated()
        myFixture.addFileToProject(
            "Widgets.kt",
            // language=kotlin
            """
            package $TEST_GROUP.components.widgets

            import androidx.compose.runtime.Composable

            @Composable
            fun Button() {}

            @Composable
            private fun SecretButton() {}

            object Icons {
                val Home = "home"
            }
            """.trimIndent()
        )
    }

    private fun runHighlightingTest(group: String? = TEST_GROUP, test: () -> Unit) =
        runProjectTest(group = group, markdown = MarkdownBlock(defaultMarkdownFolders)) {
            myFixture.enableInspections(InvalidFrontMatterImportInspection())
            test()
            myFixture.checkHighlighting()
        }

    fun testValidImports() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            imports:
              - .components.widgets.Button
              - .components.widgets.*
              - .components.widgets.Button as Btn
              - .components.widgets.Icons.Home
              - "$TEST_GROUP.components.widgets.Button"
              - com.varabyte.kobweb.core.Page
              - com.varabyte.kobweb.core.*
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testFlowListImportsAreChecked() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            imports: [.components.widgets.Button, .components.widgets.<error descr="Unresolved reference `Missing`.">Missing</error>]
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testMissingDeclarationIsError() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            imports:
              - .components.widgets.<error descr="Unresolved reference `MissingButton`.">MissingButton</error> as Btn
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testOnlyFirstMissingNameIsError() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            imports:
              - .components.<error descr="Unresolved reference `missing`.">missing</error>.widgets.*
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testPrivateDeclarationIsError() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            imports:
              - .components.widgets.<error descr="Unresolved reference `SecretButton`.">SecretButton</error>
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testEmptyNameIsError() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            imports:
              - <error descr="`.components..Button` is not a valid import.">.components..Button</error>
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testNonImportKeysAreIgnored() = runHighlightingTest {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            tags:
              - .components.widgets.MissingButton
            ---
            # Index
            """.trimIndent()
        )
    }

    fun testRelativeImportIsIgnoredWithoutGroup() = runHighlightingTest(group = null) {
        myFixture.addAndOpenResource(
            "markdown/Index.md",
            """
            ---
            imports:
              - .components.widgets.MissingButton
            ---
            # Index
            """.trimIndent()
        )
    }
}
