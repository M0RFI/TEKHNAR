package ru.tekhnar.app

import org.junit.Assert.assertEquals
import org.junit.Test

class BasicValidationTest {
    @Test
    fun applicationIdIsStable() {
        assertEquals("ru.tekhnar.app", BuildConfig.APPLICATION_ID)
    }
}
