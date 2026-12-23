package com.varabyte.kobweb.intellij.services.markdown

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.Project
import com.varabyte.kobweb.intellij.util.kobweb.markdown.FrontMatter

/**
 * An application service which reads values out of a Markdown file's front matter.
 *
 * Front matter is YAML, so this is only registered when IntelliJ's YAML plugin is enabled. Use [getInstance] to fetch
 * it, which returns null otherwise.
 */
interface FrontMatterReader {
    /**
     * @param yaml The text of the front matter, without the `---` lines around it.
     */
    fun read(project: Project, yaml: String): FrontMatter

    companion object {
        fun getInstance(): FrontMatterReader? =
            ApplicationManager.getApplication().getService(FrontMatterReader::class.java)
    }
}
