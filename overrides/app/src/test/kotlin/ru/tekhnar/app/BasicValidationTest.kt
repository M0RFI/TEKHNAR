package ru.tekhnar.app

import org.junit.Assert.assertEquals
import org.junit.Test

class BasicValidationTest {
    @Test
    fun applicationIdIsStable() {
        assertEquals("ru.tekhnar.app", BuildConfig.APPLICATION_ID)
    }
    @Test
    fun voiceRouterSelectsElectricianModule() {
        val route = ru.tekhnar.app.voice.VoiceIntentRouter()
            .route("Как проверить PROFIBUS на MICROMASTER 440")
        assertEquals(ru.tekhnar.app.voice.TechnarModule.ELECTRICIAN, route.module)
    }

    @Test
    fun voiceRouterSelectsExamModule() {
        val route = ru.tekhnar.app.voice.VoiceIntentRouter()
            .route("Найди вопрос по промышленной безопасности А1")
        assertEquals(ru.tekhnar.app.voice.TechnarModule.EXAM, route.module)
    }

    @Test
    fun voiceRouterSelectsWorkLogModule() {
        val route = ru.tekhnar.app.voice.VoiceIntentRouter()
            .route("Запиши в журнал: заменил контактор на кране")
        assertEquals(ru.tekhnar.app.voice.TechnarModule.WORK_LOG, route.module)
    }

    @Test
    fun voiceRouterFallsBackToGeneralModule() {
        val route = ru.tekhnar.app.voice.VoiceIntentRouter()
            .route("Расскажи что-нибудь интересное")
        assertEquals(ru.tekhnar.app.voice.TechnarModule.GENERAL, route.module)
    }

}
