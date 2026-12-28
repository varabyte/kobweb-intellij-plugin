package com.varabyte.kobweb.intellij.inspections.route

import com.intellij.codeInsight.intention.PriorityAction
import com.intellij.codeInspection.LocalQuickFix
import com.intellij.codeInspection.ProblemHighlightType
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.ElementManipulator
import com.intellij.psi.ElementManipulators
import com.intellij.psi.PsiElement
import com.varabyte.kobweb.intellij.quickfixes.route.ReplaceRouteValueQuickFix
import com.varabyte.kobweb.intellij.util.kobweb.route.DynamicRouteSegment
import com.varabyte.kobweb.intellij.util.kobweb.route.RouteValueProblem
import com.varabyte.kobweb.intellij.util.psi.ElementValue
import com.varabyte.kobweb.intellij.util.ux.UxGlobals

/**
 * Reports each of these problems with [routeValue] into [holder], along with quick fixes when possible.
 *
 * Problems are highlighted inside the value's element, and quick fixes replace its content, both through its
 * [ElementManipulator].
 */
fun List<RouteValueProblem>.reportAll(holder: ProblemsHolder, routeValue: ElementValue<PsiElement>) {
    val problems = this
    val valueElement = routeValue.element
    val value = routeValue.value
    val valueRange = ElementManipulators.getValueTextRange(valueElement)
    // Problem ranges are within the (decoded) value, so they only line up with the element's text if it doesn't
    // contain escape sequences, e.g. "\u003F" for "?". Otherwise, just highlight the whole value. (Escape sequences
    // are always longer than the characters they stand for, so if they're present, the lengths differ.)
    val hasEscapes = valueRange.length != value.length

    for (problem in problems) {
        val segment = problem.range.substring(value)
        val (message, fixes) = when (problem.kind) {
            RouteValueProblem.Kind.MISPLACED_INFERRED_SEGMENT ->
                UxGlobals.textBundle.message("inspection.invalid.route.misplaced.inferred.display.text") to emptyList()

            RouteValueProblem.Kind.MISPLACED_CATCH_ALL_OR_OPTIONAL_SEGMENT ->
                UxGlobals.textBundle.message("inspection.invalid.route.misplaced.catch.all.or.optional.display.text") to
                    emptyList()

            RouteValueProblem.Kind.MALFORMED_DYNAMIC_SEGMENT ->
                UxGlobals.textBundle.message("inspection.invalid.route.malformed.display.text", segment) to
                    listOfNotNull(problem.guessFix(value))

            RouteValueProblem.Kind.STRAY_CURLY_BRACES ->
                UxGlobals.textBundle.message("inspection.invalid.route.stray.curly.braces.display.text", segment) to
                    listOfNotNull(
                        problem.guessFix(value),
                        // Less likely than a typo in a dynamic segment, which is what the braces suggest
                        ReplaceRouteValueQuickFix(
                            value.percentEncodeInvalidCharacters(),
                            PriorityAction.Priority.LOW,
                        ),
                    )

            RouteValueProblem.Kind.DOT_SEGMENT ->
                UxGlobals.textBundle.message("inspection.invalid.route.dot.segment.display.text", segment) to
                    emptyList()

            RouteValueProblem.Kind.EMPTY_SEGMENT ->
                UxGlobals.textBundle.message("inspection.invalid.route.empty.segment.display.text") to
                    listOf(ReplaceRouteValueQuickFix(value.replace(Regex("/{2,}"), "/")))

            RouteValueProblem.Kind.INVALID_CHARACTER -> {
                val chars = RouteValueProblem.findInvalidCharacters(segment)
                UxGlobals.textBundle.message(
                    "inspection.invalid.route.invalid.character.display.text",
                    segment,
                    chars.joinToString { char -> "${char.describe()} (`${char.percentEncode()}`)" },
                ) to listOf(ReplaceRouteValueQuickFix(value.percentEncodeInvalidCharacters()))
            }

            RouteValueProblem.Kind.MULTIPLE_SEGMENTS ->
                UxGlobals.textBundle.message("inspection.invalid.route.package.mapping.slash.display.text") to emptyList()
        }

        holder.registerProblem(
            valueElement,
            message,
            if (problem.isError) ProblemHighlightType.GENERIC_ERROR_OR_WARNING else ProblemHighlightType.WARNING,
            if (hasEscapes) valueRange else problem.range.shiftRight(valueRange.startOffset),
            *fixes.toTypedArray<LocalQuickFix>(),
        )
    }
}

private fun String.describe() = when {
    this == " " -> "a space"
    length == 1 && single().let { it.isWhitespace() || it.isISOControl() } -> "U+%04X".format(single().code)
    else -> "`$this`"
}

private fun String.percentEncode() = toByteArray(Charsets.UTF_8).joinToString("") { "%%%02X".format(it) }

/**
 * Returns this value with every character that can't be part of a URL path replaced by its percent-encoding,
 * including curly braces outside of dynamic segments.
 */
private fun String.percentEncodeInvalidCharacters(): String {
    return split('/').joinToString("/") { segment ->
        // Dynamic segment names never appear in the URL, so they can contain anything
        if (DynamicRouteSegment.tryCreate(segment) != null) return@joinToString segment
        (RouteValueProblem.findInvalidCharacters(segment) + listOf("{", "}"))
            .fold(segment) { encoded, char -> encoded.replace(char, char.percentEncode()) }
    }
}

/**
 * Returns a fix that replaces this problem's segment with the dynamic segment it was probably meant to be, e.g.
 * "{post}" for "{post" or "{...rest}" for "{rest...}", or null if there's no clear guess.
 */
private fun RouteValueProblem.guessFix(value: String): ReplaceRouteValueQuickFix? {
    val segment = range.substring(value)
    val guess = when {
        segment.startsWith('{') && '}' !in segment -> "$segment}"
        segment.endsWith('}') && '{' !in segment -> "{$segment"
        else -> DynamicRouteSegment.tryCreate(segment)
            // A catch-all's "..." goes at the start of its name, not the end
            ?.takeIf { dynamicSegment -> !dynamicSegment.isCatchAll && dynamicSegment.name.endsWith("...") }
            ?.let { dynamicSegment ->
                "{..." + dynamicSegment.name.removeSuffix("...") + (if (dynamicSegment.isOptional) "?" else "") + "}"
            }
    }
    // On its own, a segment is the last one in the route, so only problems with the segment itself are reported
    return guess
        ?.takeIf { RouteValueProblem.findIn(it).isEmpty() }
        ?.let { ReplaceRouteValueQuickFix(range.replace(value, it)) }
}
