package com.varabyte.kobweb.intellij.references.markdown.yaml

import com.intellij.patterns.PlatformPatterns
import com.intellij.psi.ElementManipulators
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiReference
import com.intellij.psi.PsiReferenceContributor
import com.intellij.psi.PsiReferenceProvider
import com.intellij.psi.PsiReferenceRegistrar
import com.intellij.util.ProcessingContext
import com.varabyte.kobweb.intellij.util.kobweb.markdown.FrontMatterKey
import com.varabyte.kobweb.intellij.util.kobweb.markdown.MarkdownImport
import com.varabyte.kobweb.intellij.util.kobweb.markdown.yaml.isWritableKobwebFrontMatter
import com.varabyte.kobweb.intellij.util.kobweb.segmentRanges
import org.jetbrains.yaml.psi.YAMLDocument
import org.jetbrains.yaml.psi.YAMLFile
import org.jetbrains.yaml.psi.YAMLKeyValue
import org.jetbrains.yaml.psi.YAMLScalar
import org.jetbrains.yaml.psi.YAMLSequence
import org.jetbrains.yaml.psi.YAMLSequenceItem

/**
 * Adds a [MarkdownImportReference] to each segment of each `imports` entry in front matter.
 */
class FrontMatterImportReferenceContributor : PsiReferenceContributor() {
    override fun registerReferenceProviders(registrar: PsiReferenceRegistrar) {
        registrar.registerReferenceProvider(
            PlatformPatterns.psiElement(YAMLScalar::class.java),
            object : PsiReferenceProvider() {
                override fun getReferencesByElement(element: PsiElement, context: ProcessingContext): Array<PsiReference> {
                    val item = element.parent as? YAMLSequenceItem ?: return PsiReference.EMPTY_ARRAY
                    val keyValue = (item.parent as? YAMLSequence)?.parent as? YAMLKeyValue
                        ?: return PsiReference.EMPTY_ARRAY
                    if (keyValue.keyText != FrontMatterKey.IMPORTS.text) return PsiReference.EMPTY_ARRAY
                    if (keyValue.parentMapping?.parent !is YAMLDocument) return PsiReference.EMPTY_ARRAY
                    val yamlFile = element.containingFile as? YAMLFile ?: return PsiReference.EMPTY_ARRAY
                    if (!yamlFile.isWritableKobwebFrontMatter()) return PsiReference.EMPTY_ARRAY

                    val import = MarkdownImport(ElementManipulators.getValueText(element))
                    return import.path.segmentRanges.indices
                        .map { segmentIndex -> MarkdownImportReference(element, import, segmentIndex) }
                        .toTypedArray()
                }
            }
        )
    }
}
