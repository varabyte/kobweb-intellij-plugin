@file:Suppress("FunctionName")

package com.varabyte.kobweb.intellij.services.project

import com.varabyte.kobweb.intellij.test.fixtures.KobwebApplicationTestCase
import com.varabyte.truthish.*
import com.varabyte.truthish.assertions.*

class KobwebProjectCacheServiceTest : KobwebApplicationTestCase() {
    fun testFoldersCanBeRenamed() = runProjectTest {
        // Directories don't have a containing file, which used to cause `KobwebProjectCacheService` to crash
        val imagesFolder = myFixture.addResourceToProject("public/images/logo.png", "").containingDirectory

        myFixture.renameElement(imagesFolder, "img")

        assertThat(imagesFolder.name).isEqualTo("img")
    }
}
