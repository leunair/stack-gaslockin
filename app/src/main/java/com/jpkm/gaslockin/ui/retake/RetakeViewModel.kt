package com.jpkm.gaslockin.ui.retake

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.jpkm.gaslockin.data.AppDatabase
import com.jpkm.gaslockin.data.AttemptEntity
import com.jpkm.gaslockin.data.AttemptStatus
import com.jpkm.gaslockin.data.CalibrationUtils
import com.jpkm.gaslockin.data.CourseRepository
import com.jpkm.gaslockin.data.DiagnosticParser
import com.jpkm.gaslockin.data.QuestionFormat
import com.jpkm.gaslockin.data.RetakeComparisonSummary
import com.jpkm.gaslockin.data.RetakeUtils
import com.jpkm.gaslockin.data.ScorecardUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class RetakePhase {
    SETUP,
    GENERATING,
    IN_PROGRESS,
    GRADING,
    RESULTS
}

data class RetakeQuestionUiModel(
    val attemptId: Long,
    val unitCode: String,
    val unitName: String,
    val orderIndex: Int,
    val format: String,
    val prompt: String,
    val options: List<String>,
    val sourceReference: String,
    val isValidated: Boolean,
    val seed: String
)

data class RetakeReviewItem(
    val orderNumber: Int,
    val unitCode: String,
    val unitName: String,
    val formatLabel: String,
    val prompt: String,
    val studentAnswerDisplay: String,
    val expectedAnswerDisplay: String,
    val isCorrect: Boolean,
    val scorePercent: Int,
    val confidence: Int?,
    val elapsedSeconds: Int,
    val sourceReference: String,
    val feedback: String
)

data class RetakeUiState(
    val courseTitle: String = "",
    val isLoaded: Boolean = false,
    val hasUnitsAndMaterials: Boolean = false,
    val diagnosticBaselinePercent: Int? = null,
    val plannedUnitLabels: List<String> = emptyList(),
    val phase: RetakePhase = RetakePhase.SETUP,
    val progressText: String? = null,
    val errorMessage: String? = null,
    val runId: String? = null,
    val questions: List<RetakeQuestionUiModel> = emptyList(),
    val currentIndex: Int = 0,
    val answerDraft: String = "",
    val confidenceSelected: Int? = null,
    val remainingSeconds: Int = 0,
    val totalLimitSeconds: Int = 0,
    val comparisonSummary: RetakeComparisonSummary? = null,
    val reviewItems: List<RetakeReviewItem> = emptyList(),
    val syncedUid: String? = null,
    val syncError: String? = null,
    val isRetryingSync: Boolean = false,
    val previousRetakePercent: Int? = null
) {
    val currentQuestion: RetakeQuestionUiModel?
        get() = questions.getOrNull(currentIndex)
}

class RetakeViewModel(
    private val repository: CourseRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(RetakeUiState())
    val uiState: StateFlow<RetakeUiState> = _uiState.asStateFlow()

    private var diagnosticAttempts: List<AttemptEntity> = emptyList()
    private var rawRetakeAttempts: MutableList<AttemptEntity> = mutableListOf()
    private var timerJob: Job? = null
    private var questionStartedAtMillis: Long = 0L
    private var isSubmittingAnswer: Boolean = false

    init {
        refresh()
    }

    fun refresh() {
        val currentPhase = _uiState.value.phase
        if (currentPhase == RetakePhase.GENERATING ||
            currentPhase == RetakePhase.IN_PROGRESS ||
            currentPhase == RetakePhase.GRADING
        ) {
            return
        }

        viewModelScope.launch {
            val course = runCatching { repository.getCourseSnapshot() }.getOrNull()
            val units = runCatching { repository.getConfirmedUnitsSnapshot() }.getOrNull().orEmpty()
            val materials = runCatching { repository.getMaterialsSnapshot() }.getOrNull().orEmpty()
            val latestDiag = runCatching { repository.getLatestDiagnosticAttempts() }.getOrNull().orEmpty()
            val latestRetake = runCatching { repository.getLatestRetakeAttempts() }.getOrNull().orEmpty()

            diagnosticAttempts = latestDiag
            val gradedDiag = latestDiag.filter { it.status == AttemptStatus.GRADED }
            val baseline = if (gradedDiag.isNotEmpty()) {
                CalibrationUtils.computeActualScorePercent(gradedDiag)
            } else {
                null
            }

            val hasReadyMaterial = units.isNotEmpty() && materials.isNotEmpty()
            val planned = if (hasReadyMaterial) {
                RetakeUtils.selectRetakeItems(
                    diagnosticAttempts = latestDiag,
                    units = units,
                    materials = materials,
                    maxQuestions = 6
                )
            } else {
                emptyList()
            }
            val unitLabels = planned.map { item ->
                listOf(item.unit.code, item.unit.name).filter { it.isNotBlank() }.joinToString(": ")
            }

            if (latestRetake.isNotEmpty() && latestRetake.all { it.status == AttemptStatus.GRADED }) {
                rawRetakeAttempts = latestRetake.toMutableList()
                val summary = RetakeUtils.buildRetakeComparison(diagnosticAttempts, latestRetake)
                _uiState.update {
                    it.copy(
                        courseTitle = course?.title.orEmpty(),
                        isLoaded = true,
                        hasUnitsAndMaterials = hasReadyMaterial,
                        diagnosticBaselinePercent = baseline,
                        plannedUnitLabels = unitLabels,
                        previousRetakePercent = summary.afterScorePercent,
                        comparisonSummary = if (it.phase == RetakePhase.RESULTS) summary else it.comparisonSummary,
                        reviewItems = if (it.phase == RetakePhase.RESULTS) {
                            latestRetake.mapIndexed { idx, a -> a.toReviewItem(idx + 1) }
                        } else {
                            it.reviewItems
                        }
                    )
                }
                return@launch
            }

            if (latestRetake.isNotEmpty() && _uiState.value.phase == RetakePhase.SETUP) {
                rawRetakeAttempts = latestRetake.toMutableList()
                val firstPendingIdx = latestRetake.indexOfFirst { it.status == AttemptStatus.PENDING }
                val uiQuestions = latestRetake.map { it.toUiModel() }

                if (firstPendingIdx < 0) {
                    _uiState.update {
                        it.copy(
                            courseTitle = course?.title.orEmpty(),
                            isLoaded = true,
                            hasUnitsAndMaterials = hasReadyMaterial,
                            diagnosticBaselinePercent = baseline,
                            plannedUnitLabels = unitLabels,
                            runId = latestRetake.first().runId,
                            questions = uiQuestions,
                            phase = RetakePhase.GRADING
                        )
                    }
                    finishAndGradeRun(latestRetake.first().runId)
                } else {
                    val limit = latestRetake.first().timeLimitSeconds
                    val spent = latestRetake.sumOf { it.elapsedSeconds }
                    val remaining = (limit - spent).coerceAtLeast(60)
                    questionStartedAtMillis = System.currentTimeMillis()
                    _uiState.update {
                        it.copy(
                            courseTitle = course?.title.orEmpty(),
                            isLoaded = true,
                            hasUnitsAndMaterials = hasReadyMaterial,
                            diagnosticBaselinePercent = baseline,
                            plannedUnitLabels = unitLabels,
                            runId = latestRetake.first().runId,
                            questions = uiQuestions,
                            currentIndex = firstPendingIdx,
                            answerDraft = "",
                            confidenceSelected = null,
                            remainingSeconds = remaining,
                            totalLimitSeconds = limit,
                            phase = RetakePhase.IN_PROGRESS,
                            errorMessage = null
                        )
                    }
                    startTimer()
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    courseTitle = course?.title.orEmpty(),
                    isLoaded = true,
                    hasUnitsAndMaterials = hasReadyMaterial,
                    diagnosticBaselinePercent = baseline,
                    plannedUnitLabels = unitLabels
                )
            }
        }
    }

    fun viewLatestResults() {
        if (rawRetakeAttempts.isEmpty() || rawRetakeAttempts.any { it.status != AttemptStatus.GRADED }) return
        val summary = RetakeUtils.buildRetakeComparison(diagnosticAttempts, rawRetakeAttempts)
        _uiState.update {
            it.copy(
                runId = rawRetakeAttempts.first().runId,
                comparisonSummary = summary,
                reviewItems = rawRetakeAttempts.mapIndexed { idx, a -> a.toReviewItem(idx + 1) },
                phase = RetakePhase.RESULTS,
                errorMessage = null,
                syncError = null
            )
        }
    }

    fun startNewRetake() {
        val state = _uiState.value
        if (state.phase == RetakePhase.GENERATING && state.errorMessage == null) return
        if (state.phase == RetakePhase.GRADING) return

        timerJob?.cancel()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    phase = RetakePhase.GENERATING,
                    progressText = "Preparing new-seed retake questions from your slides...",
                    errorMessage = null,
                    syncedUid = null,
                    syncError = null
                )
            }
            try {
                val created = repository.generateRetakeRun { progress ->
                    _uiState.update { it.copy(progressText = progress) }
                }
                rawRetakeAttempts = created.toMutableList()
                val uiQuestions = created.map { it.toUiModel() }
                val limitSeconds = created.first().timeLimitSeconds
                questionStartedAtMillis = System.currentTimeMillis()

                _uiState.update {
                    it.copy(
                        phase = RetakePhase.IN_PROGRESS,
                        progressText = null,
                        errorMessage = null,
                        runId = created.first().runId,
                        questions = uiQuestions,
                        currentIndex = 0,
                        answerDraft = "",
                        confidenceSelected = null,
                        remainingSeconds = limitSeconds,
                        totalLimitSeconds = limitSeconds,
                        comparisonSummary = null,
                        reviewItems = emptyList(),
                        syncedUid = null,
                        syncError = null
                    )
                }
                startTimer()
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        phase = RetakePhase.GENERATING,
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
                phase = RetakePhase.SETUP,
                progressText = null,
                errorMessage = null,
                syncError = null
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
        if (state.phase != RetakePhase.IN_PROGRESS || isSubmittingAnswer) return
        val answer = state.answerDraft.trim()
        val confidence = state.confidenceSelected ?: return
        if (answer.isEmpty()) return

        advanceQuestion(answer = answer, confidence = confidence)
    }

    fun skipCurrentQuestion() {
        val state = _uiState.value
        if (state.phase != RetakePhase.IN_PROGRESS || isSubmittingAnswer) return
        advanceQuestion(answer = "", confidence = state.confidenceSelected ?: 1)
    }

    fun retrySyncResults() {
        val runId = _uiState.value.runId ?: return
        if (_uiState.value.isRetryingSync) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRetryingSync = true, syncError = null) }
            try {
                val (graded, uid) = repository.gradeAndSyncRetakeRun(runId)
                rawRetakeAttempts = graded.toMutableList()
                val summary = RetakeUtils.buildRetakeComparison(diagnosticAttempts, graded)
                _uiState.update {
                    it.copy(
                        isRetryingSync = false,
                        comparisonSummary = summary,
                        reviewItems = graded.mapIndexed { idx, a -> a.toReviewItem(idx + 1) },
                        syncedUid = uid,
                        syncError = null,
                        previousRetakePercent = summary.afterScorePercent
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isRetryingSync = false,
                        syncError = formatFriendlyError(e)
                    )
                }
            }
        }
    }

    private fun advanceQuestion(answer: String, confidence: Int) {
        val idx = _uiState.value.currentIndex
        val raw = rawRetakeAttempts.getOrNull(idx) ?: return
        val runId = _uiState.value.runId ?: raw.runId
        isSubmittingAnswer = true

        viewModelScope.launch {
            try {
                val elapsed = ((System.currentTimeMillis() - questionStartedAtMillis) / 1000L)
                    .toInt()
                    .coerceAtLeast(1)
                val saved = repository.saveAttemptResponse(raw, answer, confidence, elapsed)
                rawRetakeAttempts[idx] = saved

                if (idx < rawRetakeAttempts.lastIndex) {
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
                        it.copy(phase = RetakePhase.GRADING, errorMessage = null)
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
            while (_uiState.value.phase == RetakePhase.IN_PROGRESS && _uiState.value.remainingSeconds > 0) {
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
        if (_uiState.value.phase != RetakePhase.IN_PROGRESS) return
        val runId = _uiState.value.runId ?: return
        val currentIdx = _uiState.value.currentIndex
        val currentDraft = _uiState.value.answerDraft.trim()
        val currentConf = _uiState.value.confidenceSelected ?: 1

        viewModelScope.launch {
            _uiState.update { it.copy(phase = RetakePhase.GRADING, errorMessage = null) }
            val currentElapsed = ((System.currentTimeMillis() - questionStartedAtMillis) / 1000L)
                .toInt()
                .coerceAtLeast(1)

            for (i in rawRetakeAttempts.indices) {
                val item = rawRetakeAttempts[i]
                if (item.status == AttemptStatus.PENDING) {
                    val saved = if (i == currentIdx) {
                        repository.saveAttemptResponse(item, currentDraft, currentConf, currentElapsed)
                    } else {
                        repository.saveAttemptResponse(item, "", 1, 0)
                    }
                    rawRetakeAttempts[i] = saved
                }
            }
            finishAndGradeRun(runId)
        }
    }

    private suspend fun finishAndGradeRun(runId: String) {
        try {
            val (graded, uid) = repository.gradeAndSyncRetakeRun(runId)
            rawRetakeAttempts = graded.toMutableList()
            val summary = RetakeUtils.buildRetakeComparison(diagnosticAttempts, graded)
            _uiState.update {
                it.copy(
                    phase = RetakePhase.RESULTS,
                    comparisonSummary = summary,
                    reviewItems = graded.mapIndexed { idx, a -> a.toReviewItem(idx + 1) },
                    syncedUid = uid,
                    syncError = null,
                    errorMessage = null,
                    previousRetakePercent = summary.afterScorePercent
                )
            }
        } catch (e: Exception) {
            val gradedLocal = runCatching { repository.getLatestRetakeAttempts() }.getOrNull().orEmpty()
            if (gradedLocal.isNotEmpty() && gradedLocal.all { it.status == AttemptStatus.GRADED }) {
                rawRetakeAttempts = gradedLocal.toMutableList()
                val summary = RetakeUtils.buildRetakeComparison(diagnosticAttempts, gradedLocal)
                _uiState.update {
                    it.copy(
                        phase = RetakePhase.RESULTS,
                        comparisonSummary = summary,
                        reviewItems = gradedLocal.mapIndexed { idx, a -> a.toReviewItem(idx + 1) },
                        syncedUid = null,
                        syncError = formatFriendlyError(e),
                        previousRetakePercent = summary.afterScorePercent
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        phase = RetakePhase.SETUP,
                        errorMessage = formatFriendlyError(e)
                    )
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
    }

    private fun AttemptEntity.toUiModel(): RetakeQuestionUiModel {
        return RetakeQuestionUiModel(
            attemptId = id,
            unitCode = unitCode,
            unitName = unitName,
            orderIndex = orderIndex,
            format = format,
            prompt = prompt,
            options = DiagnosticParser.parseOptionsJson(optionsJson),
            sourceReference = sourceReference,
            isValidated = isValidated,
            seed = seed
        )
    }

    private fun AttemptEntity.toReviewItem(orderNumber: Int): RetakeReviewItem {
        val options = DiagnosticParser.parseOptionsJson(optionsJson)
        val studentRaw = studentAnswer?.trim().orEmpty()
        val studentDisplay = when {
            studentRaw.isEmpty() -> "(Skipped / Blank)"
            format == QuestionFormat.MULTIPLE_CHOICE -> {
                val idx = studentRaw.uppercase().firstOrNull()?.minus('A') ?: -1
                val optText = options.getOrNull(idx)
                if (optText != null) "$studentRaw. $optText" else studentRaw
            }
            else -> studentRaw
        }
        val expectedDisplay = if (format == QuestionFormat.MULTIPLE_CHOICE) {
            val idx = correctAnswer.trim().uppercase().firstOrNull()?.minus('A') ?: -1
            val optText = options.getOrNull(idx)
            if (optText != null) "${correctAnswer.trim()}. $optText" else correctAnswer
        } else {
            correctAnswer
        }

        val scorePct = (ScorecardUtils.effectiveScore(this) * 100.0).roundToInt().coerceIn(0, 100)
        return RetakeReviewItem(
            orderNumber = orderNumber,
            unitCode = unitCode,
            unitName = unitName,
            formatLabel = when (format) {
                QuestionFormat.MULTIPLE_CHOICE -> "Multiple Choice"
                QuestionFormat.FILL_BLANK -> "Fill in the Blank"
                QuestionFormat.SHORT_ANSWER -> "Short Answer"
                else -> format
            },
            prompt = prompt,
            studentAnswerDisplay = studentDisplay,
            expectedAnswerDisplay = expectedDisplay,
            isCorrect = isCorrect == true,
            scorePercent = scorePct,
            confidence = confidenceBeforeAnswer,
            elapsedSeconds = elapsedSeconds,
            sourceReference = sourceReference,
            feedback = graderFeedback.orEmpty()
        )
    }

    private fun formatFriendlyError(e: Exception): String {
        val raw = e.localizedMessage ?: e.javaClass.simpleName
        return when {
            raw.contains("PERMISSION_DENIED", ignoreCase = true) ->
                "Firebase blocked saving your retake (PERMISSION_DENIED). Make sure Firestore rules are deployed, then tap Retry."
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
                        attemptDao = db.attemptDao(),
                        calibrationDao = db.calibrationDao(),
                        knowledgeMapDao = db.knowledgeMapDao(),
                        studyPlanDao = db.studyPlanDao(),
                        sessionContractDao = db.sessionContractDao()
                    )
                    return RetakeViewModel(repository) as T
                }
            }
        }
    }
}
