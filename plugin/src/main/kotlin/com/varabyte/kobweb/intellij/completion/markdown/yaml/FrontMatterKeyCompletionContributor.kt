package com.varabyte.kobweb.intellij.completion.markdown.yaml

import com.intellij.codeInsight.completion.CompletionContributor
import com.intellij.codeInsight.completion.CompletionParameters
import com.intellij.codeInsight.completion.CompletionProvider
import com.intellij.codeInsight.completion.CompletionResultSet
import com.intellij.codeInsight.completion.CompletionType
import com.intellij.codeInsight.completion.InsertHandler
import com.intellij.codeInsight.completion.InsertionContext
import com.intellij.codeInsight.lookup.LookupElement
import com.intellij.codeInsight.lookup.LookupElementBuilder
import com.intellij.patterns.PlatformPatterns
import com.intellij.psi.PsiElement
import com.intellij.util.ProcessingContext
import com.varabyte.kobweb.intellij.util.kobweb.markdown.FrontMatterKey
import com.varabyte.kobweb.intellij.util.kobweb.markdown.yaml.isWritableKobwebFrontMatter
import org.jetbrains.yaml.YAMLTokenTypes
import org.jetbrains.yaml.psi.YAMLDocument
import org.jetbrains.yaml.psi.YAMLFile
import org.jetbrains.yaml.psi.YAMLKeyValue
import org.jetbrains.yaml.psi.YAMLMapping
import org.jetbrains.yaml.psi.YAMLScalar

/** Whether Kobweb still reads this key only for older sites, so we don't want to auto-suggest it. */
internal val FrontMatterKey.isLegacy get() = this == FrontMatterKey.ROOT

private val SUGGESTED_KEYS = FrontMatterKey.entries.filterNot { it.isLegacy }.map { it.text }

/**
 * Suggests the keys that Kobweb reads in front matter, skipping the ones that are already set.
 */
class FrontMatterKeyCompletionContributor : CompletionContributor() {
    init {
        extend(CompletionType.BASIC, PlatformPatterns.psiElement(), FrontMatterKeyCompletionProvider)
    }
}

private object FrontMatterKeyCompletionProvider : CompletionProvider<CompletionParameters>() {
    override fun addCompletions(
        parameters: CompletionParameters,
        context: ProcessingContext,
        result: CompletionResultSet,
    ) {
        if (!parameters.position.isAtTopLevelKey()) return

        val yamlFile = parameters.position.containingFile as? YAMLFile ?: return
        if (!yamlFile.isWritableKobwebFrontMatter()) return

        val existingKeys = yamlFile.documents
            .mapNotNull { it.topLevelValue as? YAMLMapping }
            .flatMap { mapping -> mapping.keyValues.map { it.keyText } }
            .toSet()
        (SUGGESTED_KEYS - existingKeys).forEach { key ->
            result.addElement(LookupElementBuilder.create(key).withInsertHandler(ColonInsertHandler))
        }
    }

    /**
     * Returns true if this leaf is where a top-level key goes, either an existing key or text on a line of its own,
     * which YAML parses as a plain value until a colon follows.
     */
    private fun PsiElement.isAtTopLevelKey(): Boolean {
        val parent = parent
        return when {
            node.elementType == YAMLTokenTypes.SCALAR_KEY -> {
                (parent as? YAMLKeyValue)?.parentMapping?.parent is YAMLDocument
            }
            parent is YAMLScalar && '\n' !in parent.text -> {
                val container = parent.parent
                container is YAMLDocument || (container is YAMLMapping && container.parent is YAMLDocument)
            }
            else -> false
        }
    }
}

/** Adds ": " after the key, unless a colon is already there. */
private object ColonInsertHandler : InsertHandler<LookupElement> {
    override fun handleInsert(context: InsertionContext, item: LookupElement) {
        val offset = context.tailOffset
        if (context.document.charsSequence.getOrNull(offset) == ':') return
        context.document.insertString(offset, ": ")
        context.editor.caretModel.moveToOffset(offset + 2)
    }
}
