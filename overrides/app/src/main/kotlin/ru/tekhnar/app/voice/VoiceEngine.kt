package ru.tekhnar.app.voice

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.speech.tts.TextToSpeech
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.max

class VoiceEngine(context: Context) {
    private val appContext = context.applicationContext
    private val modelDirectory = File(appContext.filesDir, "models/sherpa-onnx-small-zipformer-ru-2024-09-18")
    private val archiveFile = File(appContext.cacheDir, "sherpa-ru-model.tar.bz2")
    private val requiredFiles = setOf("encoder.int8.onnx", "decoder.onnx", "joiner.int8.onnx", "tokens.txt")

    @Volatile private var audioRecord: AudioRecord? = null
    @Volatile private var recording = false
    private var readerThread: Thread? = null
    private val sampleLock = Any()
    private val recordedSamples = ArrayList<Short>()
    @Volatile private var ttsReady = false
    private lateinit var tts: TextToSpeech

    init {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val languageStatus = tts.setLanguage(Locale("ru", "RU"))
                ttsReady = languageStatus != TextToSpeech.LANG_MISSING_DATA &&
                    languageStatus != TextToSpeech.LANG_NOT_SUPPORTED
            }
        }
    }

    fun isModelInstalled(): Boolean =
        requiredFiles.all { name -> File(modelDirectory, name).let { it.exists() && it.length() > 0L } }

    suspend fun downloadModel(onProgress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        if (isModelInstalled()) return@withContext
        archiveFile.parentFile?.mkdirs()
        val connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 30_000
            readTimeout = 90_000
            instanceFollowRedirects = true
            requestMethod = "GET"
        }
        try {
            connection.connect()
            check(connection.responseCode in 200..299) {
                "Не удалось скачать модель: HTTP ${connection.responseCode}"
            }
            val total = connection.contentLengthLong
            connection.inputStream.use { input ->
                FileOutputStream(archiveFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var downloaded = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        downloaded += count
                        if (total > 0) onProgress((downloaded.toFloat() / total).coerceIn(0f, 1f))
                    }
                    output.fd.sync()
                }
            }
        } finally {
            connection.disconnect()
        }

        val staging = File(appContext.filesDir, "models/ru-model-staging").apply {
            deleteRecursively()
            mkdirs()
        }
        val found = mutableSetOf<String>()
        try {
            TarArchiveInputStream(
                BZip2CompressorInputStream(BufferedInputStream(archiveFile.inputStream()))
            ).use { tar ->
                while (true) {
                    val entry = tar.nextTarEntry ?: break
                    if (entry.isDirectory) continue
                    val name = entry.name.substringAfterLast('/')
                    if (name !in requiredFiles) continue
                    val destination = File(staging, name)
                    FileOutputStream(destination).use { output -> tar.copyTo(output, 64 * 1024) }
                    found += name
                }
            }
            check(found.containsAll(requiredFiles)) {
                "Архив модели неполный: ${requiredFiles - found}"
            }
            modelDirectory.deleteRecursively()
            modelDirectory.parentFile?.mkdirs()
            check(staging.renameTo(modelDirectory)) { "Не удалось установить файлы модели" }
        } finally {
            staging.deleteRecursively()
            archiveFile.delete()
        }
        check(isModelInstalled()) { "Проверка установленной модели не пройдена" }
        onProgress(1f)
    }

    fun startRecording(): Result<Unit> = runCatching {
        check(!recording) { "Запись уже выполняется" }
        val sampleRate = 16_000
        val minBuffer = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        check(minBuffer > 0) { "Микрофон не поддерживает запись 16 кГц" }
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            max(minBuffer * 2, 8_192)
        )
        check(recorder.state == AudioRecord.STATE_INITIALIZED) {
            "Не удалось инициализировать микрофон"
        }
        synchronized(sampleLock) { recordedSamples.clear() }
        audioRecord = recorder
        recorder.startRecording()
        recording = true
        readerThread = Thread {
            val buffer = ShortArray(2_048)
            while (recording) {
                val count = recorder.read(buffer, 0, buffer.size)
                if (count > 0) {
                    synchronized(sampleLock) {
                        val remaining = MAX_RECORDING_SAMPLES - recordedSamples.size
                        val accepted = count.coerceAtMost(remaining)
                        for (i in 0 until accepted) recordedSamples.add(buffer[i])
                        if (recordedSamples.size >= MAX_RECORDING_SAMPLES) recording = false
                    }
                } else if (count < 0) {
                    recording = false
                }
            }
        }.apply {
            name = "TechnarAudioCapture"
            start()
        }
    }

    fun stopRecording(): FloatArray {
        recording = false
        val recorder = audioRecord
        if (recorder != null) {
            runCatching {
                if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) recorder.stop()
            }
        }
        runCatching { readerThread?.join(2_000) }
        runCatching { recorder?.release() }
        audioRecord = null
        readerThread = null
        return synchronized(sampleLock) {
            recordedSamples.map { it / 32768.0f }.toFloatArray()
        }
    }

    suspend fun recognize(samples: FloatArray): String = withContext(Dispatchers.Default) {
        check(isModelInstalled()) { "Сначала установи русскую модель распознавания" }
        check(samples.size >= MIN_SAMPLES) {
            "Запись слишком короткая. Удерживай кнопку дольше."
        }
        val speechSamples = trimSilence(samples)
        check(speechSamples.size >= MIN_SAMPLES) {
            "Речь не обнаружена. Попробуй говорить громче и ближе к микрофону."
        }
        val dir = modelDirectory
        val modelConfig = OfflineModelConfig(
            transducer = OfflineTransducerModelConfig(
                encoder = File(dir, "encoder.int8.onnx").absolutePath,
                decoder = File(dir, "decoder.onnx").absolutePath,
                joiner = File(dir, "joiner.int8.onnx").absolutePath
            ),
            tokens = File(dir, "tokens.txt").absolutePath,
            numThreads = 2,
            provider = "cpu",
            modelType = "transducer"
        )
        val recognizer = OfflineRecognizer(
            config = OfflineRecognizerConfig(modelConfig = modelConfig)
        )
        try {
            val stream = recognizer.createStream()
            try {
                stream.acceptWaveform(speechSamples, sampleRate = 16_000)
                recognizer.decode(stream)
                recognizer.getResult(stream).text.trim()
            } finally {
                stream.release()
            }
        } finally {
            recognizer.release()
        }
    }

    private fun trimSilence(samples: FloatArray): FloatArray {
        val frameSize = 320
        val threshold = 0.008f
        var firstVoiceFrame = -1
        var lastVoiceFrame = -1
        val frameCount = (samples.size + frameSize - 1) / frameSize
        for (frame in 0 until frameCount) {
            val start = frame * frameSize
            val end = minOf(samples.size, start + frameSize)
            var energy = 0.0
            for (i in start until end) energy += samples[i] * samples[i]
            val rms = kotlin.math.sqrt(energy / (end - start)).toFloat()
            if (rms >= threshold) {
                if (firstVoiceFrame < 0) firstVoiceFrame = frame
                lastVoiceFrame = frame
            }
        }
        if (firstVoiceFrame < 0) return FloatArray(0)
        val padding = 10
        val start = max(0, (firstVoiceFrame - padding) * frameSize)
        val end = minOf(samples.size, (lastVoiceFrame + padding + 1) * frameSize)
        return samples.copyOfRange(start, end)
    }

    fun speak(text: String) {
        if (ttsReady && text.isNotBlank()) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "technar-voice-response")
        }
    }

    fun release() {
        recording = false
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
        runCatching { tts.stop(); tts.shutdown() }
    }

    companion object {
        private const val MODEL_URL =
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-small-zipformer-ru-2024-09-18.tar.bz2"
        private const val MIN_SAMPLES = 4_000
        private const val MAX_RECORDING_SAMPLES = 16_000 * 45
    }
}
