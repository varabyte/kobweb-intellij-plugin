package com.varabyte.kobweb.intellij.util.kobweb.markdown

/**
 * A front matter key that Kobweb reads itself. Any other key is user data.
 *
 * This mirrors `FrontMatterData.Keys` in Kobweb's `KotlinRenderer`.
 *
 * @property text The key as it's written in front matter.
 * @property valueType The kind of value Kobweb expects for this key.
 */
enum class FrontMatterKey(val text: String, val valueType: ValueType) {
    ROOT("root", ValueType.STRING),
    LAYOUT("layout", ValueType.STRING),
    FUN_NAME("funName", ValueType.STRING),
    ROUTE_OVERRIDE("routeOverride", ValueType.STRING),
    IMPORTS("imports", ValueType.STRING_LIST);

    companion object {
        fun fromText(text: String): FrontMatterKey? = entries.find { it.text == text }
    }

    enum class ValueType { STRING, STRING_LIST }
}
