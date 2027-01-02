package com.varabyte.kobweb.intellij.util.kobweb.markdown

import com.intellij.openapi.project.Project
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiErrorElement
import com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.analysis.api.KaExperimentalApi
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.components.KaDiagnosticCheckerFilter
import org.jetbrains.kotlin.analysis.api.diagnostics.KaSeverity
import org.jetbrains.kotlin.analysis.api.projectStructure.KaModule
import org.jetbrains.kotlin.analysis.api.projectStructure.contextModule
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtPsiFactory

/**
 * An in-memory Kotlin file for converting a Markdown call into actual Kotlin code that we can test.
 *
 * In this way, we can analyze any issues this file finds -- the same errors that building the page would -- and
 * surface them to the user.
 */
class MarkdownKobwebCallCheckFile private constructor(val file: KtFile, private val spans: List<CallSpan>) {
    companion object {
        /**
         * @param importDirectives The imports of the generated page, e.g. `import com.example.widgets.*`.
         * @param module The module the Markdown file belongs to, for resolving the calls.
         */
        @OptIn(KaExperimentalApi::class)
        fun create(
            project: Project,
            module: KaModule,
            call: Call,
            importDirectives: List<String>,
        ): MarkdownKobwebCallCheckFile {
            val spans = mutableListOf<CallSpan>()
            val text = buildString {
                appendLine("import androidx.compose.runtime.*")
                importDirectives.forEach(::appendLine)
                appendLine()
                appendLine("@Composable")
                appendLine("private fun checkKobwebCall() {")
                appendCall(call, indent = "    ", spans)
                appendLine("}")
            }
            val file = KtPsiFactory(project).createFile("KobwebCall.kt", text)
            file.contextModule = module
            return MarkdownKobwebCallCheckFile(file, spans)
        }

        /**
         * Returns the message of a syntax error in [call] on its own (ignoring its children), or null if there's none.
         *
         * Nested calls are only put into a check file if they parse, as a syntax error can confuse the parser about
         * where the calls after it start.
         */
        fun findSyntaxError(project: Project, call: Call): String? {
            val text = buildString {
                appendLine("fun checkKobwebCall() {")
                appendCall(Call(call.qualifiedName, call.argumentsText, call.wrapsContent), "    ", mutableListOf())
                appendLine("}")
            }
            val file = KtPsiFactory(project).createFile("KobwebCall.kt", text)
            return PsiTreeUtil.findChildOfType(file, PsiErrorElement::class.java)?.errorDescription
        }

        private fun StringBuilder.appendCall(call: Call, indent: String, spans: MutableList<CallSpan>) {
            append(indent)
            val start = length
            append(call.qualifiedName)
            val argumentsRange = TextRange.from(length, call.argumentsText.length)
            append(call.argumentsText)
            if (call.wrapsContent) {
                appendLine(" {")
                call.children.forEach { appendCall(it, "$indent    ", spans) }
                append("$indent}")
            } else if ((call.qualifiedName + call.argumentsText).last().let { it.isLetterOrDigit() || it == '>' }) {
                append("()")
            }
            spans += CallSpan(call, TextRange(start, length), argumentsRange)
            appendLine()
        }
    }

    /**
     * A call to check, as Kobweb would write it into the generated page.
     *
     * @property qualifiedName The called function's fully qualified name.
     * @property argumentsText Everything after the call's name in the Markdown, e.g. `("Hi")`.
     * @property wrapsContent Whether the call wraps Markdown content, which Kobweb passes as a trailing lambda.
     * @property children The calls in the content, which run inside that lambda.
     */
    class Call(
        val qualifiedName: String,
        val argumentsText: String,
        val wrapsContent: Boolean,
        val children: List<Call> = emptyList(),
    )

    /**
     * @property rangeInArguments Where the error is within the call's [Call.argumentsText], or null if it's elsewhere
     *   in the call, e.g. on its name or on the `()` that Kobweb adds to a bare name.
     */
    class Error(val call: Call, val rangeInArguments: TextRange?, val message: String)

    private class CallSpan(val call: Call, val range: TextRange, val argumentsRange: TextRange)

    /**
     * Returns the errors that building [file] would report.
     *
     * Each error gets associated with the nested call it is found in. For example, in `Card { Badge(5) }`, a type
     * mismatch on `5` is associated with `Badge`, not `Card`.
     *
     * This method must be called inside an `analyze(file)` block.
     */
    context(kaSession: KaSession)
    fun findErrors(): List<Error> = with(kaSession) {
        file.collectDiagnostics(KaDiagnosticCheckerFilter.ONLY_COMMON_CHECKERS)
            .filter { it.severity == KaSeverity.ERROR }
            .flatMap { diagnostic ->
                diagnostic.textRanges.mapNotNull { range ->
                    val span = spans.filter { it.range.contains(range) }.minByOrNull { it.range.length }
                        ?: return@mapNotNull null
                    val isInArguments = span.argumentsRange.contains(range)
                    // Outside the arguments, unresolved names are reported without this file, and an unresolved
                    // receiver can come from the parts of the page that aren't mirrored (e.g. Kobweb's own wrappers)
                    if (!isInArguments && diagnostic.factoryName.startsWith("UNRESOLVED_REFERENCE")) {
                        return@mapNotNull null
                    }
                    val rangeInArguments = range.takeIf { isInArguments }?.shiftLeft(span.argumentsRange.startOffset)
                    Error(span.call, rangeInArguments, diagnostic.defaultMessage)
                }
            }
    }
}
