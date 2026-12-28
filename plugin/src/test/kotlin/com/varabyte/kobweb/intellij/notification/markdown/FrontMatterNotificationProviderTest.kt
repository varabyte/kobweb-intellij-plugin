@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.notification.markdown

import com.intellij.ide.util.PropertiesComponent
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.util.Disposer
import com.intellij.psi.PsiFile
import com.intellij.testFramework.registerServiceInstance
import com.intellij.testFramework.unregisterService
import com.intellij.ui.EditorNotificationPanel
import com.intellij.ui.EditorNotificationProvider
import com.intellij.ui.HyperlinkLabel
import com.intellij.util.ui.UIUtil
import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.services.markdown.FrontMatterReader
import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*

class FrontMatterNotificationProviderTest : KobwebApplicationTestCase() {
    private fun runMarkdownTest(test: () -> Unit) =
        runProjectTest(markdown = MarkdownBlock(defaultMarkdownFolders)) { test() }

    override fun tearDown() {
        try {
            PropertiesComponent.getInstance().unsetValue("kobweb.front.matter.notification.dismissed")
        } finally {
            super.tearDown()
        }
    }

    /**
     * Removes the service that `kobweb-withYaml.xml` registers, as if the YAML plugin was just enabled but the IDE
     * wasn't restarted yet.
     */
    // TODO: Also test the banner for when the YAML plugin is disabled. Tests always run with it enabled.
    private fun disableYamlSupport() {
        val application = ApplicationManager.getApplication()
        val reader = FrontMatterReader.getInstance()!!
        application.unregisterService(FrontMatterReader::class.java)
        Disposer.register(testRootDisposable) {
            application.registerServiceInstance(FrontMatterReader::class.java, reader)
        }
    }

    /** Opens a file and returns the banner that we show above it, if any. */
    private fun openAndFindBanner(file: PsiFile): EditorNotificationPanel? {
        myFixture.openFileInEditor(file.virtualFile)
        val fileEditor = FileEditorManager.getInstance(project).getSelectedEditor(file.virtualFile)!!
        val provider = EditorNotificationProvider.EP_NAME.getExtensions(project)
            .filterIsInstance<FrontMatterNotificationProvider>()
            .single()
        return provider.collectNotificationData(project, file.virtualFile)?.apply(fileEditor) as EditorNotificationPanel?
    }

    fun testBannerAsksForRestartIfYamlWasJustEnabled() = runMarkdownTest {
        disableYamlSupport()
        val file = myFixture.addResource(
            "markdown/About.md",
            """
            ---
            routeOverride: /about-us
            ---
            """.trimIndent()
        )

        val banner = openAndFindBanner(file)!!
        assertThat(banner.text)
            .isEqualTo("Restart the IDE so the Kobweb plugin can read this file's front matter.")
    }

    fun testBannerIsNotShownIfYamlIsEnabled() = runMarkdownTest {
        val file = myFixture.addResource(
            "markdown/About.md",
            """
            ---
            routeOverride: /about-us
            ---
            """.trimIndent()
        )

        assertThat(openAndFindBanner(file)).isNull()
    }

    fun testBannerIsNotShownWithoutFrontMatter() = runMarkdownTest {
        disableYamlSupport()
        val file = myFixture.addResource("markdown/About.md", "# About")

        assertThat(openAndFindBanner(file)).isNull()
    }

    fun testBannerIsNotShownOutsideOfMarkdownFolders() = runMarkdownTest {
        disableYamlSupport()
        val file = myFixture.addResource(
            "docs/About.md",
            """
            ---
            title: About
            ---
            """.trimIndent()
        )

        assertThat(openAndFindBanner(file)).isNull()
    }

    fun testBannerIsNotShownAfterBeingDismissed() = runMarkdownTest {
        disableYamlSupport()
        val file = myFixture.addResource(
            "markdown/About.md",
            """
            ---
            routeOverride: /about-us
            ---
            """.trimIndent()
        )

        val banner = openAndFindBanner(file)!!
        UIUtil.findComponentsOfType(banner, HyperlinkLabel::class.java).single { it.text == "Don't show again" }.doClick()

        assertThat(openAndFindBanner(file)).isNull()
    }
}
