package com.varabyte.kobweb.intellij.intentions.layout

import com.intellij.modcommand.ActionContext
import com.intellij.modcommand.ModChooseAction
import com.varabyte.kobweb.intellij.intentions.KobwebIntentionTestBase
import com.varabyte.kobweb.intellij.test.util.choicesByName
import com.varabyte.kobweb.intellij.test.util.performAndExecute
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*

class ChangeLayoutIntentionTest : KobwebIntentionTestBase() {
    override val intentionFamilyName = "Change layout…"

    private fun addPageLayout() {
        myFixture.addFileToProject(
            "Layouts.kt",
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
            """.trimIndent()
        )
    }

    private fun addPageAndBlogLayouts() {
        myFixture.addFileToProject(
            "Layouts.kt",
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
            """.trimIndent()
        )
    }

    fun testAvailableOnValidPath() = runProjectTest {
        addPageAndBlogLayouts()
        assertIntentionIsAvailable(
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout

            @Page
            @Layout(".components.layouts.Page<caret>Layout")
            @Composable
            fun Index() {
            }
            """.trimIndent()
        )
    }

    fun testNotAvailableOnInvalidPath() = runProjectTest {
        addPageAndBlogLayouts()
        // Invalid paths are handled by a quick fix instead
        assertIntentionNotAvailable(
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout

            @Page
            @Layout(".components.layouts.Missing<caret>Layout")
            @Composable
            fun Index() {
            }
            """.trimIndent()
        )
    }

    fun testAvailableOnLayoutAnnotation() = runProjectTest {
        addPageAndBlogLayouts()
        assertIntentionIsAvailable(
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout

            @Page
            @Lay<caret>out(".components.layouts.PageLayout")
            @Composable
            fun Index() {
            }
            """.trimIndent()
        )
    }

    fun testNotAvailableOnLayoutAnnotationWithInvalidPath() = runProjectTest {
        addPageAndBlogLayouts()
        // Invalid paths are handled by a quick fix instead
        assertIntentionNotAvailable(
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout

            @Page
            @Lay<caret>out(".components.layouts.MissingLayout")
            @Composable
            fun Index() {
            }
            """.trimIndent()
        )
    }

    fun testChoosingLayoutFromAnnotationReplacesPath() = runProjectTest {
        addPageAndBlogLayouts()
        myFixture.configureByText(
            "Index.kt",
            // language=kotlin
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout

            @Page
            @Lay<caret>out(".components.layouts.PageLayout")
            @Composable
            fun Index() {
            }
            """.trimIndent()
        )

        val context = ActionContext.from(myFixture.editor, myFixture.file)
        val chooser = ChangeLayoutIntention().perform(context) as ModChooseAction
        val choices = chooser.choicesByName(context)

        assertThat(choices.keys)
            .containsExactly(".components.layouts.PageLayout", ".components.layouts.BlogLayout")
            .inOrder()
        choices.getValue(".components.layouts.BlogLayout").performAndExecute(context)

        myFixture.checkResult(
            // language=kotlin
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout

            @Page
            @Layout(".components.layouts.BlogLayout")
            @Composable
            fun Index() {
            }
            """.trimIndent()
        )
    }

    fun testNotAvailableOnUnrelatedStrings() = runProjectTest {
        addPageAndBlogLayouts()
        assertIntentionNotAvailable(
            """
            package $TEST_GROUP.pages

            val text = ".components.layouts.Page<caret>Layout"
            """.trimIndent()
        )
    }

    fun testChoosingLayoutListsCurrentLayoutFirst() = runProjectTest {
        addPageAndBlogLayouts()
        myFixture.configureByText(
            "Index.kt",
            // language=kotlin
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout

            @Page
            @Layout(".components.layouts.Page<caret>Layout")
            @Composable
            fun Index() {
            }
            """.trimIndent()
        )

        // Note: We call the intention directly here, because choosing from a list requires a popup, which tests can't
        // show
        val context = ActionContext.from(myFixture.editor, myFixture.file)
        val chooser = ChangeLayoutIntention().perform(context) as ModChooseAction
        val choices = chooser.choicesByName(context)

        assertThat(choices.keys)
            .containsExactly(".components.layouts.PageLayout", ".components.layouts.BlogLayout")
            .inOrder()
        choices.getValue(".components.layouts.BlogLayout").performAndExecute(context)

        myFixture.checkResult(
            // language=kotlin
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout

            @Page
            @Layout(".components.layouts.BlogLayout")
            @Composable
            fun Index() {
            }
            """.trimIndent()
        )
    }

    private fun addBlogDefaultLayout() {
        myFixture.addFileToProject(
            "pages/blog/DefaultLayout.kt",
            // language=kotlin
            """
            @file:Layout(".components.layouts.BlogLayout")

            package $TEST_GROUP.pages.blog

            import com.varabyte.kobweb.core.layout.Layout
            """.trimIndent()
        )
    }

    fun testAvailableOnPageUsingDefaultLayout() = runProjectTest {
        addPageAndBlogLayouts()
        addBlogDefaultLayout()
        assertIntentionIsAvailable(
            """
            package $TEST_GROUP.pages.blog

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            @Page
            @Composable
            fun First<caret>PostPage() {
            }
            """.trimIndent()
        )
    }

    fun testNotAvailableInPageBody() = runProjectTest {
        addPageAndBlogLayouts()
        addBlogDefaultLayout()
        assertIntentionNotAvailable(
            """
            package $TEST_GROUP.pages.blog

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            @Page
            @Composable
            fun FirstPostPage() {
                println("Hel<caret>lo")
            }
            """.trimIndent()
        )
    }

    fun testOfferedAsChooseLayoutOnPageWithoutLayout() = runProjectTest {
        addPageAndBlogLayouts()
        myFixture.configureByText(
            "HomePage.kt",
            // language=kotlin
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            @Page
            @Composable
            fun Home<caret>Page() {
            }
            """.trimIndent()
        )

        // The page doesn't have a layout yet, so there's nothing to change
        val intention = myFixture.availableIntentions.single { it.familyName == "Change layout…" }
        assertThat(intention.text).isEqualTo("Choose layout…")
    }

    fun testAvailableOnPageAnnotation() = runProjectTest {
        addPageAndBlogLayouts()
        assertIntentionIsAvailable(
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            @Pa<caret>ge
            @Composable
            fun HomePage() {
            }
            """.trimIndent()
        )
    }

    fun testNotAvailableOnPageLayoutAnnotationWithoutPath() = runProjectTest {
        // A page's `@Layout` must have a path, which a quick fix handles instead
        addPageAndBlogLayouts()
        myFixture.configureByText(
            "HomePage.kt",
            // language=kotlin
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout

            @Page
            @Lay<caret>out
            @Composable
            fun HomePage() {
            }
            """.trimIndent()
        )

        assertThat(myFixture.availableIntentions.map { it.familyName }).doesNotContain("Change layout…")
    }

    fun testChoosingLayoutForPageWithoutLayoutAddsAnnotation() = runProjectTest {
        addPageAndBlogLayouts()
        myFixture.configureByText(
            "HomePage.kt",
            // language=kotlin
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            @Page
            @Composable
            fun Home<caret>Page() {
            }
            """.trimIndent()
        )

        val context = ActionContext.from(myFixture.editor, myFixture.file)
        val chooser = ChangeLayoutIntention().perform(context) as ModChooseAction
        val choices = chooser.choicesByName(context)

        assertThat(choices.keys)
            .containsExactly(".components.layouts.BlogLayout", ".components.layouts.PageLayout")
            .inOrder()
        choices.getValue(".components.layouts.PageLayout").performAndExecute(context)

        myFixture.checkResult(
            // language=kotlin
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout

            @Page
            @Layout(".components.layouts.PageLayout")
            @Composable
            fun HomePage() {
            }
            """.trimIndent()
        )
    }

    fun testChoosingLayoutFromHeaderOfPageWithLayoutUpdatesIt() = runProjectTest {
        addPageAndBlogLayouts()
        myFixture.configureByText(
            "HomePage.kt",
            // language=kotlin
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout

            @Page
            @Layout(".components.layouts.PageLayout")
            @Composable
            fun Home<caret>Page() {
            }
            """.trimIndent()
        )

        val context = ActionContext.from(myFixture.editor, myFixture.file)
        val chooser = ChangeLayoutIntention().perform(context) as ModChooseAction
        val choices = chooser.choicesByName(context)

        assertThat(choices.keys)
            .containsExactly(".components.layouts.PageLayout", ".components.layouts.BlogLayout")
            .inOrder()
        choices.getValue(".components.layouts.BlogLayout").performAndExecute(context)

        myFixture.checkResult(
            // language=kotlin
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout

            @Page
            @Layout(".components.layouts.BlogLayout")
            @Composable
            fun HomePage() {
            }
            """.trimIndent()
        )
    }

    fun testOfferedAsChooseLayoutInsteadOfChangeLayoutOnPageWithNoLayout() = runProjectTest {
        addPageAndBlogLayouts()
        addBlogDefaultLayout()
        myFixture.configureByText(
            "FirstPostPage.kt",
            // language=kotlin
            """
            package $TEST_GROUP.pages.blog

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.NoLayout

            @Page
            @NoLayout
            @Composable
            fun First<caret>PostPage() {
            }
            """.trimIndent()
        )

        val intention = myFixture.availableIntentions.single { it.familyName == "Change layout…" }
        assertThat(intention.text).isEqualTo("Choose layout…")
    }

    fun testChoosingLayoutForPageWithNoLayoutReplacesIt() = runProjectTest {
        addPageAndBlogLayouts()
        addBlogDefaultLayout()
        myFixture.configureByText(
            "FirstPostPage.kt",
            // language=kotlin
            """
            package $TEST_GROUP.pages.blog

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.NoLayout

            @Page
            @NoLayout
            @Composable
            fun First<caret>PostPage() {
            }
            """.trimIndent()
        )

        val context = ActionContext.from(myFixture.editor, myFixture.file)
        val chooser = ChangeLayoutIntention().perform(context) as ModChooseAction
        val choices = chooser.choicesByName(context)

        // The page opted out of its default layout, so choosing it is offered too
        assertThat(choices.keys)
            .containsExactly(".components.layouts.BlogLayout", ".components.layouts.PageLayout")
            .inOrder()
        choices.getValue(".components.layouts.PageLayout").performAndExecute(context)

        myFixture.checkResult(
            // language=kotlin
            """
            package $TEST_GROUP.pages.blog

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout

            @Page
            @Layout(".components.layouts.PageLayout")
            @Composable
            fun FirstPostPage() {
            }
            """.trimIndent()
        )
    }

    fun testChoosingDefaultLayoutForPageWithNoLayoutJustRemovesIt() = runProjectTest {
        addPageAndBlogLayouts()
        addBlogDefaultLayout()
        myFixture.configureByText(
            "FirstPostPage.kt",
            // language=kotlin
            """
            package $TEST_GROUP.pages.blog

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.NoLayout

            @Page
            @NoLayout
            @Composable
            fun First<caret>PostPage() {
            }
            """.trimIndent()
        )

        val context = ActionContext.from(myFixture.editor, myFixture.file)
        val chooser = ChangeLayoutIntention().perform(context) as ModChooseAction
        val choices = chooser.choicesByName(context)
        choices.getValue(".components.layouts.BlogLayout").performAndExecute(context)

        // The page uses its default layout again, which doesn't need a `@Layout` annotation
        myFixture.checkResult(
            // language=kotlin
            """
            package $TEST_GROUP.pages.blog

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            @Page
            @Composable
            fun FirstPostPage() {
            }
            """.trimIndent()
        )
    }

    fun testChoosingLayoutForPageUsingDefaultLayoutAddsAnnotation() = runProjectTest {
        addPageAndBlogLayouts()
        addBlogDefaultLayout()
        myFixture.configureByText(
            "FirstPostPage.kt",
            // language=kotlin
            """
            package $TEST_GROUP.pages.blog

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            @Page
            @Composable
            fun First<caret>PostPage() {
            }
            """.trimIndent()
        )

        val context = ActionContext.from(myFixture.editor, myFixture.file)
        val chooser = ChangeLayoutIntention().perform(context) as ModChooseAction
        val choices = chooser.choicesByName(context)

        // The page already uses `BlogLayout` by default, so it isn't offered
        assertThat(choices.keys).containsExactly(".components.layouts.PageLayout")
        choices.getValue(".components.layouts.PageLayout").performAndExecute(context)

        myFixture.checkResult(
            // language=kotlin
            """
            package $TEST_GROUP.pages.blog

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout

            @Page
            @Layout(".components.layouts.PageLayout")
            @Composable
            fun FirstPostPage() {
            }
            """.trimIndent()
        )
    }

    fun testNotAvailableOnPathToOnlyLayout() = runProjectTest {
        addPageLayout()
        assertIntentionNotAvailable(
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page
            import com.varabyte.kobweb.core.layout.Layout

            @Page
            @Layout(".components.layouts.Page<caret>Layout")
            @Composable
            fun Index() {
            }
            """.trimIndent()
        )
    }

    fun testNotAvailableOnPageUsingOnlyLayoutByDefault() = runProjectTest {
        addPageLayout()
        myFixture.addFileToProject(
            "pages/DefaultLayout.kt",
            // language=kotlin
            """
            @file:Layout(".components.layouts.PageLayout")

            package $TEST_GROUP.pages

            import com.varabyte.kobweb.core.layout.Layout
            """.trimIndent()
        )

        assertIntentionNotAvailable(
            """
            package $TEST_GROUP.pages

            import androidx.compose.runtime.Composable
            import com.varabyte.kobweb.core.Page

            @Page
            @Composable
            fun Home<caret>Page() {
            }
            """.trimIndent()
        )
    }
}
