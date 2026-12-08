package com.chessvision.ai.utils

import android.content.Context
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.chessvision.ai.ai.api.LlmApiClient
import com.chessvision.ai.data.preferences.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.UUID

object CaissaPersona {
    const val NAME = "Caissa"
    const val TITLE = "Goddess of Chess"
    const val INTRODUCTION =
        "I am Caissa, the goddess of chess. Show me any board, and I will reveal the strongest move and the wisdom behind it."
}

/**
 * Manages Caissa's natural human-sounding female voice via neural TTS (studio cloud TTS
 * when configured, falling back seamlessly to Google's highest-quality neural female voice).
 */
class CaissaVoiceManager(
    context: Context,
    private val llmApiClient: LlmApiClient? = null,
    private val settingsRepository: SettingsRepository? = null
) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var speakJob: Job? = null

    private var tts: TextToSpeech? = null
    private var isReady = false
    private var pendingLocalText: String? = null
    private var preferredNetworkVoice: Voice? = null
    private var preferredLocalVoice: Voice? = null
    private var activeVoiceUsesNetwork: Boolean = false
    private val lastUtteranceText = mutableMapOf<String, String>()

    private var mediaPlayer: MediaPlayer? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    init {
        initTtsEngine()
    }

    private fun initTtsEngine() {
        runCatching {
            val listener = TextToSpeech.OnInitListener { status ->
                if (status == TextToSpeech.SUCCESS) {
                    configureNaturalFemaleVoices()
                    isReady = true
                    pendingLocalText?.let { pending ->
                        pendingLocalText = null
                        speakViaSystemTts(pending, allowNetworkVoice = true)
                    }
                }
            }

            val googleTtsInstalled = runCatching {
                appContext.packageManager.getPackageInfo("com.google.android.tts", 0)
                true
            }.getOrDefault(false)

            tts = if (googleTtsInstalled) {
                TextToSpeech(appContext, listener, "com.google.android.tts")
            } else {
                TextToSpeech(appContext, listener)
            }.apply {
                setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        if (utteranceId != null) lastUtteranceText.remove(utteranceId)
                        _isSpeaking.value = false
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        handleTtsError(utteranceId)
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        handleTtsError(utteranceId)
                    }
                })
            }
        }
    }

    private fun handleTtsError(utteranceId: String?) {
        val text = utteranceId?.let { lastUtteranceText.remove(it) }
        if (activeVoiceUsesNetwork && text != null && preferredLocalVoice != null) {
            activeVoiceUsesNetwork = false
            speakViaSystemTts(text, allowNetworkVoice = false)
        } else {
            _isSpeaking.value = false
        }
    }

    private fun configureNaturalFemaleVoices() {
        val engine = tts ?: return
        runCatching {
            engine.language = Locale.US
            // Natural unmodified pitch & rate preserve neural vocoder warmth without robotic artifacts
            engine.setPitch(1.0f)
            engine.setSpeechRate(1.0f)

            val allVoices = engine.voices.orEmpty()
            preferredNetworkVoice = selectBestFemaleVoice(allVoices, allowNetwork = true)
            preferredLocalVoice = selectBestFemaleVoice(allVoices, allowNetwork = false)
            val chosen = preferredNetworkVoice ?: preferredLocalVoice
            if (chosen != null) {
                engine.voice = chosen
                activeVoiceUsesNetwork = chosen.isNetworkConnectionRequired
            }
        }
    }

    private fun selectBestFemaleVoice(voices: Set<Voice>, allowNetwork: Boolean): Voice? {
        if (voices.isEmpty()) return null
        val english = voices.filter {
            it.locale.language.equals("en", ignoreCase = true) &&
                (allowNetwork || !it.isNetworkConnectionRequired)
        }
        val pool = english.ifEmpty {
            voices.filter { allowNetwork || !it.isNetworkConnectionRequired }.ifEmpty { voices.toList() }
        }

        // Known Google / iOS-style neural female voice identifiers; exclude legacy robotic & male voices
        val femaleHints = listOf(
            "female", "woman", "tpf", "iob", "iog", "sfg", "fis", "gba", "gbc", "ena",
            "samantha", "ava", "allison", "victoria", "karen", "tessa", "moira", "serena", "fiona", "kate"
        )
        val maleOrRoboticHints = listOf(
            "male", "man", "guy", "iol", "iom", "rjs", "tpd", "gbb", "gbd",
            "daniel", "alex", "oliver", "arthur", "espeak", "pico", "low"
        )

        return pool.maxByOrNull { voice ->
            val lower = voice.name.lowercase()
            val features = voice.features.orEmpty().joinToString(" ").lowercase()
            var score = 0

            // Quality matters most for sounding genuinely human instead of robotic
            score += when {
                voice.quality >= Voice.QUALITY_VERY_HIGH -> 140
                voice.quality >= Voice.QUALITY_HIGH -> 90
                voice.quality >= Voice.QUALITY_NORMAL -> 30
                else -> -20
            }

            if (femaleHints.any { it in lower || it in features }) score += 60
            if (maleOrRoboticHints.any { it in lower || it in features }) score -= 120
            if ("neural" in lower || "wavenet" in lower || "studio" in lower) score += 45
            if (allowNetwork && voice.isNetworkConnectionRequired) score += 20
            if (voice.locale == Locale.US || voice.locale == Locale.UK) score += 8
            score
        }
    }

    fun speakIntroduction() {
        speakText(CaissaPersona.INTRODUCTION, formatChessNotation = false)
    }

    fun speakMoveExplanation(text: String, enabled: Boolean) {
        if (!enabled || text.isBlank()) return
        speakText(text, formatChessNotation = true)
    }

    fun speakMessage(text: String, enabled: Boolean = true) {
        if (!enabled || text.isBlank()) return
        speakText(text, formatChessNotation = true)
    }

    private fun speakText(rawText: String, formatChessNotation: Boolean) {
        val spoken = if (formatChessNotation) formatChessTextForSpeech(rawText) else rawText.trim()
        if (spoken.isEmpty()) return

        speakJob?.cancel()
        stopAudioOnly()

        val client = llmApiClient
        val repo = settingsRepository
        if (client != null && repo != null) {
            speakJob = scope.launch {
                val prefs = runCatching { repo.preferencesFlow.first() }.getOrNull()
                if (prefs != null && prefs.isAiConfigured) {
                    when (val audio = client.synthesizeSpeech(
                        baseUrl = prefs.aiBaseUrl,
                        apiKey = prefs.aiApiKey,
                        input = spoken,
                        voice = "nova"
                    )) {
                        is AppResult.Success -> {
                            if (playMp3Bytes(audio.data)) return@launch
                        }
                        is AppResult.Error -> Unit
                    }
                }
                speakViaSystemTts(spoken, allowNetworkVoice = true)
            }
        } else {
            speakViaSystemTts(spoken, allowNetworkVoice = true)
        }
    }

    private fun playMp3Bytes(bytes: ByteArray): Boolean {
        return runCatching {
            val tempFile = File.createTempFile("caissa_voice_", ".mp3", appContext.cacheDir)
            tempFile.writeBytes(bytes)
            val player = MediaPlayer().apply {
                setDataSource(tempFile.absolutePath)
                setOnCompletionListener { mp ->
                    _isSpeaking.value = false
                    runCatching { mp.release() }
                    mediaPlayer = null
                    tempFile.delete()
                }
                setOnErrorListener { mp, _, _ ->
                    _isSpeaking.value = false
                    runCatching { mp.release() }
                    mediaPlayer = null
                    tempFile.delete()
                    true
                }
                prepare()
                _isSpeaking.value = true
                start()
            }
            mediaPlayer = player
            true
        }.getOrDefault(false)
    }

    private fun speakViaSystemTts(text: String, allowNetworkVoice: Boolean) {
        if (!isReady || tts == null) {
            pendingLocalText = text
            return
        }
        runCatching {
            val engine = tts ?: return
            val targetVoice = if (allowNetworkVoice) {
                preferredNetworkVoice ?: preferredLocalVoice
            } else {
                preferredLocalVoice
            }
            if (targetVoice != null) {
                engine.voice = targetVoice
                activeVoiceUsesNetwork = targetVoice.isNetworkConnectionRequired
            }
            val id = UUID.randomUUID().toString()
            lastUtteranceText[id] = text
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
        }
    }

    private fun stopAudioOnly() {
        runCatching { tts?.stop() }
        runCatching {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        }
        mediaPlayer = null
    }

    fun stop() {
        speakJob?.cancel()
        pendingLocalText = null
        lastUtteranceText.clear()
        _isSpeaking.value = false
        stopAudioOnly()
    }

    fun release() {
        stop()
        runCatching { tts?.shutdown() }
        tts = null
        isReady = false
    }

    companion object {
        fun formatChessTextForSpeech(raw: String): String {
            var s = raw
            // Strip parenthetical evaluations like (+0.42), (-1.15), (M3)
            s = s.replace(Regex("""\([^)]*(?:[+-]\d+\.\d+|M\d+)[^)]*\)"""), "")

            s = s.replace("O-O-O", "castles queenside")
                .replace("O-O", "castles kingside")
                .replace("0-0-0", "castles queenside")
                .replace("0-0", "castles kingside")

            // Convert algebraic SAN piece moves into natural spoken phrasing
            s = s.replace(Regex("""\b([KQRBN])([a-h]?[1-8]?)x([a-h][1-8])([+#])?\b""")) { m ->
                val piece = pieceWord(m.groupValues[1])
                val disambig = m.groupValues[2]
                val dest = m.groupValues[3]
                val suffix = when (m.groupValues[4]) {
                    "#" -> ", checkmate"
                    "+" -> ", check"
                    else -> ""
                }
                "$piece $disambig captures on $dest$suffix".replace("  ", " ")
            }
            s = s.replace(Regex("""\b([KQRBN])([a-h]?[1-8]?)([a-h][1-8])([+#])?\b""")) { m ->
                val piece = pieceWord(m.groupValues[1])
                val disambig = m.groupValues[2]
                val dest = m.groupValues[3]
                val suffix = when (m.groupValues[4]) {
                    "#" -> ", checkmate"
                    "+" -> ", check"
                    else -> ""
                }
                "$piece $disambig to $dest$suffix".replace("  ", " ")
            }
            s = s.replace(Regex("""\b([a-h])x([a-h][1-8])(?:=([QRBN]))?([+#])?\b""")) { m ->
                val promo = m.groupValues[3].takeIf { it.isNotEmpty() }?.let { " promotes to ${pieceWord(it)}" }.orEmpty()
                val suffix = when (m.groupValues[4]) {
                    "#" -> ", checkmate"
                    "+" -> ", check"
                    else -> ""
                }
                "${m.groupValues[1]} captures on ${m.groupValues[2]}$promo$suffix"
            }
            s = s.replace("#", ", checkmate").replace("+", ", check")
            return s.replace(Regex("""\s+"""), " ").trim()
        }

        private fun pieceWord(letter: String): String = when (letter) {
            "K" -> "King"
            "Q" -> "Queen"
            "R" -> "Rook"
            "B" -> "Bishop"
            "N" -> "Knight"
            else -> letter
        }
    }
}
