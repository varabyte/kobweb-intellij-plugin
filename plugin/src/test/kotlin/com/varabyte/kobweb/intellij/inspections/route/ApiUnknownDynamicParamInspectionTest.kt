@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.inspections.route

import com.varabyte.kobweb.intellij.test.fixtures.KobwebFullStackTestCase
import org.jetbrains.kotlin.analysis.api.permissions.KaAllowAnalysisOnEdt
import org.jetbrains.kotlin.analysis.api.permissions.allowAnalysisOnEdt

class ApiUnknownDynamicParamInspectionTest : KobwebFullStackTestCase() {
    @OptIn(KaAllowAnalysisOnEdt::class)
    fun testUnknownDynamicParamsAreFlagged() = runProjectTest {
        configureByText(
            Platform.Jvm,
            "api/users/Post.kt",
            """
            package $TEST_GROUP.api.users

            import com.varabyte.kobweb.api.Api
            import com.varabyte.kobweb.api.ApiContext

            @Api("{user}/posts/{post}")
            suspend fun post(ctx: ApiContext) {
                ctx.req.dynamicParams["post"]
                ctx.req.dynamicParams["<warning descr="This route (\"/api/users/{user}/posts/{post}\") has no dynamic segment named \"pots\".">pots</warning>"]
                ctx.req.dynamicParams.getValue("<error descr="This route (\"/api/users/{user}/posts/{post}\") has no dynamic segment named \"id\".">id</error>")
            }
            """.trimIndent()
        )
        myFixture.enableInspections(UnknownDynamicParamInspection())
        allowAnalysisOnEdt { myFixture.checkHighlighting() }
    }
}
