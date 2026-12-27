package com.varabyte.kobweb.intellij.test.util

import com.intellij.find.FindManager
import com.intellij.find.findUsages.FindUsagesManager
import com.intellij.find.impl.FindManagerImpl
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.progress.EmptyProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiElement
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.usages.Usage
import com.intellij.usages.UsageInfo2UsageAdapter
import java.util.concurrent.ConcurrentLinkedQueue

/** Returns the (trimmed) line of code this usage appears on, with the usage itself wrapped in brackets. */
private fun UsageInfo2UsageAdapter.toLineWithUsageBracketed(project: Project): String {
    val document = PsiDocumentManager.getInstance(project).getDocument(usageInfo.file!!)!!
    val usageRange = usageInfo.segment!!
    val line = document.getLineNumber(usageRange.startOffset)
    val lineStart = document.getLineStartOffset(line)
    val lineText = document.getText(TextRange(lineStart, document.getLineEndOffset(line)))

    val start = usageRange.startOffset - lineStart
    val end = usageRange.endOffset - lineStart
    return (lineText.substring(0, start) + "[" + lineText.substring(start, end) + "]" + lineText.substring(end)).trim()
}

/**
 * Find usages of the target element, the same way the Find Usages action does (which includes custom searchers).
 *
 * @return Each usage found, as the line of code it appears on (with the usage itself in brackets), prefixed with its
 *   file name. For example: `"Usage.kt: val worker = [CalculatePiWorker] { ... }"`. This mirrors what the Find Usages
 *   window shows.
 */
fun Project.findUsages(element: PsiElement): List<String> {
    val findUsagesManager = (FindManager.getInstance(this) as FindManagerImpl).findUsagesManager
    val handler = findUsagesManager.getFindUsagesHandler(element, false)!!
    val searcher = FindUsagesManager.createUsageSearcher(
        handler,
        handler.primaryElements,
        handler.secondaryElements,
        handler.getFindUsagesOptions(null),
    )

    // Search in the background with a progress indicator, as the Find Usages action does. This also lets write actions on
    // the EDT interrupt the search, which IntelliJ then retries, so searchers have to handle that like in the real IDE.
    val usages = ConcurrentLinkedQueue<Usage>()
    val search = ApplicationManager.getApplication().executeOnPooledThread {
        ProgressManager.getInstance().runProcess(
            { searcher.generate { usage -> usages.add(usage); true } },
            EmptyProgressIndicator(),
        )
    }
    // Handles EDT events while waiting, so write actions can still interrupt the search
    PlatformTestUtil.waitForFuture(search)
    return usages
        .filterIsInstance<UsageInfo2UsageAdapter>()
        .map { usage -> "${usage.file.name}: ${usage.toLineWithUsageBracketed(this)}" }
        .distinct()
        .sorted()
}
