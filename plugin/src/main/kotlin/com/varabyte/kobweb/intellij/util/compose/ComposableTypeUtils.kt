package com.varabyte.kobweb.intellij.util.compose

import org.jetbrains.kotlin.analysis.api.types.KaFunctionType
import org.jetbrains.kotlin.analysis.api.types.KaType

/** Whether this is a function type annotated with `@Composable`, e.g. `@Composable () -> Unit`. */
val KaType.isComposableFunctionType: Boolean
    get() = this is KaFunctionType && COMPOSABLE_CLASS_ID in annotations
