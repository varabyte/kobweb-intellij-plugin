@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.inspections.route

import com.varabyte.kobweb.intellij.test.fixtures.KobwebFullStackTestCase
import org.jetbrains.kotlin.analysis.api.permissions.KaAllowAnalysisOnEdt
import org.jetbrains.kotlin.analysis.api.permissions.allowAnalysisOnEdt

class ApiDynamicParamLookupInspectionTest : KobwebFullStackTestCase() {
    @OptIn(KaAllowAnalysisOnEdt::class)
    fun testDynamicParamsLookupsOfKnownKeysAreFlagged() = runProjectTest {
        configureByText(
            Platform.Jvm,
            "api/users/Post.kt",
            """
            package $TEST_GROUP.api.users

            import com.varabyte.kobweb.api.Api
            import com.varabyte.kobweb.api.ApiContext

            @Api("{user}/posts/{post}")
            suspend fun post(ctx: ApiContext) {
                ctx.req.dynamicParams<weak_warning descr="This route always has a value for \"post\", so getValue can read it without handling a missing value.">["post"]</weak_warning>
                ctx.req.dynamicParams.getValue("post")
            }
            """.trimIndent()
        )
        myFixture.enableInspections(DynamicParamLookupInspection())
        allowAnalysisOnEdt { myFixture.checkHighlighting() }
    }

    @OptIn(KaAllowAnalysisOnEdt::class)
    fun testParamsLookupsOfKnownKeysAreFlagged() = runProjectTest {
        configureByText(
            Platform.Jvm,
            "api/users/Post.kt",
            """
            package $TEST_GROUP.api.users

            import com.varabyte.kobweb.api.Api
            import com.varabyte.kobweb.api.ApiContext

            @Api("{user}/posts/{post}")
            suspend fun post(ctx: ApiContext) {
                ctx.req.params<weak_warning descr="\"post\" is a dynamic segment of this route, so you can use dynamicParams.getValue to safely read it instead.">["post"]</weak_warning>
            }
            """.trimIndent()
        )
        myFixture.enableInspections(DynamicParamLookupInspection())
        allowAnalysisOnEdt { myFixture.checkHighlighting() }
    }
}
