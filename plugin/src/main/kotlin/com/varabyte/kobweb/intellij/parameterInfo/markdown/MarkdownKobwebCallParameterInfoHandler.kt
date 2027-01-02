package com.varabyte.kobweb.intellij.parameterInfo.markdown

import com.intellij.codeInsight.CodeInsightBundle
import com.intellij.lang.parameterInfo.CreateParameterInfoContext
import com.intellij.lang.parameterInfo.ParameterInfoHandler
import com.intellij.lang.parameterInfo.ParameterInfoUIContext
import com.intellij.lang.parameterInfo.UpdateParameterInfoContext
import com.intellij.psi.PsiFile
import com.intellij.psi.util.parentOfType
import com.varabyte.kobweb.intellij.references.markdown.MarkdownKobwebCallReference
import com.varabyte.kobweb.intellij.util.compose.isComposableFunctionType
import com.varabyte.kobweb.intellij.util.kobweb.markdown.MarkdownKobwebCallOccurrence
import com.varabyte.kobweb.intellij.util.kobweb.markdown.findKobwebCallOccurrences
import com.varabyte.kobweb.intellij.util.kobweb.markdown.segmentRanges
import org.intellij.plugins.markdown.lang.psi.impl.MarkdownParagraph
import org.jetbrains.kotlin.analysis.api.KaExperimentalApi
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.renderer.types.impl.KaTypeRendererForSource
import org.jetbrains.kotlin.analysis.api.symbols.KaValueParameterSymbol
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.types.Variance

/**
 * Shows the parameters of the function a Kobweb call points at while the caret is inside its parentheses, e.g. in
 * `{{{ .components.widgets.Button("Hi", <caret>) }}}`.
 */
class MarkdownKobwebCallParameterInfoHandler :
    ParameterInfoHandler<MarkdownParagraph, MarkdownKobwebCallParameterInfoHandler.Overload> {

    /** One overload of the called function, as shown in a row of the popup. */
    class Overload(private val allParameters: List<Parameter>) {
        /**
         * Whether the call passes its Markdown content to the last parameter (if that's a composable lambda), so the
         * popup can leave it out.
         */
        var isContentProvided = false

        /** The parameter to highlight for the argument at the caret, or -1 if none. */
        var highlightedIndex = -1

        val parameters: List<Parameter>
            get() {
                val hasContentParameter = allParameters.lastOrNull()?.isComposableLambda == true
                return if (hasContentParameter && isContentProvided) allParameters.dropLast(1) else allParameters
            }
    }

    class Parameter private constructor(
        val name: String,
        val isVararg: Boolean,
        val isComposableLambda: Boolean,
        val text: String,
    ) {
        companion object {
            @OptIn(KaExperimentalApi::class)
            context(kaSession: KaSession)
            fun from(symbol: KaValueParameterSymbol): Parameter = with(kaSession) {
                val name = symbol.name.asString()
                val type = symbol.returnType
                val defaultText = if (symbol.hasDefaultValue) {
                    // Library code has no source for its default values
                    " = " + ((symbol.psi as? KtParameter)?.defaultValue?.text ?: "...")
                } else {
                    ""
                }
                val vararg = if (symbol.isVararg) "vararg " else ""
                val typeText = type.render(KaTypeRendererForSource.WITH_SHORT_NAMES, Variance.INVARIANT)
                Parameter(
                    name,
                    symbol.isVararg,
                    isComposableLambda = type.isComposableFunctionType,
                    text = "$vararg$name: $typeText$defaultText",
                )
            }
        }
    }

    override fun findElementForParameterInfo(context: CreateParameterInfoContext): MarkdownParagraph? {
        val target = findTarget(context.file, context.offset) ?: return null
        val reference = MarkdownKobwebCallReference(
            target.paragraph,
            target.occurrence,
            target.occurrence.segmentRanges.lastIndex,
        )
        val functions = reference.multiResolve(false).mapNotNull { it.element as? KtNamedFunction }
        if (functions.isEmpty()) return null
        context.itemsToShow = functions.map { it.toOverload() }.toTypedArray()
        return target.paragraph
    }

    override fun showParameterInfo(element: MarkdownParagraph, context: CreateParameterInfoContext) {
        val target = findTarget(context.file, context.offset) ?: return
        context.showHint(element, target.argumentListStart, this)
    }

    override fun findElementForUpdatingParameterInfo(context: UpdateParameterInfoContext): MarkdownParagraph? {
        val target = findTarget(context.file, context.offset) ?: return null
        // The caret moved into a different call, whose overloads aren't the ones shown
        if (target.argumentListStart != context.parameterListStart) return null
        return target.paragraph
    }

    override fun processFoundElementForUpdatingParameterInfo(
        parameterOwner: MarkdownParagraph?,
        context: UpdateParameterInfoContext,
    ) {
        // Typing in a paragraph can reparse it into a new element, and the popup closes if its owner isn't the
        // element found for the update, so prevent that from happening
        if (parameterOwner != null) context.parameterOwner = parameterOwner
    }

    override fun updateParameterInfo(paragraph: MarkdownParagraph, context: UpdateParameterInfoContext) {
        val target = findTarget(context.file, context.offset) ?: return context.removeHint()
        val argument = target.argument
        for (overload in context.objectsToView.filterIsInstance<Overload>()) {
            // Checked on every update, as closing the line with `}}}` turns the call into a single-line one, whose
            // content lambda is left for the caller to pass
            overload.isContentProvided = target.occurrence.call.isMultiline
            val parameters = overload.parameters
            overload.highlightedIndex = when {
                argument.name != null -> parameters.indexOfFirst { it.name == argument.name }
                argument.index < parameters.size -> argument.index
                parameters.lastOrNull()?.isVararg == true -> parameters.lastIndex
                else -> -1
            }
        }
        context.setCurrentParameter(argument.index)
    }

    override fun updateUI(overload: Overload, context: ParameterInfoUIContext) {
        val parameters = overload.parameters
        if (parameters.isEmpty()) {
            context.setupUIComponentPresentation(
                CodeInsightBundle.message("parameter.info.no.parameters"),
                -1,
                -1,
                /* isDisabled = */ false,
                /* strikeout = */ false,
                /* isDisabledBeforeHighlight = */ false,
                context.defaultParameterColor,
            )
            return
        }

        val separator = ", "
        val highlighted = parameters.getOrNull(overload.highlightedIndex)
        val highlightStart = parameters.take(overload.highlightedIndex.coerceAtLeast(0))
            .sumOf { it.text.length + separator.length }
        context.setupUIComponentPresentation(
            parameters.joinToString(separator) { it.text },
            if (highlighted != null) highlightStart else -1,
            if (highlighted != null) highlightStart + highlighted.text.length else -1,
            /* isDisabled = */ false,
            /* strikeout = */ false,
            /* isDisabledBeforeHighlight = */ false,
            context.defaultParameterColor,
        )
    }
}

/** A Kobweb call whose argument list holds the caret. */
private class Target(
    val paragraph: MarkdownParagraph,
    val occurrence: MarkdownKobwebCallOccurrence,
    /** Where the arguments start in the file, right after the opening parenthesis. */
    val argumentListStart: Int,
    val argument: ArgumentPosition,
)

/**
 * Where the caret is among a call's arguments.
 *
 * @property index How many arguments come before the caret's.
 * @property name The argument's name if it's a named argument, e.g. `label` in `label = "Hi"`.
 */
private class ArgumentPosition(val index: Int, val name: String?)

private fun findTarget(file: PsiFile, offset: Int): Target? {
    // Look before the caret, as at the end of a line, the element at the caret is a line break outside the paragraph
    val element = file.findElementAt(offset - 1) ?: file.findElementAt(offset) ?: return null
    val paragraph = element.parentOfType<MarkdownParagraph>(withSelf = true) ?: return null
    val text = paragraph.text
    val offsetInParagraph = offset - paragraph.textRange.startOffset
    for (occurrence in paragraph.findKobwebCallOccurrences(allowIncomplete = true)) {
        val nameEnd = occurrence.segmentRanges.last().endOffset
        val openParen = text.findOpenParen(nameEnd) ?: continue
        if (offsetInParagraph <= openParen) continue
        val argument = text.findArgumentPosition(openParen + 1, offsetInParagraph) ?: continue
        return Target(paragraph, occurrence, paragraph.textRange.startOffset + openParen + 1, argument)
    }
    return null
}

/** Returns where the argument list opens after a call's name ending at [nameEnd], skipping type arguments. */
private fun String.findOpenParen(nameEnd: Int): Int? {
    var i = nameEnd
    if (getOrNull(i) == '<') {
        var depth = 0
        while (i < length) {
            when (this[i]) {
                '<' -> depth++
                '>' -> if (--depth == 0) break
                '\n' -> return null
            }
            i++
        }
        i++
    }
    return i.takeIf { getOrNull(it) == '(' }
}

/**
 * Returns where [caret] is among the arguments starting at [argumentsStart], or null if the argument list closes
 * before it.
 */
private fun String.findArgumentPosition(argumentsStart: Int, caret: Int): ArgumentPosition? {
    var index = 0
    var argumentStart = argumentsStart
    var depth = 0
    var i = argumentsStart
    while (i < caret) {
        when (val c = this[i]) {
            '(', '[', '{' -> depth++
            ')', ']', '}' -> if (--depth < 0) return null
            // Kobweb only reads a call's first line
            '\n' -> return null
            '"', '\'' -> {
                // Skip over the literal, so brackets and commas inside it don't count
                i++
                while (i < caret && this[i] != c) {
                    if (this[i] == '\\') i++
                    i++
                }
            }
            ',' -> if (depth == 0) {
                index++
                argumentStart = i + 1
            }
        }
        i++
    }

    val argumentText = substring(argumentStart, caret).trimStart()
    val name = argumentText.takeWhile { it.isLetterOrDigit() || it == '_' }
    val afterName = argumentText.substring(name.length).trimStart()
    val isNamed = name.isNotEmpty() && afterName.startsWith('=') && !afterName.startsWith("==")
    return ArgumentPosition(index, name.takeIf { isNamed })
}

private fun KtNamedFunction.toOverload(): MarkdownKobwebCallParameterInfoHandler.Overload = analyze(this) {
    MarkdownKobwebCallParameterInfoHandler.Overload(
        symbol.valueParameters.map { MarkdownKobwebCallParameterInfoHandler.Parameter.from(it) }
    )
}
