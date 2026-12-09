package com.varabyte.kobweb.intellij.intentions

import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase
import com.varabyte.kobweb.intellij.test.util.checkResultAndHighlight
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*
import org.intellij.lang.annotations.Language

private const val TEST_FILE_NAME = "KobwebIntentionTest.kt"

abstract class KobwebIntentionTestBase : KobwebApplicationTestCase() {
    protected abstract val intentionFamilyName: String

    protected fun doTest(
        @Language("kotlin") before: String,
        @Language("kotlin") after: String,
    ) {
        val intentionFamily = this@KobwebIntentionTestBase.intentionFamilyName
        myFixture.configureByText(TEST_FILE_NAME, before)
        myFixture.checkHighlighting()
        val intention = myFixture.availableIntentions.firstOrNull { it.familyName == intentionFamily }
            ?: error("Intention \"$intentionFamily\" was not available for code:\n\n$before")
        myFixture.launchAction(intention)
        myFixture.checkResultAndHighlight(after)
    }

    protected fun assertIntentionNotAvailable(
        @Language("kotlin") code: String,
    ) {
        val intentionFamily = this@KobwebIntentionTestBase.intentionFamilyName
        myFixture.configureByText(TEST_FILE_NAME, code)
        myFixture.checkHighlighting()
        val intention = myFixture.availableIntentions.firstOrNull { it.familyName == intentionFamily }
        assertWithMessage("Intention \"$intentionFamily\" was (unexpectedly) available for code:\n\n$code").that(intention).isNull()
    }

    protected fun assertIntentionIsAvailable(
        @Language("kotlin") code: String,
    ) {
        val intentionFamily = this@KobwebIntentionTestBase.intentionFamilyName
        myFixture.configureByText(TEST_FILE_NAME, code)
        myFixture.checkHighlighting()
        val intention = myFixture.availableIntentions.firstOrNull { it.familyName == intentionFamily }
        assertWithMessage("Intention \"$intentionFamily\" was (unexpectedly) unavailable for code:\n\n$code").that(intention).isNotNull()
    }
}
