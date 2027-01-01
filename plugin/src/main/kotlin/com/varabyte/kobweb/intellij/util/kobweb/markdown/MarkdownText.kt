package com.varabyte.kobweb.intellij.util.kobweb.markdown

import com.intellij.openapi.project.Project
import com.intellij.psi.PsiFile
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager
import com.varabyte.kobweb.intellij.services.markdown.FrontMatterReader

/**
 * The raw text of a Markdown document.
 */
@JvmInline
value class MarkdownText(val value: String) {
    companion object {
        private val FRONT_MATTER_DELIMITER_REGEX = Regex("""^---\s*$""")
    }

    /** Returns the YAML between the front matter delimiters, or null if this text doesn't start with front matter. */
    private fun findFrontMatterYaml(): String? {
        val lines = value.lines().dropWhile { it.isBlank() }
        if (lines.isEmpty() || !FRONT_MATTER_DELIMITER_REGEX.matches(lines.first())) return null

        val frontMatterLines = lines.drop(1).takeWhile { !FRONT_MATTER_DELIMITER_REGEX.matches(it) }
        val isClosed = frontMatterLines.size < lines.size - 1
        return if (isClosed) frontMatterLines.joinToString("\n") else null
    }

    /**
     * Returns true if this text starts with front matter, even if we can't read it (see [FrontMatterReader]).
     */
    fun hasFrontMatter(): Boolean = findFrontMatterYaml() != null

    /**
     * Reads the front matter this text starts with.
     *
     * @return null if there's no front matter, or if we can't read it (see [FrontMatterReader]).
     */
    fun readFrontMatter(project: Project): FrontMatter? {
        val yaml = findFrontMatterYaml() ?: return null
        return FrontMatterReader.getInstance()?.read(project, yaml)
    }
}

/**
 * The values in a Markdown file's front matter.
 *
 * @property routeOverride Changes the page's route, exactly like the value passed into a `@Page` annotation.
 * @property funName The name of the generated page function, replacing the default one.
 * @property imports Imports that Kobweb adds to the generated page, e.g. ".components.widgets.*".
 */
class FrontMatter(val routeOverride: String?, val funName: String?, val imports: List<String>)

/**
 * Returns true if this Markdown file has front matter, even if we can't read it (see [FrontMatterReader]).
 */
fun PsiFile.hasFrontMatter(): Boolean = MarkdownText(text).hasFrontMatter()

/**
 * Reads the front matter of this Markdown file.
 *
 * @return null if the file has no front matter, or if we can't read it (see [FrontMatterReader]).
 */
fun PsiFile.readFrontMatter(): FrontMatter? {
    return CachedValuesManager.getCachedValue(this) {
        CachedValueProvider.Result.create(MarkdownText(text).readFrontMatter(project), this)
    }
}
