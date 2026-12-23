package com.varabyte.kobweb.intellij.notification.markdown

import com.intellij.ide.plugins.PluginManagerCore
import com.intellij.ide.util.PropertiesComponent
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.extensions.PluginId
import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.module.ModuleUtilCore
import com.intellij.openapi.options.SearchableConfigurable
import com.intellij.openapi.options.ShowSettingsUtil
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiManager
import com.intellij.ui.EditorNotificationPanel
import com.intellij.ui.EditorNotificationProvider
import com.intellij.ui.EditorNotifications
import com.varabyte.kobweb.intellij.services.markdown.FrontMatterReader
import com.varabyte.kobweb.intellij.util.kobweb.markdown.findMarkdownFolders
import com.varabyte.kobweb.intellij.util.kobweb.markdown.hasFrontMatter
import com.varabyte.kobweb.intellij.util.ux.UxGlobals
import java.util.function.Function
import javax.swing.JComponent

/**
 * Shows a banner above Markdown files whose front matter we can't read because IntelliJ's YAML plugin is disabled, or
 * was enabled without restarting the IDE.
 */
class FrontMatterNotificationProvider : EditorNotificationProvider, DumbAware {
    companion object {
        private const val YAML_PLUGIN_ID = "org.jetbrains.plugins.yaml"

        private const val DISMISSED_PROPERTY = "kobweb.front.matter.notification.dismissed"

        // The ID of IntelliJ's own "Plugins" settings page
        private const val PLUGINS_SETTINGS_ID = "preferences.pluginManager"
    }

    override fun collectNotificationData(
        project: Project,
        file: VirtualFile
    ): Function<in FileEditor, out JComponent?>? {
        if (file.extension != "md" || FrontMatterReader.getInstance() != null) return null
        if (PropertiesComponent.getInstance().isTrueValue(DISMISSED_PROPERTY)) return null

        val module = ModuleUtilCore.findModuleForFile(file, project) ?: return null
        if (module.findMarkdownFolders().none { VfsUtilCore.isAncestor(it, file, /* strict = */ true) }) return null
        if (PsiManager.getInstance(project).findFile(file)?.hasFrontMatter() != true) return null

        return Function { fileEditor -> createPanel(project, fileEditor) }
    }

    private fun createPanel(project: Project, fileEditor: FileEditor): EditorNotificationPanel {
        return EditorNotificationPanel(fileEditor, EditorNotificationPanel.Status.Info).apply {
            if (PluginManagerCore.isLoaded(PluginId.getId(YAML_PLUGIN_ID))) {
                // IntelliJ can enable the YAML plugin without a restart, but 2026.1 doesn't load `kobweb-withYaml.xml`
                // until the next one. 2026.3 loads it right away, so users never see this message there.
                text = UxGlobals.textBundle.message("notifications.front.matter.needs.restart.text")
                createActionLabel(UxGlobals.textBundle.message("notifications.front.matter.needs.restart.restart")) {
                    ApplicationManager.getApplication().restart()
                }
            } else {
                text = UxGlobals.textBundle.message("notifications.front.matter.needs.yaml.text")
                createActionLabel(UxGlobals.textBundle.message("notifications.front.matter.needs.yaml.open.settings")) {
                    ShowSettingsUtil.getInstance().showSettingsDialog(
                        project,
                        { (it as? SearchableConfigurable)?.id == PLUGINS_SETTINGS_ID },
                        { (it as SearchableConfigurable).enableSearch("YAML")?.run() }
                    )
                }
            }
            createActionLabel(UxGlobals.textBundle.message("notifications.front.matter.needs.yaml.dismiss")) {
                PropertiesComponent.getInstance().setValue(DISMISSED_PROPERTY, true)
                EditorNotifications.updateAll()
            }
        }
    }
}
