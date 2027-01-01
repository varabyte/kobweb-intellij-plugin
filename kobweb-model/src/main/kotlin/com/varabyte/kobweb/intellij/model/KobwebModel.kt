package com.varabyte.kobweb.intellij.model

import java.io.Serializable

/**
 * A Kobweb project is one that applies one of the Kobweb gradle plugins.
 */
enum class KobwebProjectType {
    Application,
    Library,
    Worker,
}

fun KobwebProjectType.isFrameworkType() = this != KobwebProjectType.Worker

/**
 * A collection of data surfaced about a Kobweb project.
 *
 * This model is used as a way to communicate information between a Gradle project and the Kobweb IntelliJ plugin (which
 * is why it is serializable).
 *
 * Note that IntelliJ saves this model between sessions and restores it on startup, until the next Gradle sync replaces
 * it. As a result, any value added after the plugin's first release must be nullable, since it will be missing from
 * models saved by earlier versions of the plugin.
 */
interface KobwebModel : Serializable {
    companion object {
        // Kobweb's defaults for its settings (see the conventions set in `KobwebBlock` in the Kobweb Gradle plugin),
        // for when we can't read the actual values
        const val DEFAULT_PAGES_PACKAGE = ".pages"
        const val DEFAULT_API_PACKAGE = ".api"
        const val DEFAULT_PUBLIC_PATH = "public"
    }

    val projectType: KobwebProjectType

    /**
     * The Gradle project's group (e.g. "com.example").
     *
     * In various contexts, Kobweb treats paths that start with a leading period as relative to this value,
     * e.g. ".components.layouts" expands to "com.example.components.layouts".
     *
     * This is null if this model was saved by an older version of the plugin, until the next Gradle sync.
     */
    val group: String?

    /**
     * The root package of all pages, from the `kobweb { pagesPackage.set(...) }` value in the build script (e.g.
     * ".pages").
     *
     * Like other Kobweb packages, this may start with a leading period, in which case it is relative to [group].
     *
     * This is null if this model was saved by an older version of the plugin, until the next Gradle sync.
     */
    val pagesPackage: String?

    /**
     * The root package of all API endpoints, from the `kobweb { apiPackage.set(...) }` value in the build script (e.g.
     * ".api").
     *
     * Like other Kobweb packages, this may start with a leading period, in which case it is relative to [group].
     *
     * This is null if this model was saved by an older version of the plugin, until the next Gradle sync.
     */
    val apiPackage: String?

    /**
     * The folder inside the project's resources that Kobweb serves files from as is, from the
     * `kobweb { publicPath.set(...) }` value in the build script (e.g. "public", for "src/jsMain/resources/public").
     *
     * This is null if this model was saved by an older version of the plugin, until the next Gradle sync.
     */
    val publicPath: String?

    /**
     * Values from the `kobweb { worker { ... } }` block in a worker project's build script.
     *
     * This is always null for non-worker projects.
     */
    val worker: WorkerBlock?

    /**
     * Values from the `kobweb { markdown { ... } }` block.
     *
     * This is null for projects that don't apply Kobweb's Markdown plugin, or if this model was saved by an older
     * version of the plugin, until the next Gradle sync.
     */
    val markdown: MarkdownBlock?
}

/**
 * A subset of the `kobweb.worker` extension from the upstream Kobweb Gradle plugin.
 */
data class WorkerBlock(
    val fqcn: String? = null,
) : Serializable

/**
 * A subset of the `kobweb.markdown` extension from the upstream Kobweb Markdown Gradle plugin.
 *
 * @property folders All folders that Kobweb looks for Markdown files in. Besides the default one in the project's
 *   resources, these include any that users add themselves, as well as ones that only exist after a build because their
 *   files are generated.
 * @property defaultLayout The path of the layout that pages generated from Markdown files use unless their front matter
 *   sets one, or null if the build script doesn't set it. An empty path means no layout.
 * @property imports Imports that Kobweb adds to every page generated from Markdown, on top of any in the page's front
 *   matter, e.g. ".components.widgets.*".
 * @property features Which Markdown syntax extensions Kobweb supports.
 */
data class MarkdownBlock(
    val folders: List<MarkdownFolder> = emptyList(),
    val defaultLayout: String? = null,
    val imports: List<String> = emptyList(),
    val features: MarkdownFeatures = MarkdownFeatures(),
) : Serializable

/**
 * A subset of the `kobweb.markdown.features` block from the upstream Kobweb Markdown Gradle plugin.
 *
 * @property kobwebCall Whether Markdown text can call composable functions, e.g. `{{{ .components.widgets.Button }}}`.
 */
data class MarkdownFeatures(
    val kobwebCall: Boolean = true,
) : Serializable

/**
 * A folder that Kobweb looks for Markdown files in.
 *
 * @property url The folder's location, as a URL that IntelliJ's virtual file system understands. For example,
 *   "file:///path/to/site/src/jsMain/resources/markdown".
 * @property targetPackage The package that Kotlin code generated from this folder's files goes under (e.g. ".pages").
 *   Like other Kobweb packages, this may start with a leading period, in which case it is relative to the group.
 */
data class MarkdownFolder(
    val url: String,
    val targetPackage: String,
) : Serializable
