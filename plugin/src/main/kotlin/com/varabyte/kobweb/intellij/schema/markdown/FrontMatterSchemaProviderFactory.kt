package com.varabyte.kobweb.intellij.schema.markdown

import com.intellij.json.JsonFileType
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiManager
import com.intellij.testFramework.LightVirtualFile
import com.jetbrains.jsonSchema.extension.JsonSchemaFileProvider
import com.jetbrains.jsonSchema.extension.JsonSchemaProviderFactory
import com.jetbrains.jsonSchema.extension.SchemaType
import com.varabyte.kobweb.intellij.completion.markdown.yaml.FrontMatterKeyCompletionContributor
import com.varabyte.kobweb.intellij.util.kobweb.markdown.yaml.isWritableKobwebFrontMatter
import com.varabyte.kobweb.intellij.util.ux.UxGlobals
import org.jetbrains.yaml.psi.YAMLFile

private val EMPTY_SCHEMA = LightVirtualFile("kobweb-empty.schema.json", JsonFileType.INSTANCE, "{}")

/**
 * Keeps the Markdown plugin's generic front matter schema out of Markdown files that Kobweb converts to pages.
 *
 * That schema suggests keys from other site generators (e.g. Jekyll's `permalink`) that mean nothing to Kobweb.
 * There's no API to turn it off, so this provides an empty schema that wins over it. Kobweb's own keys are completed
 * by [FrontMatterKeyCompletionContributor].
 */
class FrontMatterSchemaProviderFactory : JsonSchemaProviderFactory, DumbAware {
    override fun getProviders(project: Project): List<JsonSchemaFileProvider> =
        listOf(FrontMatterSchemaProvider(project))

    private class FrontMatterSchemaProvider(private val project: Project) : JsonSchemaFileProvider {
        override fun isAvailable(file: VirtualFile): Boolean = ReadAction.computeBlocking<Boolean, Throwable> {
            if (!file.isValid) return@computeBlocking false
            val yamlFile = PsiManager.getInstance(project).findFile(file) as? YAMLFile
            yamlFile?.isWritableKobwebFrontMatter() == true
        }

        override fun getName() = UxGlobals.textBundle.message("schema.front.matter.name")
        override fun getSchemaFile(): VirtualFile = EMPTY_SCHEMA
        override fun getSchemaType() = SchemaType.schema
    }
}
