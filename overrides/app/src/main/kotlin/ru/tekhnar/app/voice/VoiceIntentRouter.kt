package ru.tekhnar.app.voice

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class TechnarModule(val title: String) {
    ELECTRICIAN("Электрик PRO"),
    EXAM("Экзамен Ассистент"),
    WORK_LOG("Журнал работ"),
    PROJECTS("Мастерская и проекты"),
    GENERAL("Общий помощник")
}

data class IntentRoute(
    val module: TechnarModule,
    val confidence: Int,
    val query: String,
    val reason: String
)

data class ConversationEntry(
    val question: String,
    val module: String,
    val answer: String,
    val createdAt: Long
)

/**
 * Deterministic offline routing. It does not invent technical answers:
 * it identifies the destination module and preserves the original question.
 */
class VoiceIntentRouter {
    private val keywords = linkedMapOf(
        TechnarModule.WORK_LOG to listOf(
            "запиши", "записать", "добавь в журнал", "журнал работ",
            "выполнил", "выполнена работа", "обслуживание", "ремонтировал",
            "заменил", "неисправность в журнал", "зафиксируй"
        ),
        TechnarModule.EXAM to listOf(
            "а1", "б.3.8", "б3.8", "промышленная безопасность",
            "охрана труда", "ростехнадзор", "экзамен", "билет",
            "вопрос по безопасности", "ответ на вопрос"
        ),
        TechnarModule.ELECTRICIAN to listOf(
            "siemens", "сименс", "micromaster", "микромастер",
            "masterdrives", "мастердрайв", "profibus", "профибас",
            "частотный преобразователь", "частотник", "электродвигатель",
            "электросхема", "контактор", "реле", "кран", "тормоз",
            "напряжение", "ток", "сопротивление", "диагностика", "ошибка"
        ),
        TechnarModule.PROJECTS to listOf(
            "esp32", "esp8266", "raspberry", "малинка", "ws2812",
            "светодиод", "гидропоника", "аквариум", "3d печать",
            "3д печать", "рапсодия", "проект", "мастерская"
        )
    )

    fun route(rawText: String): IntentRoute {
        val normalized = rawText.lowercase(Locale("ru", "RU"))
            .replace('ё', 'е')
            .replace(Regex("[^\\p{L}\\p{N}.]+"), " ")
            .trim()
        require(normalized.isNotBlank()) { "Пустой запрос" }

        val scores: Map<TechnarModule, Int> = keywords.mapValues { entry ->
            entry.value.fold(0) { total: Int, term: String ->
                val normalizedTerm = term.replace('ё', 'е')
                val points: Int = if (normalized.contains(normalizedTerm)) {
                    if (normalizedTerm.contains(' ')) 3 else 2
                } else {
                    0
                }
                total + points
            }
        }
        val winner = scores.maxByOrNull { entry -> entry.value }
        if (winner == null || winner.value == 0) {
            return IntentRoute(
                TechnarModule.GENERAL,
                35,
                rawText.trim(),
                "Не найдено характерных ключевых слов"
            )
        }
        val confidence = (45 + winner.value * 12).coerceAtMost(96)
        return IntentRoute(
            winner.key,
            confidence,
            rawText.trim(),
            "Совпадения по ключевым словам"
        )
    }

    fun response(route: IntentRoute): String = when (route.module) {
        TechnarModule.ELECTRICIAN ->
            "Определён модуль «Электрик PRO». Запрос принят как технический. " +
                "Для безопасного ответа нужны точная модель оборудования и условия работы."
        TechnarModule.EXAM ->
            "Определён модуль «Экзамен Ассистент». Запрос подготовлен для поиска по базе вопросов. " +
                "Если база ещё не загружена, добавь файл с вопросами и ответами."
        TechnarModule.WORK_LOG ->
            "Определён модуль «Журнал работ». Запрос распознан как запись о работе. " +
                "Проверь формулировку перед сохранением в журнал."
        TechnarModule.PROJECTS ->
            "Определён модуль «Мастерская и проекты». Запрос относится к техническим проектам. " +
                "Уточни устройство или проект, если требуется точный поиск."
        TechnarModule.GENERAL ->
            "Запрос принят общим помощником. Пока доступна локальная маршрутизация по тематике; " +
                "для содержательного ответа нужен подключённый модуль или база знаний."
    }
}

class ConversationStore(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences("technar_voice_history", Context.MODE_PRIVATE)

    @Synchronized
    fun load(): List<ConversationEntry> {
        return runCatching {
            val array = JSONArray(preferences.getString(KEY_ENTRIES, "[]"))
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                ConversationEntry(
                    question = item.optString("question"),
                    module = item.optString("module"),
                    answer = item.optString("answer"),
                    createdAt = item.optLong("createdAt")
                )
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun save(question: String, module: String, answer: String) {
        val entries = (load() + ConversationEntry(
            question = question,
            module = module,
            answer = answer,
            createdAt = System.currentTimeMillis()
        )).takeLast(MAX_ENTRIES)
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject()
                    .put("question", entry.question)
                    .put("module", entry.module)
                    .put("answer", entry.answer)
                    .put("createdAt", entry.createdAt)
            )
        }
        preferences.edit().putString(KEY_ENTRIES, array.toString()).apply()
    }

    companion object {
        private const val KEY_ENTRIES = "entries"
        private const val MAX_ENTRIES = 30
    }
}
