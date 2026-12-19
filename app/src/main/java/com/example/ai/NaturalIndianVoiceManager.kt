package com.example.ai

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Natural Indian Female Voice Manager for DNHA ACADEMY.
 *
 * Configured specifically to produce a warm, friendly, clear, and natural
 * Indian female voice for Hindi, English, and Hinglish queries.
 */
class NaturalIndianVoiceManager(context: Context) : TextToSpeech.OnInitListener {

    companion object {
        private const val TAG = "IndianVoiceManager"
        private val DIGIT_4_REGEX = Regex("""\b(\d{4})\b""")
    }

    private var tts: TextToSpeech? = null

    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private var lastSpokenText: String = ""
    @Volatile
    private var activeUtteranceId: String? = null

    init {
        tts = TextToSpeech(context.applicationContext, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            configureNaturalIndianFemaleVoice()
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    if (utteranceId != null && utteranceId == activeUtteranceId) {
                        _isSpeaking.value = true
                    }
                }

                override fun onDone(utteranceId: String?) {
                    if (utteranceId == activeUtteranceId) {
                        _isSpeaking.value = false
                        activeUtteranceId = null
                    }
                }

                override fun onError(utteranceId: String?) {
                    if (utteranceId == activeUtteranceId) {
                        _isSpeaking.value = false
                        activeUtteranceId = null
                    }
                }
            })
            _isReady.value = true
            Log.d(TAG, "TTS initialized successfully with Indian Female Voice preference")
        } else {
            Log.e(TAG, "TTS initialization failed with status: $status")
            _isReady.value = false
        }
    }

    /**
     * Configures pitch, speech rate, and selects a natural Indian female voice
     * matching Hindi (hi-IN) or Indian English (en-IN).
     */
    private fun configureNaturalIndianFemaleVoice() {
        val engine = tts ?: return

        // Natural, warm, pleasant female pitch (1.06f gives a natural clear feminine timbre)
        engine.setPitch(1.06f)

        // Conversational, relaxed pace (0.94f gives clear pauses and human intonation)
        engine.setSpeechRate(0.94f)

        val hindiLocale = Locale("hi", "IN")
        val englishIndiaLocale = Locale("en", "IN")

        // Try setting Hindi locale as default for Indian bilingual responses
        val hiResult = engine.setLanguage(hindiLocale)
        if (hiResult == TextToSpeech.LANG_MISSING_DATA || hiResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(englishIndiaLocale)
        }

        try {
            val availableVoices = engine.voices
            if (!availableVoices.isNullOrEmpty()) {
                // Priority 1: Indian Female Voice in Hindi or English
                val femaleIndianVoice = availableVoices.firstOrNull { voice ->
                    val lang = voice.locale.language.lowercase()
                    val country = voice.locale.country.lowercase()
                    val name = voice.name.lowercase()

                    val isIndian = (lang == "hi" || country == "in" || name.contains("in-"))
                    val isFemale = name.contains("female") ||
                            name.contains("f0") ||
                            name.contains("f1") ||
                            name.contains("f2") ||
                            name.contains("hie") ||
                            name.contains("hic") ||
                            name.contains("fem") ||
                            voice.name.contains("hi-in-x-")

                    isIndian && isFemale
                } ?: availableVoices.firstOrNull { voice ->
                    // Priority 2: Any Indian voice
                    voice.locale.language.lowercase() == "hi" ||
                            (voice.locale.language.lowercase() == "en" && voice.locale.country.lowercase() == "in")
                } ?: availableVoices.firstOrNull { voice ->
                    // Priority 3: Any female voice
                    voice.name.lowercase().contains("female") || voice.name.lowercase().contains("f0")
                }

                if (femaleIndianVoice != null) {
                    engine.voice = femaleIndianVoice
                    Log.d(TAG, "Selected voice: ${femaleIndianVoice.name}, locale: ${femaleIndianVoice.locale}")
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error selecting specific voice: ${e.message}")
        }
    }

    /**
     * Preprocesses text to pronounce numbers, vehicle digits, and Hinglish naturally.
     */
    private fun formatForSpeech(text: String): String {
        val processed = text
            .replace("🤖", "")
            .replace("DNHA", "डी एन एच ए")
            .replace("FP", "एफ पी")
            .replace("GAD", "जी ए डी")
            .replace("HR", "एच आर")
            .replace("MTD", "एम टी डी")
            .replace("Elec.", "इलेक्ट्रिक")
            .replace("N/A", "उपलब्ध नहीं")

        // Format 4-digit vehicle numbers so TTS pronounces each digit clearly (e.g. 5181 -> 5 1 8 1)
        return DIGIT_4_REGEX.replace(processed) { matchResult ->
            val digits = matchResult.groupValues[1]
            "${digits[0]} ${digits[1]} ${digits[2]} ${digits[3]}"
        }
    }

    fun speak(text: String, requestId: Long = 0L) {
        if (text.isBlank()) return
        lastSpokenText = text
        val engine = tts ?: return

        // Set locale dynamically based on script (Devanagari vs Latin)
        val hasHindiScript = text.any { it in '\u0900'..'\u097F' }
        if (hasHindiScript) {
            engine.language = Locale("hi", "IN")
        } else {
            engine.language = Locale("en", "IN")
        }

        val formatted = formatForSpeech(text)
        val utteranceId = "DNHA_AI_${System.currentTimeMillis()}_$requestId"
        activeUtteranceId = utteranceId

        val params = Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
        }

        _isSpeaking.value = true
        engine.speak(formatted, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
    }

    fun stop() {
        activeUtteranceId = null
        try {
            tts?.stop()
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping TTS: ${e.message}")
        }
        _isSpeaking.value = false
    }

    fun replay(requestId: Long = 0L) {
        if (lastSpokenText.isNotBlank()) {
            speak(lastSpokenText, requestId)
        }
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
