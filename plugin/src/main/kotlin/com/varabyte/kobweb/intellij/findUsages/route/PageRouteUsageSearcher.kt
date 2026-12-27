package com.varabyte.kobweb.intellij.findUsages.route

import com.intellij.find.findUsages.CustomUsageSearcher
import com.intellij.find.findUsages.FindUsagesOptions
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.fileTypes.FileType
import com.intellij.psi.PsiElement
import com.intellij.usageView.UsageInfo
import com.intellij.usages.Usage
import com.intellij.usages.UsageInfo2UsageAdapter
import com.intellij.util.Processor
import com.varabyte.kobweb.intellij.references.route.RouteReference
import com.varabyte.kobweb.intellij.util.kobweb.isInReadableKobwebProject
import com.varabyte.kobweb.intellij.util.kobweb.route.PageDefinition
import com.varabyte.kobweb.intellij.util.kobweb.route.findPages

/**
 * When finding usages of a page, include the routes that lead to it, e.g. `Link("/blog/post")` for the page at
 * "/blog/post".
 *
 * NOTE: We intentionally do this with a [CustomUsageSearcher], which is only used by Find Usages, instead of a
 * `ReferencesSearch` executor, which is also used by Rename. A page's route comes from its file and package, not its
 * function's name, so renaming a page function shouldn't touch them. (See also: `RouteReference.handleElementRename`.)
 *
 * @param fileType The type of file that elements of [elementClass] are in.
 * @param elementClass The type of element that route references can be on.
 */
abstract class PageRouteUsageSearcher<T : PsiElement>(
    private val fileType: FileType,
    private val elementClass: Class<T>,
) : CustomUsageSearcher() {
    override fun processElementUsages(element: PsiElement, processor: Processor<in Usage>, options: FindUsagesOptions) {
        val page = ReadAction.computeBlocking<PageDefinition?, Throwable> {
            if (!element.isInReadableKobwebProject()) return@computeBlocking null
            element.findPages().firstOrNull { page -> page.sourceElement == element }
        } ?: return

        val project = element.project
        project.processCandidateRouteElements(page.route, options.searchScope, fileType, elementClass) { routeElement ->
            routeElement.references
                .filterIsInstance<RouteReference>()
                .filter { reference -> reference.isReferenceTo(element) }
                .forEach { reference -> processor.process(UsageInfo2UsageAdapter(UsageInfo(reference))) }
        }
    }
}
