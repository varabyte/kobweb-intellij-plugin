package com.varabyte.kobweb.intellij.model.gradle.tooling

import com.varabyte.kobweb.intellij.model.KobwebModel
import com.varabyte.kobweb.intellij.model.KobwebProjectType
import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.model.MarkdownFeatures
import com.varabyte.kobweb.intellij.model.MarkdownFolder
import com.varabyte.kobweb.intellij.model.WorkerBlock
import org.gradle.api.Project
import org.gradle.api.file.FileCollection
import org.gradle.api.plugins.ExtensionAware
import org.gradle.api.provider.Provider
import org.jetbrains.plugins.gradle.tooling.AbstractModelBuilderService
import org.jetbrains.plugins.gradle.tooling.ModelBuilderContext
import java.io.File

private class KobwebModelImpl(
    override val projectType: KobwebProjectType,
    override val group: String?,
    override val pagesPackage: String?,
    override val apiPackage: String?,
    override val publicPath: String?,
    override val markdown: MarkdownBlock?,
    override val worker: WorkerBlock?,
) : KobwebModel

// We can't depend on the Kobweb Gradle plugin directly (since this code runs against whatever version of it the user's
// project uses), so we look things up dynamically instead.

private val Project.kobwebBlock get() = extensions.findByName("kobweb") as? ExtensionAware

/**
 * Read the value of a Gradle property on a Kobweb object, e.g. `getPropertyValue<String>("getFqcn")`.
 */
private inline fun <reified T> Any.getPropertyValue(getterName: String): T? {
    return try {
        val property = javaClass.getMethod(getterName).invoke(this) as? Provider<*> ?: return null
        property.orNull as? T
    } catch (_: Exception) {
        // Shouldn't happen but no harm protecting against it just in case
        null
    }
}

/**
 * Like [getPropertyValue], but for a Gradle file collection.
 */
private fun Any.getFiles(getterName: String): Set<File> {
    return try {
        (javaClass.getMethod(getterName).invoke(this) as? FileCollection)?.files.orEmpty()
    } catch (_: Exception) {
        // The files may come from a user's own task, which might not be able to tell us its outputs before it runs
        emptySet()
    }
}

/**
 * Read the `kobweb { pagesPackage.set(...) }` value from a project's build script.
 */
private fun Project.findPagesPackage(): String {
    // If we can't read it for some reason, fall back to Kobweb's default
    return kobwebBlock?.getPropertyValue("getPagesPackage") ?: KobwebModel.DEFAULT_PAGES_PACKAGE
}

/**
 * Read the `kobweb { apiPackage.set(...) }` value from a project's build script.
 */
private fun Project.findApiPackage(): String {
    // If we can't read it for some reason, fall back to Kobweb's default
    return kobwebBlock?.getPropertyValue("getApiPackage") ?: KobwebModel.DEFAULT_API_PACKAGE
}

/**
 * Read the `kobweb { publicPath.set(...) }` value from a project's build script.
 */
private fun Project.findPublicPath(): String {
    // If we can't read it for some reason, fall back to Kobweb's default
    return kobwebBlock?.getPropertyValue("getPublicPath") ?: KobwebModel.DEFAULT_PUBLIC_PATH
}

/**
 * Read the `kobweb { worker { ... } }` values from a project's build script, or null if the project isn't a worker
 * (as only Kobweb's worker plugin adds that block).
 */
private fun Project.createWorkerBlock(): WorkerBlock? {
    val workerBlock = kobwebBlock?.extensions?.findByName("worker") as? ExtensionAware ?: return null
    return WorkerBlock(fqcn = workerBlock.getPropertyValue("getFqcn"))
}

/**
 * Read the `kobweb { markdown { ... } }` values from a project's build script, or null if the project doesn't apply
 * Kobweb's Markdown plugin (which is what adds that block).
 */
private fun Project.createMarkdownBlock(): MarkdownBlock? {
    val markdownBlock = kobwebBlock?.extensions?.findByName("markdown") ?: return null
    return MarkdownBlock(
        folders = findMarkdownFolders(),
        defaultLayout = markdownBlock.getPropertyValue("getDefaultLayout"),
        imports = markdownBlock.getPropertyValue<List<String>>("getImports").orEmpty(),
        features = (markdownBlock as? ExtensionAware)?.extensions?.findByName("features")?.toMarkdownFeatures()
            ?: MarkdownFeatures(),
    )
}

/**
 * Read the values of a `kobweb { markdown { features { ... } } }` block, falling back to Kobweb's defaults for any we
 * can't read.
 */
private fun Any.toMarkdownFeatures(): MarkdownFeatures {
    val defaults = MarkdownFeatures()
    return MarkdownFeatures(
        kobwebCall = getPropertyValue("getKobwebCall") ?: defaults.kobwebCall,
    )
}

/**
 * Read all folders that Kobweb converts Markdown files from.
 *
 * We ask the task that does the conversion, as the `kobweb { markdown { ... } }` block doesn't know about the folder
 * that its own `process` callback generates files into.
 */
private fun Project.findMarkdownFolders(): List<MarkdownFolder> {
    val folders = tasks.findByName("kobwebMarkdownConvert")?.getPropertyValue<List<Any>>("getMarkdownFolders").orEmpty()
    return folders.flatMap { folder ->
        val targetPackage = folder.getPropertyValue<String>("getTargetPackage") ?: return@flatMap emptyList()
        folder.getFiles("getRoots").map { root -> MarkdownFolder("file://${root.invariantSeparatorsPath}", targetPackage) }
    }
}

private fun Project.toKobwebModel(): KobwebModel? {
    val projectType = with(pluginManager) {
        when {
            hasPlugin("com.varabyte.kobweb.application") -> KobwebProjectType.Application
            hasPlugin("com.varabyte.kobweb.library") -> KobwebProjectType.Library
            hasPlugin("com.varabyte.kobweb.worker") -> KobwebProjectType.Worker
            else -> return null
        }
    }

    return KobwebModelImpl(
        projectType,
        group.toString(),
        findPagesPackage(),
        findApiPackage(),
        findPublicPath(),
        createMarkdownBlock(),
        createWorkerBlock(),
    )
}

/**
 * A model builder that creates a [KobwebModel] for a Kobweb module.
 *
 * This service is declared in `META-INF/services`, where it will be found by the IntelliJ IDE engine and injected into
 * Gradle.
 *
 * This allows our code to run directly in Gradle, giving us access to use Gradle APIs.
 *
 * The injected code then returns a serializable class (a model) which can be fetched with an
 * `AbstractProjectResolverExtension` (which we implement elsewhere in this codebase).
 */
class KobwebModelBuilderService : AbstractModelBuilderService() {
    override fun canBuild(modelName: String?) = modelName == KobwebModel::class.qualifiedName

    override fun buildAll(modelName: String, project: Project, context: ModelBuilderContext): KobwebModel? {
        return project.toKobwebModel()
            ?.also {
                project.logger.info("Built Kobweb model for project ${project.displayName}, type ${it.projectType}")
            }
    }

    override fun reportErrorMessage(
        modelName: String,
        project: Project,
        context: ModelBuilderContext,
        exception: Exception
    ) {
        project.logger.warn(buildString {
            appendLine("The Kobweb IntelliJ plugin added some code that caused an unexpected error in your Gradle project (${project.displayName}). Consider filing an issue with the plugin authors at https://github.com/varabyte/kobweb-intellij-plugin/issues")
            append("Exception: ${exception.stackTraceToString()}")
        })
    }
}
