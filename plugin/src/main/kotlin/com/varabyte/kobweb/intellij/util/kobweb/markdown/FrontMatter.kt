package com.varabyte.kobweb.intellij.util.kobweb.markdown

import com.intellij.psi.PsiFile
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager
import com.varabyte.kobweb.intellij.services.markdown.FrontMatterReader

/**
 * The values in a Markdown file's front matter.
 *
 * @property routeOverride Changes the page's route, exactly like the value passed into a `@Page` annotation.
 * @property funName The name of the generated page function, replacing the default one.
 */
class FrontMatter(val routeOverride: String?, val funName: String?)

private val DELIMITER_REGEX = Regex("""^---\s*$""")

// Here, the String receiver is the full raw Markdown document.
private fun String.findFrontMatterText(): String? {
    val lines = lines().dropWhile { it.isBlank() }
    if (lines.isEmpty() || !DELIMITER_REGEX.matches(lines.first())) return null

    val frontMatterLines = lines.drop(1).takeWhile { !DELIMITER_REGEX.matches(it) }
    val isClosed = frontMatterLines.size < lines.size - 1
    return if (isClosed) frontMatterLines.joinToString("\n") else null
}

/**
 * Returns true if this Markdown file has front matter, even if we can't read it (see [FrontMatterReader]).
 */
fun PsiFile.hasFrontMatter(): Boolean = text.findFrontMatterText() != null

/**
 * Reads the front matter of this Markdown file.
 *
 * @return null if the file has no front matter, or if we can't read it (see [FrontMatterReader]).
 */
fun PsiFile.readFrontMatter(): FrontMatter? {
    return CachedValuesManager.getCachedValue(this) {
        val frontMatter = text.findFrontMatterText()?.let { yaml ->
            FrontMatterReader.getInstance()?.read(project, yaml)
        }
        CachedValueProvider.Result.create(frontMatter, this)
    }
}
