package ru.tekhnar.app.voice

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun VoiceAssistantDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val engine = remember { VoiceEngine(context) }
    val intentRouter = remember { VoiceIntentRouter() }
    val conversationStore = remember { ConversationStore(context) }
    val scope = rememberCoroutineScope()
    var modelReady by remember { mutableStateOf(engine.isModelInstalled()) }
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var recording by remember { mutableStateOf(false) }
    var processing by remember { mutableStateOf(false) }
    var transcript by remember { mutableStateOf("") }
    var routeSummary by remember { mutableStateOf("") }
    var history by remember { mutableStateOf(conversationStore.load()) }
    var status by remember { mutableStateOf("Проверка голосовой модели") }
    var error by remember { mutableStateOf<String?>(null) }
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (!granted) error = "Разрешение на микрофон не выдано"
    }

    DisposableEffect(engine) {
        onDispose { engine.release() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Голосовой помощник") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Распознавание выполняется локально на устройстве. " +
                        "После установки модели интернет для распознавания не нужен."
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                ) {
                    Column(
                        Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Русская модель sherpa-onnx", fontWeight = FontWeight.SemiBold)
                        Text(if (modelReady) "Модель установлена" else "Модель ещё не установлена")
                        if (downloading) {
                            androidx.compose.material3.LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text("Загрузка: ${(progress * 100).toInt()}%")
                        } else if (!modelReady) {
                            Button(
                                onClick = {
                                    downloading = true
                                    error = null
                                    scope.launch {
                                        try {
                                            status = "Загрузка русской модели…"
                                            engine.downloadModel {
                                                progress = it
                                                if (it >= 1f) {
                                                    status = "Загрузка завершена. Распаковка и проверка файлов модели…"
                                                }
                                            }
                                            modelReady = engine.isModelInstalled()
                                            status = if (modelReady) {
                                                "Модель установлена. Удерживай кнопку микрофона для записи."
                                            } else {
                                                "Модель не установлена: проверка файлов не пройдена."
                                            }
                                        } catch (e: Exception) {
                                            error = e.message ?: "Ошибка установки голосовой модели"
                                        } finally {
                                            downloading = false
                                        }
                                    }
                                },
                                enabled = !processing,
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Скачать и установить модель") }
                        }
                    }
                }

                Surface(
                    color = if (recording) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(116.dp)
                        .pointerInput(engine) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                if (!modelReady || downloading || processing) {
                                    waitForUpOrCancellation()
                                    return@awaitEachGesture
                                }
                                if (!hasPermission) {
                                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    waitForUpOrCancellation()
                                    return@awaitEachGesture
                                }
                                val startResult = engine.startRecording()
                                if (startResult.isFailure) {
                                    error = startResult.exceptionOrNull()?.message
                                        ?: "Не удалось включить микрофон"
                                    waitForUpOrCancellation()
                                    return@awaitEachGesture
                                }
                                error = null
                                recording = true
                                status = "Идёт запись. Отпусти кнопку, чтобы распознать речь."
                                val released = try {
                                    waitForUpOrCancellation()
                                } finally {
                                    recording = false
                                }
                                scope.launch {
                                    try {
                                        val samples = withContext(Dispatchers.IO) {
                                            engine.stopRecording()
                                        }
                                        if (released != null && samples.isNotEmpty()) {
                                            processing = true
                                            status = "Распознавание речи…"
                                            val recognized = engine.recognize(samples)
                                            transcript = recognized.ifBlank {
                                                "Речь не распознана. Попробуй говорить ближе к микрофону."
                                            }
                                            if (recognized.isNotBlank()) {
                                                val route = intentRouter.route(recognized)
                                                val response = intentRouter.response(route)
                                                routeSummary = "Модуль: ${route.module.title} · уверенность маршрутизации: ${route.confidence}%"
                                                conversationStore.save(recognized, route.module.title, response)
                                                history = conversationStore.load()
                                                status = "Распознано локально · запрос маршрутизирован"
                                                engine.speak(response)
                                            } else {
                                                routeSummary = ""
                                                status = "Нет распознанного текста"
                                            }
                                        } else {
                                            status = "Запись отменена или слишком короткая"
                                        }
                                    } catch (e: Exception) {
                                        error = e.message ?: "Ошибка распознавания"
                                        status = "Распознавание не выполнено"
                                    } finally {
                                        recording = false
                                        processing = false
                                    }
                                }
                            }
                        },
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        androidx.compose.material3.Icon(Icons.Default.Mic, contentDescription = null)
                        Text(
                            when {
                                recording -> "ГОВОРИ… ОТПУСТИ ДЛЯ ЗАВЕРШЕНИЯ"
                                processing -> "ОБРАБОТКА…"
                                else -> "УДЕРЖИВАЙ, ЧТОБЫ ГОВОРИТЬ"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Text(status, style = MaterialTheme.typography.bodySmall)
                if (processing) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.height(18.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Выполняется на устройстве")
                    }
                }
                if (transcript.isNotBlank()) {
                    Text("Распознанный текст", fontWeight = FontWeight.SemiBold)
                    Text(transcript)
                }
                if (routeSummary.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            routeSummary,
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                if (history.isNotEmpty()) {
                    Text("Недавние запросы", fontWeight = FontWeight.SemiBold)
                    history.takeLast(2).asReversed().forEach { entry ->
                        Text(
                            "${entry.module}: ${entry.question}",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2
                        )
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (!hasPermission) {
                    OutlinedButton(
                        onClick = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Разрешить доступ к микрофону")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } }
    )
}
