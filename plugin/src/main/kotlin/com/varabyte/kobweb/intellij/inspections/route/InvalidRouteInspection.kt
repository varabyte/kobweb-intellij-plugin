package com.varabyte.kobweb.intellij.inspections.route

import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElementVisitor
import com.varabyte.kobweb.intellij.quickfixes.route.RemovePackageMappingQuickFix
import com.varabyte.kobweb.intellij.quickfixes.route.ReplaceRouteValueQuickFix
import com.varabyte.kobweb.intellij.util.kobweb.api.isRegisteredApiStream
import com.varabyte.kobweb.intellij.util.kobweb.api.mightBeApiStream
import com.varabyte.kobweb.intellij.util.kobweb.api.resolveApiRoute
import com.varabyte.kobweb.intellij.util.kobweb.api.resolveApiStreamRoute
import com.varabyte.kobweb.intellij.util.kobweb.isInWritableKobwebProject
import com.varabyte.kobweb.intellij.util.kobweb.layout.kobwebDisplayPath
import com.varabyte.kobweb.intellij.util.kobweb.route.DynamicRouteSegment
import com.varabyte.kobweb.intellij.util.kobweb.route.RouteKind
import com.varabyte.kobweb.intellij.util.kobweb.route.RouteValueProblem
import com.varabyte.kobweb.intellij.util.kobweb.route.displayValue
import com.varabyte.kobweb.intellij.util.kobweb.route.findDuplicatePackageMappings
import com.varabyte.kobweb.intellij.util.kobweb.route.findRootPackage
import com.varabyte.kobweb.intellij.util.kobweb.route.findRoute
import com.varabyte.kobweb.intellij.util.kobweb.route.findRouteAnnotation
import com.varabyte.kobweb.intellij.util.kobweb.route.hasDynamicSegments
import com.varabyte.kobweb.intellij.util.kobweb.route.packageMappingFqn
import com.varabyte.kobweb.intellij.util.kobweb.route.routeValueExpression
import com.varabyte.kobweb.intellij.util.kobweb.route.segments
import com.varabyte.kobweb.intellij.util.psi.ElementValue
import com.varabyte.kobweb.intellij.util.psi.isAnnotationOfType
import com.varabyte.kobweb.intellij.util.psi.unescapedText
import com.varabyte.kobweb.intellij.util.ux.UxGlobals
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.descriptors.annotations.AnnotationUseSiteTarget
import org.jetbrains.kotlin.name.isSubpackageOf
import org.jetbrains.kotlin.psi.KtAnnotationEntry
import org.jetbrains.kotlin.psi.KtCallableDeclaration
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtVisitorVoid

/**
 * Reports the routes of pages, API endpoints, and API streams that Kobweb rejects (e.g. a route override of "a//b" or
 * "{post"), or that it accepts but are probably mistakes (e.g. a package mapping with a slash in it).
 */
class InvalidRouteInspection : LocalInspectionTool() {
    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        if (!holder.file.isInWritableKobwebProject()) return KtVisitorVoid.EMPTY_VISITOR

        return object : KtVisitorVoid() {
            override fun visitAnnotationEntry(annotationEntry: KtAnnotationEntry) {
                super.visitAnnotationEntry(annotationEntry)
                if (annotationEntry.useSiteTarget?.getAnnotationUseSiteTarget() != AnnotationUseSiteTarget.FILE) return
                // Streams share their package mappings with API endpoints
                val kind = listOf(RouteKind.PAGE, RouteKind.API)
                    .firstOrNull { kind -> annotationEntry.isAnnotationOfType(kind.packageMappingFqn) }
                    ?: return
                checkPackageMapping(annotationEntry, kind)
            }

            override fun visitNamedFunction(function: KtNamedFunction) {
                super.visitNamedFunction(function)
                if (!function.isTopLevel) return
                // Streams are properties, so they're checked separately (see `visitProperty`)
                val kind = listOf(RouteKind.PAGE, RouteKind.API)
                    .firstOrNull { kind -> function.findRouteAnnotation(kind) != null }
                    ?: return
                checkDeclaration(function, kind)
            }

            override fun visitProperty(property: KtProperty) {
                super.visitProperty(property)
                // Analysis is expensive, so skip properties that obviously aren't streams
                if (!property.isTopLevel || !property.mightBeApiStream) return
                if (!analyze(property) { property.isRegisteredApiStream() }) return
                checkDeclaration(property, RouteKind.STREAM)
            }

            /**
             * Reports any problems with the route of this [declaration], e.g. one with an invalid route override, or
             * one that lives outside of the package its routes are relative to (e.g. the pages package).
             */
            private fun checkDeclaration(declaration: KtCallableDeclaration, kind: RouteKind) {
                // Streams don't need to have one, but can use it to override their route
                val annotation = declaration.findRouteAnnotation(kind)
                // If the route override isn't a string literal (e.g. it's a constant), we can't check it
                val routeOverrideExpr = annotation?.routeValueExpression
                if (annotation != null && annotation.valueArguments.isNotEmpty() && routeOverrideExpr == null) return
                // Kobweb treats blank overrides the same as no override
                val routeOverride = routeOverrideExpr?.let { expr ->
                    ElementValue.tryCreate(expr) { unescapedText.takeIf { it.isNotBlank() } }
                }

                if (routeOverride != null) {
                    RouteValueProblem.findIn(routeOverride.value).reportAll(holder, routeOverride)
                }

                val problemElement = routeOverrideExpr ?: annotation ?: declaration.nameIdentifier ?: declaration
                val rootPackage = declaration.findRootPackage(kind) ?: return
                val isAbsolute = routeOverride?.value?.startsWith('/') == true
                if (!isAbsolute && !declaration.containingKtFile.packageFqName.isSubpackageOf(rootPackage)) {
                    val messageKey = when (kind) {
                        RouteKind.PAGE -> "inspection.invalid.route.outside.pages.package.display.text"
                        RouteKind.API, RouteKind.STREAM -> "inspection.invalid.route.outside.api.package.display.text"
                    }
                    holder.registerProblem(
                        problemElement,
                        UxGlobals.textBundle.message(messageKey, rootPackage.asString()),
                        *listOfNotNull(routeOverride?.let { ReplaceRouteValueQuickFix("/${it.value}") }).toTypedArray(),
                    )
                    return
                }

                val route = when (kind) {
                    RouteKind.PAGE -> (declaration as? KtNamedFunction)?.findRoute()
                    RouteKind.API -> declaration.resolveApiRoute()
                    RouteKind.STREAM -> declaration.resolveApiStreamRoute()
                } ?: return
                when (kind) {
                    RouteKind.PAGE -> if (route.segments.first() == "api") {
                        holder.registerProblem(
                            problemElement,
                            UxGlobals.textBundle.message(
                                "inspection.invalid.route.reserved.api.display.text",
                                route.value,
                            ),
                        )
                    }
                    RouteKind.API -> {}
                    // Streams are looked up by their exact route, so there's no way to capture a dynamic value
                    RouteKind.STREAM -> if (route.hasDynamicSegments) {
                        holder.registerProblem(
                            problemElement,
                            UxGlobals.textBundle.message(
                                "inspection.invalid.route.stream.dynamic.display.text",
                                route.displayValue,
                            ),
                        )
                        return
                    }
                }

                // Dynamic values are read by name, so only one of each repeated name's values can be read. This is
                // easiest to hit by inferring the same name twice, e.g. `@Page("{}")` in "User.kt" under a package
                // "user" that's mapped to "{}"
                val repeatedNames = route.segments
                    .mapNotNull { segment -> DynamicRouteSegment.tryCreate(segment)?.name }
                    .groupingBy { it }.eachCount()
                    .filterValues { count -> count > 1 }.keys
                if (repeatedNames.isNotEmpty()) {
                    val messageKey = when (kind) {
                        RouteKind.PAGE -> "inspection.invalid.route.repeated.dynamic.names.display.text"
                        RouteKind.API, RouteKind.STREAM ->
                            "inspection.invalid.route.api.repeated.dynamic.names.display.text"
                    }
                    holder.registerProblem(
                        problemElement,
                        UxGlobals.textBundle.message(
                            messageKey,
                            route.displayValue,
                            repeatedNames.joinToString { "\"$it\"" },
                        ),
                    )
                }
            }

            /**
             * Reports any problems with this `@file:PackageMapping` annotation, which maps packages of the given [kind]
             * (i.e. pages, or API endpoints and streams, which each have their own annotation).
             */
            private fun checkPackageMapping(annotationEntry: KtAnnotationEntry, kind: RouteKind) {
                val packageMappingExpr = annotationEntry.routeValueExpression ?: return
                val packageMapping = ElementValue(packageMappingExpr) { unescapedText }
                // A blank package mapping, if allowed, would be destructive to the final route (unlike a blank route
                // override, which just means no override)
                if (packageMapping.value.isBlank()) {
                    holder.registerProblem(
                        packageMappingExpr,
                        UxGlobals.textBundle.message("inspection.invalid.route.package.mapping.blank.display.text"),
                        RemovePackageMappingQuickFix(),
                    )
                    return
                }

                val duplicates = annotationEntry.findDuplicatePackageMappings(kind)
                if (duplicates.isNotEmpty()) {
                    holder.registerProblem(
                        annotationEntry,
                        UxGlobals.textBundle.message(
                            "inspection.invalid.route.package.mapping.duplicate.display.text",
                            annotationEntry.containingKtFile.packageFqName.asString(),
                            duplicates.joinToString { "\"${it.containingKtFile.kobwebDisplayPath}\"" },
                        ),
                        RemovePackageMappingQuickFix(),
                    )
                }

                RouteValueProblem.findIn(packageMapping.value, RouteValueProblem.PACKAGE_MAPPING_CONSTRAINTS)
                    .reportAll(holder, packageMapping)

                val rootPackage = annotationEntry.findRootPackage(kind) ?: return
                if (!annotationEntry.containingKtFile.packageFqName.isSubpackageOf(rootPackage)) {
                    val messageKey = when (kind) {
                        RouteKind.PAGE -> "inspection.invalid.route.package.mapping.outside.pages.package.display.text"
                        RouteKind.API, RouteKind.STREAM ->
                            "inspection.invalid.route.package.mapping.outside.api.package.display.text"
                    }
                    holder.registerProblem(
                        annotationEntry,
                        UxGlobals.textBundle.message(messageKey, rootPackage.asString()),
                    )
                }
            }
        }
    }
}
