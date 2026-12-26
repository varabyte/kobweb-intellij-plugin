package com.varabyte.kobweb.intellij.references.markdown

import com.intellij.patterns.PlatformPatterns
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiReference
import com.intellij.psi.PsiReferenceContributor
import com.intellij.psi.PsiReferenceProvider
import com.intellij.psi.PsiReferenceRegistrar
import com.intellij.util.ProcessingContext
import com.varabyte.kobweb.intellij.references.route.createReferences
import com.varabyte.kobweb.intellij.util.kobweb.isInReadableKobwebProject
import com.varabyte.kobweb.intellij.util.kobweb.markdown.MarkdownRouteCandidate
import org.intellij.plugins.markdown.lang.psi.impl.MarkdownLinkDestination

/**
 * Adds route references to links and images in Markdown pages, e.g. `[About](/about)`.
 */
class MarkdownRouteReferenceContributor : PsiReferenceContributor() {
    override fun registerReferenceProviders(registrar: PsiReferenceRegistrar) {
        registrar.registerReferenceProvider(
            PlatformPatterns.psiElement(MarkdownLinkDestination::class.java),
            object : PsiReferenceProvider() {
                override fun getReferencesByElement(element: PsiElement, context: ProcessingContext): Array<PsiReference> {
                    if (!element.isInReadableKobwebProject()) return PsiReference.EMPTY_ARRAY
                    val candidate = MarkdownRouteCandidate.parse(element as MarkdownLinkDestination)
                        ?: return PsiReference.EMPTY_ARRAY
                    return candidate.createReferences()
                }
            }
        )
    }
}
