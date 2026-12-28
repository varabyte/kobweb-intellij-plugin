package com.varabyte.kobweb.intellij.util.psi

import com.intellij.psi.PsiElement

/**
 * An element tied together with a clear text value derived from in it.
 *
 * Passing the two around together means the value is only read once, and that code given both can count on them to
 * match.
 *
 * @param readValue Reads the value from [element]. This will be called exactly once.
 */
class ElementValue<out T : PsiElement>(val element: T, readValue: T.() -> String) {
    companion object {
        /**
         * Returns the [element] and its value, or null if [readValue] returns null, e.g. for a blank value that
         * callers should skip.
         */
        fun <T : PsiElement> tryCreate(element: T, readValue: T.() -> String?): ElementValue<T>? {
            val value = element.readValue() ?: return null
            return ElementValue(element) { value }
        }
    }

    val value: String = element.readValue()
}
