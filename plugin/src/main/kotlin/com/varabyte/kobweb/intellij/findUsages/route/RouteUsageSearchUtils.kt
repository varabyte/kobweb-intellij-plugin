package com.varabyte.kobweb.intellij.findUsages.route

import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.fileTypes.FileType
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiManager
import com.intellij.psi.search.FileTypeIndex
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.search.LocalSearchScope
import com.intellij.psi.search.PsiSearchHelper
import com.intellij.psi.search.SearchScope
import com.intellij.psi.search.UsageSearchContext
import com.intellij.psi.util.PsiTreeUtil
import com.varabyte.kobweb.intellij.util.kobweb.route.DynamicRouteSegment
import com.varabyte.kobweb.intellij.util.kobweb.route.Route
import com.varabyte.kobweb.intellij.util.kobweb.route.segments
import java.util.concurrent.ConcurrentHashMap

/**
 * Text to search for when finding strings that lead to this route, e.g. "post" for "/blog/post".
 *
 * Checking whether a string leads to a route is relatively expensive, so instead of checking every string in the
 * project, we first ask IntelliJ for only the strings that contain this text, which it can answer quickly from its
 * index of the words in every file. Every string that leads to this route contains each of its static segments, so
 * this never misses one.
 *
 * We use the last static segment, as it usually tells a route apart from similar ones: every link under "/blog"
 * contains "blog", but only links to "/blog/post" contain "post".
 *
 * Returns null if the route has no static segments, e.g. "/" or "/{slug}", in which case every string has to be
 * checked.
 */
private val Route.searchText: String?
    get() = segments.lastOrNull { segment -> segment.isNotEmpty() && DynamicRouteSegment.tryCreate(segment) == null }

/**
 * Calls [process] with every element of [elementClass] in [scope] (in files of [fileType]).
 */
private fun <T : PsiElement> SearchScope.forEachElement(
    fileType: FileType,
    elementClass: Class<T>,
    process: (T) -> Unit,
) {
    val rootElements = when (this) {
        is LocalSearchScope -> scope.toList()
        is GlobalSearchScope -> {
            val psiManager = PsiManager.getInstance(project ?: return)
            FileTypeIndex.getFiles(fileType, this).mapNotNull { file -> psiManager.findFile(file) }
        }
        else -> return
    }
    rootElements.forEach { root ->
        PsiTreeUtil.collectElementsOfType(root, elementClass).forEach(process)
    }
}

/**
 * Calls [process] (in a read action) with every element of [elementClass] in [scope] (in files of [fileType]) that
 * might lead to [route], each at most once.
 *
 * This only narrows down the elements to check, so [process] still needs to check whether each one actually leads to
 * [route], e.g. by resolving its reference.
 */
internal fun <T : PsiElement> Project.processCandidateRouteElements(
    route: Route,
    scope: SearchScope,
    fileType: FileType,
    elementClass: Class<T>,
    process: (T) -> Unit
) {
    // IntelliJ searches files in parallel, and when a write action interrupts the search, it searches the interrupted
    // files again. So only count an element as done once it's fully processed, or the retry would skip it.
    val processedElements = ConcurrentHashMap.newKeySet<T>()
    fun processElement(element: T) {
        if (element in processedElements) return
        process(element)
        processedElements.add(element)
    }

    val searchText = route.searchText
    if (searchText != null) {
        PsiSearchHelper.getInstance(this).processElementsWithWord(
            { occurrence, _ ->
                PsiTreeUtil.getParentOfType(occurrence, elementClass, /* strict = */ false)
                    ?.let(::processElement)
                true
            },
            scope,
            searchText,
            UsageSearchContext.IN_STRINGS,
            /* caseSensitive = */ true,
        )
    } else {
        // Without any text to look up, we have to check every element, but routes without any static segments are rare
        // (e.g. the home page, "/")
        ReadAction.runBlocking<Throwable> { scope.forEachElement(fileType, elementClass, ::processElement) }
    }
}
