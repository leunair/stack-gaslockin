package com.jpkm.gaslockin.ui.diagnostic

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.jpkm.gaslockin.data.AppDatabase
import com.jpkm.gaslockin.data.AttemptEntity
import com.jpkm.gaslockin.data.AttemptStatus
import com.jpkm.gaslockin.data.CourseRepository
import com.jpkm.gaslockin.data.DiagnosticParser
import com.jpkm.gaslockin.data.DiagnosticPreset
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class DiagnosticPhase {
    SETUP,
    GENERATING,
    IN_PROGRESS,
    GRADING,
    COMPLETED
}

data class DiagnosticQuestionUiModel(
    val attemptId: Long,
    val unitCode: String,
    val unitName: String,
    val orderIndex: Int,
    val format: String,
    val prompt: String,
    val options: List<String>,
    val sourceReference: String,
    val isValidated: Boolean
)

data class DiagnosticTestUiState(
    val courseTitle: String = "",
    val confirmedUnitCount: Int = 0,
    val materialCount: Int = 0,
    val selectedPreset: DiagnosticPreset = DiagnosticPreset.BALANCED,
    val phase: DiagnosticPhase = DiagnosticPhase.SETUP,
    val progressText: String? = null,
    val errorMessage: String? = null,
    val runId: String? = null,
    val questions: List<DiagnosticQuestionUiModel> = emptyList(),
    val currentIndex: Int = 0,
    val answerDraft: String = "",
    val confidenceSelected: Int? = null,
    val remainingSeconds: Int = 0,
    val totalLimitSeconds: Int = 0,
    val totalElapsedSeconds: Int = 0,
    val answeredCount: Int = 0,
    val validatedCount: Int = 0,
    val syncedUid: String? = null,
    val previousCompletedCount: Int? = null
) {
    val currentQuestion: DiagnosticQuestionUiModel?
        get() = questions.getOrNull(currentIndex)
}

class DiagnosticTestViewModel(
    private val repository: CourseRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(DiagnosticTestUiState())
    val uiState: StateFlow<DiagnosticTestUiState> = _uiState.asStateFlow()

    private var rawAttempts: MutableList<AttemptEntity> = mutableListOf()
    private var timerJob: Job? = null
    private var questionStartedAtMillis: Long = 0L
    private var isSubmittingAnswer: Boolean = false
    private var hasCheckedInitialRun: Boolean = false

    init {
        viewModelScope.launch {
            repository.observeCourse().collect { course ->
                _uiState.update { it.copy(courseTitle = course?.title.orEmpty()) }
            }
        }
        viewModelScope.launch {
            repository.observeMaterials().collect { materials ->
                _uiState.update { it.copy(materialCount = materials.size) }
            }
        }
        viewModelScope.launch {
            repository.observeUnits().collect { units ->
                _uiState.update { it.copy(confirmedUnitCount = units.count { u -> u.isConfirmed }) }
            }
        }
        restoreExistingRunIfAny()
    }

    private fun restoreExistingRunIfAny() {
        if (hasCheckedInitialRun) return
        hasCheckedInitialRun = true
        viewModelScope.launch {
            val latest = runCatching { repository.getLatestDiagnosticAttempts() }.getOrNull().orEmpty()
            if (latest.isEmpty()) return@launch

            if (latest.all { it.status == AttemptStatus.GRADED }) {
                rawAttempts = latest.toMutableList()
                _uiState.update {
                    it.copy(
                        runId = latest.first().runId,
                        previousCompletedCount = latest.size,
                        answeredCount = latest.count { a -> !a.studentAnswer.isNullOrBlank() },
                        validatedCount = latest.count { a -> a.isValidated },
                        totalElapsedSeconds = latest.sumOf { a -> a.elapsedSeconds },
                        totalLimitSeconds = latest.first().timeLimitSeconds
                    )
                }
                return@launch
            }

            rawAttempts = latest.toMutableList()
            val firstPendingIdx = latest.indexOfFirst { it.status == AttemptStatus.PENDING }
            val uiQuestions = latest.map { it.toUiModel() }

            if (firstPendingIdx < 0) {
                _uiState.update {
                    it.copy(
                        runId = latest.first().runId,
                        questions = uiQuestions,
                        answeredCount = latest.count { a -> !a.studentAnswer.isNullOrBlank() },
                        validatedCount = latest.count { a -> a.isValidated },
                        totalElapsedSeconds = latest.sumOf { a -> a.elapsedSeconds },
                        totalLimitSeconds = latest.first().timeLimitSeconds,
                        phase = DiagnosticPhase.GRADING
                    )
                }
                finishAndGradeRun(latest.first().runId)
            } else {
                val limit = latest.first().timeLimitSeconds
                val spent = latest.sumOf { it.elapsedSeconds }
                val remaining = (limit - spent).coerceAtLeast(60)
                questionStartedAtMillis = System.currentTimeMillis()
                _uiState.update {
                    it.copy(
                        runId = latest.first().runId,
                        questions = uiQuestions,
                        currentIndex = firstPendingIdx,
                        answerDraft = "",
                        confidenceSelected = null,
                        remainingSeconds = remaining,
                        totalLimitSeconds = limit,
                        phase = DiagnosticPhase.IN_PROGRESS,
                        errorMessage = null
                    )
                }
                startTimer()
            }
        }
    }

    fun selectPreset(preset: DiagnosticPreset) {
        if (_uiState.value.phase != DiagnosticPhase.SETUP) return
        _uiState.update { it.copy(selectedPreset = preset, errorMessage = null) }
    }

    fun startDiagnostic() {
        val state = _uiState.value
        if (state.phase == DiagnosticPhase.GENERATING && state.errorMessage == null) return
        if (state.phase == DiagnosticPhase.GRADING) return

        timerJob?.cancel()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    phase = DiagnosticPhase.GENERATING,
                    progressText = "Selecting syllabus units across your files...",
                    errorMessage = null,
                    syncedUid = null
                )
            }
            try {
                val createdAttempts = repository.generateDiagnosticRun(state.selectedPreset) { progress ->
                    _uiState.update { it.copy(progressText = progress) }
                }
                rawAttempts = createdAttempts.toMutableList()
                val uiQuestions = createdAttempts.map { it.toUiModel() }
                val limitSeconds = createdAttempts.first().timeLimitSeconds
                questionStartedAtMillis = System.currentTimeMillis()

                _uiState.update {
                    it.copy(
                        phase = DiagnosticPhase.IN_PROGRESS,
                        progressText = null,
                        errorMessage = null,
                        runId = createdAttempts.first().runId,
                        questions = uiQuestions,
                        currentIndex = 0,
                        answerDraft = "",
                        confidenceSelected = null,
                        remainingSeconds = limitSeconds,
                        totalLimitSeconds = limitSeconds,
                        totalElapsedSeconds = 0,
                        answeredCount = 0,
                        validatedCount = uiQuestions.count { q -> q.isValidated },
                        syncedUid = null
                    )
                }
                startTimer()
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        phase = DiagnosticPhase.GENERATING,
                        progressText = null,
                        errorMessage = formatFriendlyError(e)
                    )
                }
            }
        }
    }

    fun returnToSetup() {
        timerJob?.cancel()
        _uiState.update {
            it.copy(
                phase = DiagnosticPhase.SETUP,
                progressText = null,
                errorMessage = null
            )
        }
    }

    fun onAnswerDraftChange(value: String) {
        _uiState.update { it.copy(answerDraft = value, errorMessage = null) }
    }

    fun onConfidenceSelected(level: Int) {
        _uiState.update { it.copy(confidenceSelected = level.coerceIn(1, 5), errorMessage = null) }
    }

    fun submitCurrentAnswer() {
        val state = _uiState.value
        if (state.phase != DiagnosticPhase.IN_PROGRESS || isSubmittingAnswer) return
        val answer = state.answerDraft.trim()
        val confidence = state.confidenceSelected ?: return
        if (answer.isEmpty()) return

        advanceQuestion(answer = answer, confidence = confidence)
    }

    fun skipCurrentQuestion() {
        val state = _uiState.value
        if (state.phase != DiagnosticPhase.IN_PROGRESS || isSubmittingAnswer) return
        advanceQuestion(answer = "", confidence = state.confidenceSelected ?: 1)
    }

    fun retryGradeAndSync() {
        val runId = _uiState.value.runId ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    phase = DiagnosticPhase.GRADING,
                    errorMessage = null
                )
            }
            finishAndGradeRun(runId)
        }
    }

    fun startNewDiagnostic() {
        timerJob?.cancel()
        _uiState.update {
            it.copy(
                phase = DiagnosticPhase.SETUP,
                errorMessage = null,
                progressText = null,
                questions = emptyList(),
                currentIndex = 0,
                answerDraft = "",
                confidenceSelected = null
            )
        }
    }

    private fun advanceQuestion(answer: String, confidence: Int) {
        val idx = _uiState.value.currentIndex
        val raw = rawAttempts.getOrNull(idx) ?: return
        val runId = _uiState.value.runId ?: raw.runId
        isSubmittingAnswer = true

        viewModelScope.launch {
            try {
                val elapsed = ((System.currentTimeMillis() - questionStartedAtMillis) / 1000L)
                    .toInt()
                    .coerceAtLeast(1)
                val saved = repository.saveAttemptResponse(raw, answer, confidence, elapsed)
                rawAttempts[idx] = saved

                if (idx < rawAttempts.lastIndex) {
                    questionStartedAtMillis = System.currentTimeMillis()
                    _uiState.update {
                        it.copy(
                            currentIndex = idx + 1,
                            answerDraft = "",
                            confidenceSelected = null,
                            errorMessage = null
                        )
                    }
                } else {
                    timerJob?.cancel()
                    _uiState.update {
                        it.copy(
                            phase = DiagnosticPhase.GRADING,
                            errorMessage = null
                        )
                    }
                    finishAndGradeRun(runId)
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = formatFriendlyError(e)) }
            } finally {
                isSubmittingAnswer = false
            }
        }
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (_uiState.value.phase == DiagnosticPhase.IN_PROGRESS && _uiState.value.remainingSeconds > 0) {
                delay(1_000L)
                val next = (_uiState.value.remainingSeconds - 1).coerceAtLeast(0)
                _uiState.update { it.copy(remainingSeconds = next) }
                if (next == 0) {
                    onTimeExpired()
                    break
                }
            }
        }
    }

    private fun onTimeExpired() {
        if (_uiState.value.phase != DiagnosticPhase.IN_PROGRESS) return
        val runId = _uiState.value.runId ?: return
        val currentIdx = _uiState.value.currentIndex
        val currentDraft = _uiState.value.answerDraft.trim()
        val currentConf = _uiState.value.confidenceSelected ?: 1

        viewModelScope.launch {
            _uiState.update { it.copy(phase = DiagnosticPhase.GRADING, errorMessage = null) }
            val currentElapsed = ((System.currentTimeMillis() - questionStartedAtMillis) / 1000L)
                .toInt()
                .coerceAtLeast(1)

            for (i in rawAttempts.indices) {
                val item = rawAttempts[i]
                if (item.status == AttemptStatus.PENDING) {
                    val saved = if (i == currentIdx) {
                        repository.saveAttemptResponse(item, currentDraft, currentConf, currentElapsed)
                    } else {
                        repository.saveAttemptResponse(item, "", 1, 0)
                    }
                    rawAttempts[i] = saved
                }
            }
            finishAndGradeRun(runId)
        }
    }

    private suspend fun finishAndGradeRun(runId: String) {
        try {
            val (graded, uid) = repository.gradeAndSyncDiagnosticRun(runId)
            rawAttempts = graded.toMutableList()
            _uiState.update {
                it.copy(
                    phase = DiagnosticPhase.COMPLETED,
                    errorMessage = null,
                    answeredCount = graded.count { a -> !a.studentAnswer.isNullOrBlank() },
                    validatedCount = graded.count { a -> a.isValidated },
                    totalElapsedSeconds = graded.sumOf { a -> a.elapsedSeconds },
                    syncedUid = uid,
                    previousCompletedCount = graded.size
                )
            }
        } catch (e: Exception) {
            _uiState.update {
                it.copy(
                    phase = DiagnosticPhase.COMPLETED,
                    errorMessage = formatFriendlyError(e),
                    answeredCount = rawAttempts.count { a -> !a.studentAnswer.isNullOrBlank() },
                    validatedCount = rawAttempts.count { a -> a.isValidated },
                    totalElapsedSeconds = rawAttempts.sumOf { a -> a.elapsedSeconds },
                    syncedUid = null
                )
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
    }

    private fun AttemptEntity.toUiModel(): DiagnosticQuestionUiModel {
        return DiagnosticQuestionUiModel(
            attemptId = id,
            unitCode = unitCode,
            unitName = unitName,
            orderIndex = orderIndex,
            format = format,
            prompt = prompt,
            options = DiagnosticParser.parseOptionsJson(optionsJson),
            sourceReference = sourceReference,
            isValidated = isValidated
        )
    }

    private fun formatFriendlyError(e: Exception): String {
        val raw = e.localizedMessage ?: e.javaClass.simpleName
        return when {
            raw.contains("PERMISSION_DENIED", ignoreCase = true) ->
                "Firebase blocked this request (PERMISSION_DENIED). Make sure Firestore rules are deployed, then tap Retry."
            raw.contains("QUOTA", ignoreCase = true) || raw.contains("429") ->
                "Free-tier Gemini rate limit reached. Wait ~30 seconds and tap Retry."
            raw.contains("high demand", ignoreCase = true) || raw.contains("503") ->
                "Gemini is busy right now. Please tap Retry in a few seconds."
            raw.contains("Unable to resolve host", ignoreCase = true) || raw.contains("network", ignoreCase = true) ->
                "No internet connection on the phone. Check Wi-Fi or mobile data and tap Retry."
            else -> raw
        }
    }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory {
            val appContext = context.applicationContext
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val db = AppDatabase.getInstance(appContext)
                    val repository = CourseRepository(
                        context = appContext,
                        courseDao = db.courseDao(),
                        unitDao = db.unitDao(),
                        attemptDao = db.attemptDao()
                    )
                    return DiagnosticTestViewModel(repository) as T
                }
            }
        }
    }
}
