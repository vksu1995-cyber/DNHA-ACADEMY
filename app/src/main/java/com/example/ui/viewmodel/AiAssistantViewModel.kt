package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ai.AiAssistantEngine
import com.example.ai.AiResponse
import com.example.ai.NaturalIndianVoiceManager
import com.example.data.local.AppDatabase
import com.example.data.model.UserAccount
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class VoiceAssistantState {
    IDLE,
    LISTENING,
    PROCESSING,
    SPEAKING
}

data class AiAssistantUiState(
    val queryInput: String = "",
    val isProcessing: Boolean = false,
    val currentResponse: AiResponse? = null,
    val isSpeaking: Boolean = false,
    val isVoiceReady: Boolean = false,
    val voiceState: VoiceAssistantState = VoiceAssistantState.IDLE,
    val error: String? = null,
    val history: List<AiResponse> = emptyList()
)

class AiAssistantViewModel(
    application: Application,
    private val database: AppDatabase
) : AndroidViewModel(application) {

    private val voiceManager = NaturalIndianVoiceManager(application)
    private val engine = AiAssistantEngine(database)

    private val _uiState = MutableStateFlow(AiAssistantUiState())
    val uiState: StateFlow<AiAssistantUiState> = _uiState.asStateFlow()

    @Volatile
    private var currentRequestId = 0L
    private var searchJob: Job? = null
    private var latestAnswerText: String = ""

    init {
        viewModelScope.launch {
            voiceManager.isSpeaking.collect { speaking ->
                _uiState.update { current ->
                    current.copy(
                        isSpeaking = speaking,
                        voiceState = if (speaking) {
                            VoiceAssistantState.SPEAKING
                        } else if (current.voiceState == VoiceAssistantState.SPEAKING) {
                            VoiceAssistantState.IDLE
                        } else {
                            current.voiceState
                        }
                    )
                }
            }
        }
        viewModelScope.launch {
            voiceManager.isReady.collect { ready ->
                _uiState.update { it.copy(isVoiceReady = ready) }
            }
        }
    }

    fun onQueryInputChanged(newInput: String) {
        _uiState.update { it.copy(queryInput = newInput, error = null) }
    }

    fun updateQueryInput(newInput: String) {
        onQueryInputChanged(newInput)
    }

    /**
     * Called IMMEDIATELY when the user taps the ASK button.
     * 1. Instantly halts any playing voice/audio and cancels TTS queues.
     * 2. Cancels any running background search job.
     * 3. Invalidates previous request IDs so old answers cannot speak or update UI.
     * 4. Transitions voice state to LISTENING immediately.
     */
    fun onAskInitiated() {
        voiceManager.stop()
        searchJob?.cancel()
        searchJob = null
        currentRequestId++
        _uiState.update {
            it.copy(
                isSpeaking = false,
                isProcessing = false,
                voiceState = VoiceAssistantState.LISTENING,
                error = null
            )
        }
    }

    /**
     * Called if voice recognition was dismissed or completed without recognized text.
     */
    fun onListeningCancelled() {
        _uiState.update {
            if (it.voiceState == VoiceAssistantState.LISTENING) {
                it.copy(voiceState = VoiceAssistantState.IDLE)
            } else it
        }
    }

    /**
     * Executes read-only search across authorized database and automatically
     * triggers spoken response using the Natural Female Indian Voice.
     * Interrupts and invalidates any previous request or speech session.
     */
    fun ask(rawQuery: String, user: UserAccount, autoSpeak: Boolean = true) {
        val query = rawQuery.trim()
        if (query.isBlank()) {
            _uiState.update { it.copy(voiceState = VoiceAssistantState.IDLE) }
            return
        }

        // 1. Immediately cancel old voice and old async search
        voiceManager.stop()
        searchJob?.cancel()

        // 2. Increment request ID so previous pending jobs cannot finish and speak
        val thisRequestId = ++currentRequestId

        // 3. Set visual state to PROCESSING
        _uiState.update {
            it.copy(
                queryInput = query,
                isProcessing = true,
                isSpeaking = false,
                voiceState = VoiceAssistantState.PROCESSING,
                error = null
            )
        }

        searchJob = viewModelScope.launch(Dispatchers.Default) {
            try {
                val previous = _uiState.value.currentResponse
                val response = engine.processQuery(query, user, previous)

                // Race-condition guard: check if this request was superseded while processing
                if (thisRequestId != currentRequestId) {
                    return@launch
                }

                latestAnswerText = response.spokenText

                _uiState.update { state ->
                    state.copy(
                        queryInput = query,
                        isProcessing = false,
                        currentResponse = response,
                        history = listOf(response) + state.history.take(9),
                        voiceState = if (autoSpeak && response.spokenText.isNotBlank()) {
                            VoiceAssistantState.SPEAKING
                        } else {
                            VoiceAssistantState.IDLE
                        }
                    )
                }

                // Speak strictly if this request is still the newest active request
                if (autoSpeak && response.spokenText.isNotBlank() && thisRequestId == currentRequestId) {
                    voiceManager.speak(response.spokenText, thisRequestId)
                }
            } catch (e: CancellationException) {
                // Job was cancelled by user action (e.g. ASK or STOP pressed) - do nothing
            } catch (e: Exception) {
                if (thisRequestId == currentRequestId) {
                    _uiState.update {
                        it.copy(
                            isProcessing = false,
                            voiceState = VoiceAssistantState.IDLE,
                            error = "खोज में समस्या आई। कृपया दोबारा प्रयास करें।"
                        )
                    }
                }
            }
        }
    }

    /**
     * Speaks the currently visible answer. Does NOT search again.
     */
    fun speakAnswer() {
        replayAnswer()
    }

    /**
     * Stop current voice immediately and return to IDLE state.
     * Does NOT start microphone.
     */
    fun stopSpeaking() {
        voiceManager.stop()
        searchJob?.cancel()
        searchJob = null
        currentRequestId++
        _uiState.update {
            it.copy(
                isSpeaking = false,
                isProcessing = false,
                voiceState = VoiceAssistantState.IDLE
            )
        }
    }

    fun clearCurrentResponse() {
        voiceManager.stop()
        searchJob?.cancel()
        searchJob = null
        currentRequestId++
        latestAnswerText = ""
        _uiState.update {
            it.copy(
                currentResponse = null,
                voiceState = VoiceAssistantState.IDLE
            )
        }
    }

    /**
     * Replays the latest stored answer only.
     * Cancels any active speech first.
     * Does not trigger database queries or start microphone.
     */
    fun replayAnswer() {
        voiceManager.stop()
        searchJob?.cancel()
        val textToSpeak = latestAnswerText.ifBlank {
            _uiState.value.currentResponse?.spokenText.orEmpty()
        }
        if (textToSpeak.isNotBlank()) {
            val thisRequestId = ++currentRequestId
            _uiState.update {
                it.copy(
                    isSpeaking = true,
                    voiceState = VoiceAssistantState.SPEAKING
                )
            }
            voiceManager.speak(textToSpeak, thisRequestId)
        }
    }

    override fun onCleared() {
        super.onCleared()
        searchJob?.cancel()
        voiceManager.shutdown()
    }
}

class AiAssistantViewModelFactory(
    private val application: Application,
    private val database: AppDatabase
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return AiAssistantViewModel(application, database) as T
    }
}
