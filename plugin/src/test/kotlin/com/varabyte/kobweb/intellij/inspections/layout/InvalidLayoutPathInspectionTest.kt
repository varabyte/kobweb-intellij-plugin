package com.varabyte.kobweb.intellij.inspections.layout

import com.intellij.codeInspection.ProblemDescriptor
import com.intellij.modcommand.ActionContext
import com.intellij.modcommand.ModChooseAction
import com.varabyte.kobweb.intellij.inspections.KobwebInspectionTestBase
import com.varabyte.kobweb.intellij.quickfixes.layout.ChooseLayoutQuickFix
import com.varabyte.kobweb.intellij.quickfixes.layout.RemoveLayoutQuickFix
import com.varabyte.kobweb.intellij.quickfixes.layout.ReplaceWithNoLayoutQuickFix
import com.varabyte.kobweb.intellij.test.util.choicesByName
import com.varabyte.kobweb.intellij.test.util.performAndExecute
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*

class InvalidLayoutPathInspectionTest : KobwebInspectionTestBase() {
    override fun produceInspection() = InvalidLayoutPathInspection()

    override fun onProjectCreated() {
        super.onProjectCreated()

        myFixture.addFileToProject(
            "PageLayout.kt",
            // language=kotlin
            """
            package $TEST_GROUP.components.layouts

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.layout.Layout

            @Layout
            @Composable
            fun PageLayout(content: @Composable () -> Unit) {
                content()
            }

            @Layout
            @Composable
            fun BlogLayout(content: @Composable () -> Unit) {
                content()
            }

            @Composable
            fun NotALayout(content: @Composable () -> Unit) {
                content()
            }
            """.trimIndent()
        )
    }

    fun testValidPathsAreNotFlagged() = runProjectTest {
        doTest(
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout

            @Page
            @Layout(".components.layouts.PageLayout")
            @Composable
            fun Index() {
            }

            @Page
            @Layout("$TEST_GROUP.components.layouts.PageLayout")
            @Composable
            fun About() {
            }
            """.trimIndent()
        )
    }

    fun testPathToMissingLayoutIsFlagged() = runProjectTest {
        doTest(
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout

            @Page
            @Layout("<error descr="No layout method found at `.components.layouts.MissingLayout`.">.components.layouts.MissingLayout</error>")
            @Composable
            fun Index() {
            }
            """.trimIndent()
        )
    }

    fun testRelativePathsAreNotFlaggedWhenGroupIsUnknown() = runProjectTest(group = null) {
        // e.g. IntelliJ restored a Kobweb model saved by an older version of the plugin, which didn't record the group
        doTest(
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout

            @Page
            @Layout(".components.layouts.PageLayout")
            @Composable
            fun Index() {
            }

            @Page
            @Layout("<error>$TEST_GROUP.components.layouts.MissingLayout</error>")
            @Composable
            fun About() {
            }
            """.trimIndent()
        )
    }

    fun testPathToFunctionThatIsNotALayoutIsFlagged() = runProjectTest {
        doTest(
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout

            @Page
            @Layout("<error>.components.layouts.NotALayout</error>")
            @Composable
            fun Index() {
            }
            """.trimIndent()
        )
    }

    fun testPathInDefaultLayoutIsChecked() = runProjectTest {
        doTest(
            """
            @file:Layout("<error>.components.layouts.MissingLayout</error>")

            package $TEST_GROUP.pages

            import com.varabyte.kobweb.core.layout.Layout
            """.trimIndent()
        )
    }

    fun testDefaultLayoutWithoutPathIsFlagged() = runProjectTest {
        doTest(
            """
            <error descr="A `@file:Layout` annotation must specify the path of a layout.">@file:Layout</error>

            package $TEST_GROUP.pages

            import com.varabyte.kobweb.core.layout.Layout
            """.trimIndent()
        )

        doTest(
            """
            <error>@file:Layout("")</error>

            package $TEST_GROUP.pages

            import com.varabyte.kobweb.core.layout.Layout
            """.trimIndent()
        )
    }

    fun testPageWithoutPathIsFlagged() = runProjectTest {
        doTest(
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout

            @Page
            <error descr="A `@Layout` annotation on a page must specify the path of a layout. (To opt a page out of a default layout, use `@NoLayout` instead.)">@Layout</error>
            @Composable
            fun Index() {
            }

            @Page
            <error>@Layout("")</error>
            @Composable
            fun About() {
            }
            """.trimIndent()
        )
    }

    fun testLayoutWithoutPathIsNotFlagged() = runProjectTest {
        doTest(
            """
            package $TEST_GROUP.components.layouts

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.layout.Layout

            @Layout
            @Composable
            fun DocsLayout(content: @Composable () -> Unit) {
                content()
            }

            @Layout("")
            @Composable
            fun DocsArticleLayout(content: @Composable () -> Unit) {
                content()
            }
            """.trimIndent()
        )
    }

    /**
     * Run [ChooseLayoutQuickFix], checking the layouts it offers and choosing one of them.
     *
     * Note: Normally, the user would choose from a popup, but tests can't show one, so we choose directly.
     */
    private fun ChooseLayoutQuickFix.chooseLayout(
        problem: ProblemDescriptor,
        expectedChoices: List<String>,
        choice: String,
    ) {
        val context = ActionContext.from(myFixture.editor, myFixture.file)
        val chooser = perform(project, problem) as ModChooseAction
        val choices = chooser.choicesByName(context)

        assertThat(choices.keys).containsExactly(expectedChoices).inOrder()
        choices.getValue(choice).performAndExecute(context)
    }

    fun testMisspelledPathCanBeFixedByChoosingClosestLayout() = runProjectTest {
        doTest(
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout

            @Page
            @Layout("<error>.components.layouts.PageLayot</error>")
            @Composable
            fun Index() {
            }
            """.trimIndent(),
            thenFixWith<ChooseLayoutQuickFix>({ problem ->
                // The closest match is listed first
                chooseLayout(
                    problem,
                    expectedChoices = listOf(".components.layouts.PageLayout", ".components.layouts.BlogLayout"),
                    choice = ".components.layouts.PageLayout",
                )
            },
                """
                package $TEST_GROUP.pages

                import androidx.compose.runtime.Composable
                import com.varabyte.kobweb.core.Page
                import com.varabyte.kobweb.core.layout.Layout

                @Page
                @Layout(".components.layouts.PageLayout")
                @Composable
                fun Index() {
                }
                """.trimIndent()
            )
        )
    }

    fun testPageWithoutPathCanBeFixedByChoosingLayout() = runProjectTest {
        doTest(
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout

            @Page
            <error>@Layout</error>
            @Composable
            fun Index() {
            }
            """.trimIndent(),
            thenFixWith<ChooseLayoutQuickFix>({ problem ->
                // With no path to compare against, layouts are listed alphabetically
                chooseLayout(
                    problem,
                    expectedChoices = listOf(".components.layouts.BlogLayout", ".components.layouts.PageLayout"),
                    choice = ".components.layouts.PageLayout",
                )
            },
                """
                package $TEST_GROUP.pages

                import androidx.compose.runtime.Composable
                import com.varabyte.kobweb.core.Page
                import com.varabyte.kobweb.core.layout.Layout

                @Page
                @Layout(".components.layouts.PageLayout")
                @Composable
                fun Index() {
                }
                """.trimIndent()
            )
        )
    }

    fun testPageWithEmptyPathCanBeFixedByChoosingLayout() = runProjectTest {
        doTest(
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout

            @Page
            <error>@Layout("")</error>
            @Composable
            fun Index() {
            }
            """.trimIndent(),
            thenFixWith<ChooseLayoutQuickFix>({ problem ->
                chooseLayout(
                    problem,
                    expectedChoices = listOf(".components.layouts.BlogLayout", ".components.layouts.PageLayout"),
                    choice = ".components.layouts.PageLayout",
                )
            },
                """
                package $TEST_GROUP.pages

                import androidx.compose.runtime.Composable
                import com.varabyte.kobweb.core.Page
                import com.varabyte.kobweb.core.layout.Layout

                @Page
                @Layout(".components.layouts.PageLayout")
                @Composable
                fun Index() {
                }
                """.trimIndent()
            )
        )
    }

    fun testDefaultLayoutWithoutPathCanBeFixedByChoosingLayout() = runProjectTest {
        doTest(
            """
            <error>@file:Layout</error>

            package $TEST_GROUP.pages

            import com.varabyte.kobweb.core.layout.Layout
            """.trimIndent(),
            thenFixWith<ChooseLayoutQuickFix>({ problem ->
                chooseLayout(
                    problem,
                    expectedChoices = listOf(".components.layouts.BlogLayout", ".components.layouts.PageLayout"),
                    choice = ".components.layouts.PageLayout",
                )
            },
                """
                @file:Layout(".components.layouts.PageLayout")

                package $TEST_GROUP.pages

                import com.varabyte.kobweb.core.layout.Layout
                """.trimIndent()
            )
        )
    }

    fun testPageWithoutPathCanBeFixedWithNoLayout() = runProjectTest {
        doTest(
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout

            @Page
            <error>@Layout("")</error>
            @Composable
            fun Index() {
            }
            """.trimIndent(),
            thenFixWith<ReplaceWithNoLayoutQuickFix>(
                """
                package $TEST_GROUP.pages

                import androidx.compose.runtime.Composable
                import com.varabyte.kobweb.core.Page
                import com.varabyte.kobweb.core.layout.NoLayout

                @Page
                @NoLayout
                @Composable
                fun Index() {
                }
                """.trimIndent()
            )
        )
    }

    fun testPageWithoutPathAndNoLayoutCanBeFixedByRemovingLayout() = runProjectTest {
        doTest(
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout
            import com.varabyte.kobweb.core.layout.NoLayout

            @Page
            <error>@Layout("")</error>
            @NoLayout
            @Composable
            fun Index() {
            }
            """.trimIndent(),
            thenFixWith<RemoveLayoutQuickFix>(
                """
                package $TEST_GROUP.pages

                import androidx.compose.runtime.Composable
                import com.varabyte.kobweb.core.Page
                import com.varabyte.kobweb.core.layout.NoLayout

                @Page
                @NoLayout
                @Composable
                fun Index() {
                }
                """.trimIndent()
            )
        )
    }

    fun testPageWithoutPathAndNoLayoutIsNotOfferedNoLayout() = runProjectTest {
        doTest(
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout
            import com.varabyte.kobweb.core.layout.NoLayout

            @Page
            <error>@Layout("")</error>
            @NoLayout
            @Composable
            fun Index() {
            }
            """.trimIndent()
        )

        // Replacing `@Layout` with `@NoLayout` would leave the page with two of them, so removing it is offered instead
        val quickFixNames = myFixture.getAllQuickFixes().map { it.text }
        assertThat(quickFixNames).contains("Remove `@Layout`")
        assertThat(quickFixNames).doesNotContain("Replace with `@NoLayout`")
    }
}
