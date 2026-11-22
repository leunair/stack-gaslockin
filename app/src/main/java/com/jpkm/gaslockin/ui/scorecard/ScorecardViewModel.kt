package com.jpkm.gaslockin.ui.scorecard

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.jpkm.gaslockin.data.AppDatabase
import com.jpkm.gaslockin.data.AttemptEntity
import com.jpkm.gaslockin.data.AttemptStatus
import com.jpkm.gaslockin.data.CalibrationInterpretation
import com.jpkm.gaslockin.data.CourseRepository
import com.jpkm.gaslockin.data.DiagnosticParser
import com.jpkm.gaslockin.data.FormatBreakdown
import com.jpkm.gaslockin.data.KnowledgeMapEntryEntity
import com.jpkm.gaslockin.data.MasteryStatus
import com.jpkm.gaslockin.data.QuestionFormat
import com.jpkm.gaslockin.data.ScorecardUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

data class TestedUnitRow(
    val entry: KnowledgeMapEntryEntity,
    val accuracyPercent: Int,
    val masteryLabel: String,
    val pastPaperWeight: Int?
)

data class QuestionReviewRow(
    val id: Long,
    val orderNumber: Int,
    val unitCode: String,
    val unitName: String,
    val formatLabel: String,
    val prompt: String,
    val studentAnswerDisplay: String,
    val expectedAnswerDisplay: String,
    val confidence: Int?,
    val scorePercent: Int,
    val isCorrect: Boolean,
    val elapsedSeconds: Int,
    val sourceReference: String,
    val isValidated: Boolean,
    val feedback: String
)

data class ScorecardUiState(
    val courseTitle: String = "",
    val runId: String? = null,
    val isUnlocked: Boolean = false,
    val predictedScore: Int = 0,
    val actualScore: Int = 0,
    val calibrationGap: Int = 0,
    val averageConfidence: Double = 0.0,
    val interpretation: CalibrationInterpretation? = null,
    val confidenceNote: String? = null,
    val formatBreakdowns: List<FormatBreakdown> = emptyList(),
    val testedUnits: List<TestedUnitRow> = emptyList(),
    val untestedUnitsCount: Int = 0,
    val totalUnitsCount: Int = 0,
    val questionReviews: List<QuestionReviewRow> = emptyList(),
    val isSyncing: Boolean = false,
    val syncedUid: String? = null,
    val errorMessage: String? = null,
    val isLoaded: Boolean = false
)

class ScorecardViewModel(
    private val repository: CourseRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScorecardUiState())
    val uiState: StateFlow<ScorecardUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observeCourse().collect { course ->
                _uiState.update { it.copy(courseTitle = course?.title.orEmpty()) }
            }
        }
        refresh()
    }

    fun refresh() {
        if (_uiState.value.isSyncing) return
        viewModelScope.launch {
            val attempts = runCatching { repository.getLatestDiagnosticAttempts() }.getOrNull().orEmpty()
            val isRunCompleted = attempts.isNotEmpty() && attempts.all { it.status == AttemptStatus.GRADED }
            val runId = if (isRunCompleted) attempts.first().runId else null
            val calibration = if (runId != null) {
                runCatching { repository.getCalibrationForRun(runId) }.getOrNull()
            } else {
                null
            }

            if (runId == null || calibration == null) {
                _uiState.update {
                    it.copy(
                        runId = runId,
                        isUnlocked = false,
                        isLoaded = true,
                        errorMessage = null
                    )
                }
                return@launch
            }

            val units = runCatching { repository.getConfirmedUnitsSnapshot() }.getOrNull().orEmpty()
            val unitsById = units.associateBy { it.id }

            // Compute and store knowledge map entries locally first so scorecard always works offline.
            val entries = runCatching { repository.buildAndSaveKnowledgeMapLocal(runId) }
                .getOrNull()
                .orEmpty()

            val testedUnits = entries
                .filter { it.masteryStatus != MasteryStatus.UNTESTED }
                .sortedWith(
                    compareBy<KnowledgeMapEntryEntity> { it.diagnosticAccuracy ?: 0.0 }
                        .thenByDescending { unitsById[it.unitId]?.pastPaperWeight ?: 0 }
                        .thenBy { it.unitId }
                )
                .map { entry ->
                    TestedUnitRow(
                        entry = entry,
                        accuracyPercent = ((entry.diagnosticAccuracy ?: 0.0) * 100.0).roundToInt(),
                        masteryLabel = ScorecardUtils.masteryLabel(entry.masteryStatus),
                        pastPaperWeight = unitsById[entry.unitId]?.pastPaperWeight
                    )
                }

            val untestedCount = entries.count { it.masteryStatus == MasteryStatus.UNTESTED }
            val interpretation = ScorecardUtils.interpretCalibrationGap(
                predictedScore = calibration.predictedScore,
                actualScore = calibration.actualScore
            )
            val formatBreakdowns = ScorecardUtils.buildFormatBreakdowns(attempts)
            val confidenceNote = ScorecardUtils.buildConfidenceCalibrationNote(attempts)
            val reviews = attempts.mapIndexed { index, attempt -> attempt.toReviewRow(index) }

            val previousRunId = _uiState.value.runId
            val previousUid = _uiState.value.syncedUid

            _uiState.update {
                it.copy(
                    runId = runId,
                    isUnlocked = true,
                    predictedScore = calibration.predictedScore,
                    actualScore = calibration.actualScore,
                    calibrationGap = calibration.calibrationGap,
                    averageConfidence = calibration.averageConfidence,
                    interpretation = interpretation,
                    confidenceNote = confidenceNote,
                    formatBreakdowns = formatBreakdowns,
                    testedUnits = testedUnits,
                    untestedUnitsCount = untestedCount,
                    totalUnitsCount = entries.size,
                    questionReviews = reviews,
                    isLoaded = true,
                    errorMessage = null
                )
            }

            if (previousRunId != runId || previousUid == null) {
                syncKnowledgeMapInternal()
            }
        }
    }

    fun retrySync() {
        if (_uiState.value.isSyncing) return
        viewModelScope.launch {
            syncKnowledgeMapInternal()
        }
    }

    private suspend fun syncKnowledgeMapInternal() {
        _uiState.update { it.copy(isSyncing = true, errorMessage = null) }
        try {
            val uid = repository.syncSavedKnowledgeMap()
            _uiState.update {
                it.copy(
                    isSyncing = false,
                    syncedUid = uid,
                    errorMessage = null
                )
            }
        } catch (e: Exception) {
            _uiState.update {
                it.copy(
                    isSyncing = false,
                    syncedUid = null,
                    errorMessage = formatFriendlyError(e)
                )
            }
        }
    }

    private fun AttemptEntity.toReviewRow(index: Int): QuestionReviewRow {
        val options = DiagnosticParser.parseOptionsJson(optionsJson)
        val studentDisplay = formatStudentAnswer(this, options)
        val expectedDisplay = formatExpectedAnswer(this, options)
        val scorePct = (ScorecardUtils.effectiveScore(this) * 100.0).roundToInt()
        val formatLabel = when (format) {
            QuestionFormat.MULTIPLE_CHOICE -> "Multiple Choice"
            QuestionFormat.FILL_BLANK -> "Fill in the Blank"
            else -> "Short Answer"
        }

        return QuestionReviewRow(
            id = id,
            orderNumber = index + 1,
            unitCode = unitCode,
            unitName = unitName,
            formatLabel = formatLabel,
            prompt = prompt,
            studentAnswerDisplay = studentDisplay,
            expectedAnswerDisplay = expectedDisplay,
            confidence = confidenceBeforeAnswer,
            scorePercent = scorePct,
            isCorrect = isCorrect ?: (scorePct >= 70),
            elapsedSeconds = elapsedSeconds,
            sourceReference = sourceReference,
            isValidated = isValidated,
            feedback = graderFeedback.orEmpty().ifBlank { rubric }
        )
    }

    private fun formatStudentAnswer(attempt: AttemptEntity, options: List<String>): String {
        val raw = attempt.studentAnswer?.trim().orEmpty()
        if (raw.isEmpty()) return "Skipped (no answer)"
        if (attempt.format != QuestionFormat.MULTIPLE_CHOICE || options.size < 4) return raw
        val letter = raw.firstOrNull()?.uppercaseChar() ?: return raw
        val optionIndex = letter - 'A'
        return if (optionIndex in options.indices) {
            "$letter. ${options[optionIndex]}"
        } else {
            raw
        }
    }

    private fun formatExpectedAnswer(attempt: AttemptEntity, options: List<String>): String {
        val raw = attempt.correctAnswer.trim()
        if (attempt.format != QuestionFormat.MULTIPLE_CHOICE || options.size < 4) return raw
        val letter = raw.firstOrNull()?.uppercaseChar() ?: return raw
        val optionIndex = letter - 'A'
        return if (optionIndex in options.indices) {
            "$letter. ${options[optionIndex]}"
        } else {
            raw
        }
    }

    private fun formatFriendlyError(e: Exception): String {
        val raw = e.localizedMessage ?: e.javaClass.simpleName
        return when {
            raw.contains("PERMISSION_DENIED", ignoreCase = true) ->
                "Firebase blocked syncing your knowledge map (PERMISSION_DENIED). Make sure Firestore rules are deployed, then tap Retry."
            raw.contains("Unable to resolve host", ignoreCase = true) || raw.contains("network", ignoreCase = true) ->
                "No internet connection on the phone. Your scorecard is saved locally; reconnect and tap Retry."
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
                        knowledgeMapDao = db.knowledgeMapDao()
                    )
                    return ScorecardViewModel(repository) as T
                }
            }
        }
    }
}
