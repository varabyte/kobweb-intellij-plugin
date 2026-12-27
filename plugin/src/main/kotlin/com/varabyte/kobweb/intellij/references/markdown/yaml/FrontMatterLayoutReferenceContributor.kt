package com.varabyte.kobweb.intellij.references.markdown.yaml

import com.intellij.patterns.PlatformPatterns
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiReference
import com.intellij.psi.PsiReferenceContributor
import com.intellij.psi.PsiReferenceProvider
import com.intellij.psi.PsiReferenceRegistrar
import com.intellij.util.ProcessingContext
import com.varabyte.kobweb.intellij.references.layout.LayoutPathReference
import com.varabyte.kobweb.intellij.util.kobweb.markdown.FrontMatterKey
import com.varabyte.kobweb.intellij.util.kobweb.markdown.yaml.isWritableKobwebFrontMatter
import org.jetbrains.yaml.psi.YAMLDocument
import org.jetbrains.yaml.psi.YAMLFile
import org.jetbrains.yaml.psi.YAMLKeyValue
import org.jetbrains.yaml.psi.YAMLScalar

/**
 * Adds a [LayoutPathReference] to the `layout` value in front matter, which Kobweb turns into a `@Layout` annotation
 * on the generated page.
 */
class FrontMatterLayoutReferenceContributor : PsiReferenceContributor() {
    override fun registerReferenceProviders(registrar: PsiReferenceRegistrar) {
        registrar.registerReferenceProvider(
            PlatformPatterns.psiElement(YAMLScalar::class.java),
            object : PsiReferenceProvider() {
                override fun getReferencesByElement(element: PsiElement, context: ProcessingContext): Array<PsiReference> {
                    val keyValue = element.parent as? YAMLKeyValue ?: return PsiReference.EMPTY_ARRAY
                    if (keyValue.keyText != FrontMatterKey.LAYOUT.text) return PsiReference.EMPTY_ARRAY
                    if (keyValue.parentMapping?.parent !is YAMLDocument) return PsiReference.EMPTY_ARRAY
                    val yamlFile = element.containingFile as? YAMLFile ?: return PsiReference.EMPTY_ARRAY
                    if (!yamlFile.isWritableKobwebFrontMatter()) return PsiReference.EMPTY_ARRAY

                    return arrayOf(LayoutPathReference(element))
                }
            }
        )
    }
}
