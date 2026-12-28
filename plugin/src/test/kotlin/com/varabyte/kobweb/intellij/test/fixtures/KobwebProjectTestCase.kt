package com.varabyte.kobweb.intellij.test.fixtures

import com.intellij.facet.FacetManager
import com.intellij.openapi.application.WriteAction
import com.intellij.openapi.components.service
import com.intellij.openapi.module.Module
import com.intellij.openapi.projectRoots.Sdk
import com.intellij.openapi.roots.ContentEntry
import com.intellij.openapi.roots.LanguageLevelModuleExtension
import com.intellij.openapi.roots.ModifiableRootModel
import com.intellij.openapi.roots.OrderRootType
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.pom.java.LanguageLevel
import com.intellij.psi.PsiFile
import com.intellij.testFramework.IdeaTestUtil
import com.intellij.testFramework.LightProjectDescriptor
import com.intellij.testFramework.PsiTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.testFramework.fixtures.CodeInsightTestFixture
import com.intellij.testFramework.fixtures.DefaultLightProjectDescriptor
import com.intellij.testFramework.replaceService
import com.intellij.testFramework.runInEdtAndWait
import com.intellij.util.PathUtil
import com.varabyte.kobweb.intellij.model.KobwebModel
import com.varabyte.kobweb.intellij.model.KobwebProjectType
import com.varabyte.kobweb.intellij.model.MarkdownBlock
import com.varabyte.kobweb.intellij.model.MarkdownFolder
import com.varabyte.kobweb.intellij.model.WorkerBlock
import com.varabyte.kobweb.intellij.model.isFrameworkType
import com.varabyte.kobweb.intellij.project.KobwebProject
import com.varabyte.kobweb.intellij.project.KobwebProject.Source.Local
import com.varabyte.kobweb.intellij.services.project.KobwebProjectCacheService
import com.varabyte.kobweb.intellij.test.util.openFile
import com.varabyte.kobweb.intellij.util.kobweb.KobwebPluginState
import com.varabyte.kobweb.intellij.util.kobweb.kobwebPluginState
import org.jetbrains.jps.model.java.JavaResourceRootType
import org.jetbrains.kotlin.analysis.api.KaPlatformInterface
import org.jetbrains.kotlin.analysis.api.platform.modification.publishGlobalSourceModuleStateModificationEvent
import org.jetbrains.kotlin.cli.common.arguments.K2JSCompilerArguments
import org.jetbrains.kotlin.idea.base.platforms.KotlinJavaScriptLibraryKind
import org.jetbrains.kotlin.idea.facet.KotlinFacetType
import org.jetbrains.kotlin.platform.js.JsPlatforms
import java.io.File

/**
 * A base test case for a single Kobweb module, which has access to the real Kobweb framework.
 *
 * Subclasses determine what type of Kobweb project this module is treated as.
 *
 * Every test must be wrapped with [runProjectTest], which creates the Kobweb project that the test runs in. The project
 * can't change after that, as the plugin and IntelliJ may have already used it (and cached the results).
 *
 * For example:
 *
 * ```
 * class ExampleTest : KobwebApplicationTestCase() {
 *     override fun onProjectCreated() {
 *         super.onProjectCreated()
 *         // Add files that all tests need
 *     }
 *
 *     fun testDefaultSettings() = runProjectTest { ... }
 *     fun testCustomSettings() = runProjectTest(publicPath = "static") { ... }
 * }
 * ```
 */
abstract class KobwebProjectTestCase(private val projectType: KobwebProjectType) : BasePlatformTestCase() {
    companion object {
        /** The Gradle group that test modules are registered with, which `@Layout(".some.path")` paths expand from. */
        const val TEST_GROUP = "com.varabyte.kobweb.plugin.test"

        /**
         * Returns the files listed in a path-separated system property, which the Gradle test task sets.
         *
         * See `kobwebTestJsLibs` and `kobwebTestJvmLibs` in plugin/build.gradle.kts.
         */
        fun filesFromProperty(name: String): List<File> {
            val value = System.getProperty(name) ?: error("System property \"$name\" not set. Should have been configured by Gradle.")
            return value.split(File.pathSeparator).filter { it.isNotBlank() }.map(::File)
        }

        private val KOBWEB_WITH_JDK_11 = object : KobwebJsProjectDescriptor() {}

        /** The folder (relative to the test's source root) that is marked as the module's resources root. */
        private const val RESOURCES_PATH = "resources"
    }

    /**
     * Provides the real Kobweb framework (with its dependencies, including the Kotlin/JS stdlib).
     *
     * Extensible so other descriptors can add more modules to the project (see [KobwebFullStackTestCase]).
     *
     * This should only be used to create singleton instances, as light tests only reuse a project between tests with
     * the same descriptor instance.
     */
    protected abstract class KobwebJsProjectDescriptor : DefaultLightProjectDescriptor() {
        override fun getSdk(): Sdk = IdeaTestUtil.getMockJdk11()

        /**
         * Configure the module like a real Kobweb JS module: JS stdlib with the Compose compiler plugin enabled.
         */
        private fun configureKotlinJsFacet(module: Module) {
            val composePluginJar = PathUtil.getJarPathForClass(
                Class.forName("androidx.compose.compiler.plugins.kotlin.ComposePluginRegistrar")
            )

            val facetManager = FacetManager.getInstance(module)
            val facet = facetManager.createFacet(KotlinFacetType.INSTANCE, KotlinFacetType.NAME, null)
            facet.configuration.settings.targetPlatform = JsPlatforms.defaultJsPlatform
            facet.configuration.settings.compilerArguments = K2JSCompilerArguments().apply {
                pluginClasspaths = arrayOf(composePluginJar)
            }
            facetManager.createModifiableModel().apply {
                addFacet(facet)
                commit()
            }
        }

        override fun configureModule(module: Module, model: ModifiableRootModel, contentEntry: ContentEntry) {
            super.configureModule(module, model, contentEntry)
            model.getModuleExtension(LanguageLevelModuleExtension::class.java).languageLevel = LanguageLevel.JDK_11

            // Give each klib its own library (with its sources), as some features look up the klib a declaration comes
            // from, e.g. to read its metadata. This mimics what happens in real projects.
            val libraryTableModel = model.moduleLibraryTable.modifiableModel
            // Each entry is a klib, followed by `=<sources jar>` if it has one (see plugin/build.gradle.kts)
            val libs = System.getProperty("kobweb.test.js.libs")!!.split(File.pathSeparator).filter { it.isNotBlank() }
            libs.forEach { lib ->
                val klib = File(lib.substringBefore('='))
                val sources = lib.substringAfter('=', missingDelimiterValue = "").takeIf { it.isNotEmpty() }?.let(::File)

                val library = libraryTableModel.createLibrary(klib.nameWithoutExtension, KotlinJavaScriptLibraryKind)
                library.modifiableModel.apply {
                    addRoot(VfsUtil.getUrlForLibraryRoot(klib.toPath()), OrderRootType.CLASSES)
                    if (sources != null) {
                        addRoot(VfsUtil.getUrlForLibraryRoot(sources.toPath()), OrderRootType.SOURCES)
                    }
                    commit()
                }
            }
            libraryTableModel.commit()

            configureKotlinJsFacet(module)
        }
    }

    override fun getProjectDescriptor(): LightProjectDescriptor {
        return KOBWEB_WITH_JDK_11
    }

    /** The modules that belong to the Kobweb project this test runs in. */
    protected open val kobwebModules: List<Module> get() = listOf(module)

    /**
     * Adds a file to the module's resources, which is where Kobweb looks for public and Markdown files.
     *
     * For example, `addResource("public/resume.pdf", "")` adds a file that Kobweb serves at "/resume.pdf".
     */
    protected fun CodeInsightTestFixture.addResource(relativePath: String, text: String): PsiFile {
        return addFileToProject("$RESOURCES_PATH/$relativePath", text)
    }

    /** Like [addResource], but also opens the file in the editor, handling any `<caret>` in it. */
    protected fun CodeInsightTestFixture.addAndOpenResource(relativePath: String, text: String): PsiFile {
        return addResource(relativePath, text).also { openFile(it) }
    }

    /** Like [addResource], but returns a folder in the module's resources, creating it if needed. */
    protected fun CodeInsightTestFixture.findOrCreateResourceDir(relativePath: String): VirtualFile {
        return tempDirFixture.findOrCreateDir("$RESOURCES_PATH/$relativePath")
    }

    /** Like [findOrCreateResourceDir], but for a folder to register as one that Kobweb looks for Markdown files in. */
    protected fun CodeInsightTestFixture.findOrCreateMarkdownFolder(
        relativePath: String,
        targetPackage: String
    ): MarkdownFolder {
        return MarkdownFolder(findOrCreateResourceDir(relativePath).url, targetPackage)
    }

    /**
     * The folders that Kobweb's Markdown plugin uses by default.
     *
     * This mimics the actual framework, which by default expects Markdown files to live under `resources/markdown`.
     *
     * Most Markdown tests can pass this value into [runProjectTest] to indicate that they want Markdown enabled for
     * this it (as if it were a project with the Markdown plugin enabled) but don't care about setting any custom
     * folder.
     */
    protected val defaultMarkdownFolders: List<MarkdownFolder> by lazy {
        listOf(myFixture.findOrCreateMarkdownFolder("markdown", targetPackage = ".pages"))
    }

    /** The Kobweb project this test runs in, or null if it wasn't created yet (see [runProjectTest]). */
    private var _kobwebProject: KobwebProject? = null
    private val kobwebProject: KobwebProject
        get() = _kobwebProject ?: error("There is no Kobweb project yet. Wrap your test with `runProjectTest { ... }`.")

    /**
     * Called right after this test's Kobweb project was created, e.g. to add files that all tests in a class need.
     *
     * Overrides should call `super` first.
     */
    protected open fun onProjectCreated() {}

    /**
     * Creates a Kobweb project with the given settings, and then runs [test] inside it.
     *
     * @param markdown The settings of the project's `markdown` block, or null if the project doesn't apply Kobweb's
     *   Markdown plugin.
     * @param worker The settings of the project's `worker` block. Must be null for all other types of projects.
     */
    protected fun runProjectTest(
        group: String? = TEST_GROUP,
        pagesPackage: String = KobwebModel.DEFAULT_PAGES_PACKAGE,
        apiPackage: String = KobwebModel.DEFAULT_API_PACKAGE,
        publicPath: String = KobwebModel.DEFAULT_PUBLIC_PATH,
        markdown: MarkdownBlock? = null,
        worker: WorkerBlock? = if (projectType == KobwebProjectType.Worker) WorkerBlock() else null,
        test: () -> Unit,
    ) {
        createKobwebProject(
            KobwebProject(
                "test-shell",
                projectType,
                Local(this.module),
                group,
                pagesPackage,
                apiPackage,
                publicPath,
                markdown,
                worker,
            )
        )
        test()
    }

    // TODO: Migrate callers to the `markdown` parameter of the main `runProjectTest`, then delete this
    protected fun runProjectTest(
        group: String? = TEST_GROUP,
        pagesPackage: String = KobwebModel.DEFAULT_PAGES_PACKAGE,
        apiPackage: String = KobwebModel.DEFAULT_API_PACKAGE,
        publicPath: String = KobwebModel.DEFAULT_PUBLIC_PATH,
        markdownFolders: List<MarkdownFolder>?,
        worker: WorkerBlock? = if (projectType == KobwebProjectType.Worker) WorkerBlock() else null,
        test: () -> Unit,
    ) = runProjectTest(
        group, pagesPackage, apiPackage, publicPath, markdownFolders?.let { MarkdownBlock(it) }, worker, test
    )

    private fun createKobwebProject(kobwebProject: KobwebProject) {
        check(_kobwebProject == null) { "A test can only have one Kobweb project" }
        if (kobwebProject.worker != null && projectType != KobwebProjectType.Worker) {
            error("Cannot set worker values for a non-worker project")
        }
        if (kobwebProject.markdown != null && !projectType.isFrameworkType()) {
            error("Markdown support is only applicable to framework-type projects; got \"$projectType\"")
        }
        _kobwebProject = kobwebProject

        // Kotlin analysis may have cached results based on an earlier test's Kobweb project
        // (Wrapped in `runInEdtAndWait` as some tests run off the UI thread)
        @OptIn(KaPlatformInterface::class)
        runInEdtAndWait { WriteAction.run<Throwable> { project.publishGlobalSourceModuleStateModificationEvent() } }

        onProjectCreated()
    }

    /** Provides [kobwebProject] for this test's modules. */
    @Suppress("JavaDefaultMethodsNotOverriddenByDelegation")
    private inner class TestKobwebProjectCacheService(
        private val delegate: KobwebProjectCacheService,
    ) : KobwebProjectCacheService by delegate {
        private val modules = kobwebModules.toSet()

        override fun get(module: Module) = if (module in modules) kobwebProject else delegate[module]
    }

    // Final because there is no Kobweb project at this point. Subclasses should override `onProjectCreated` instead.
    final override fun setUp() {
        super.setUp()
        this.project.kobwebPluginState = KobwebPluginState.INITIALIZED

        project.replaceService(
            KobwebProjectCacheService::class.java,
            TestKobwebProjectCacheService(project.service<KobwebProjectCacheService>()),
            testRootDisposable
        )

        runInEdtAndWait {
            val resourcesRoot = myFixture.tempDirFixture.findOrCreateDir(RESOURCES_PATH)
            PsiTestUtil.addSourceRoot(module, resourcesRoot, JavaResourceRootType.RESOURCE)
            Disposer.register(testRootDisposable) { PsiTestUtil.removeSourceRoot(module, resourcesRoot) }
        }
    }

    override fun tearDown() {
        try {
            project.service<KobwebProjectCacheService>().clear()
            project.kobwebPluginState = KobwebPluginState.DISABLED
        } finally {
            super.tearDown()
        }
    }
}
