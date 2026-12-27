package com.varabyte.kobweb.intellij.findUsages.route

import org.jetbrains.kotlin.idea.KotlinFileType
import org.jetbrains.kotlin.psi.KtStringTemplateExpression

/**
 * When finding usages of a page, include the Kotlin strings that lead to it, e.g. `Link("/blog/post")`.
 */
class KotlinPageRouteUsageSearcher : PageRouteUsageSearcher<KtStringTemplateExpression>(
    KotlinFileType.INSTANCE,
    KtStringTemplateExpression::class.java,
)
