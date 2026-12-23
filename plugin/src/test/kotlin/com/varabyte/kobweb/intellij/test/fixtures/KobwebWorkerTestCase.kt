package com.varabyte.kobweb.intellij.test.fixtures

import com.varabyte.kobweb.intellij.model.KobwebProjectType

/** A test case for code inside a Kobweb worker module. */
abstract class KobwebWorkerTestCase : KobwebProjectTestCase(KobwebProjectType.Worker)
