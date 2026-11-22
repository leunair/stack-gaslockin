package com.jpkm.gaslockin.ui.prediction

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.jpkm.gaslockin.data.AppDatabase
import com.jpkm.gaslockin.data.AttemptStatus
import com.jpkm.gaslockin.data.CalibrationUtils
import com.jpkm.gaslockin.data.CourseRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ScorePredictionUiState(
    val courseTitle: String = "",
    val runId: String? = null,
    val totalQuestions: Int = 0,
    val answeredCount: Int = 0,
    val skippedCount: Int = 0,
    val totalElapsedSeconds: Int = 0,
    val averageConfidence: Double = 0.0,
    val predictedScore: Int = 50,
    val predictedScoreText: String = "50",
    val lockedPredictedScore: Int? = null,
    val isSubmitting: Boolean = false,
    val syncedUid: String? = null,
    val errorMessage: String? = null,
    val isLoaded: Boolean = false
)

class ScorePredictionViewModel(
    private val repository: CourseRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScorePredictionUiState())
    val uiState: StateFlow<ScorePredictionUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observeCourse().collect { course ->
                _uiState.update { it.copy(courseTitle = course?.title.orEmpty()) }
            }
        }
        refresh()
    }

    fun refresh() {
        if (_uiState.value.isSubmitting) return
        viewModelScope.launch {
            val attempts = runCatching { repository.getLatestDiagnosticAttempts() }.getOrNull().orEmpty()
            val isCompletedRun = attempts.isNotEmpty() && attempts.all { it.status == AttemptStatus.GRADED }
            if (!isCompletedRun) {
                _uiState.update { it.copy(runId = null, totalQuestions = 0, isLoaded = true) }
                return@launch
            }

            val runId = attempts.first().runId
            val answered = attempts.count { !it.studentAnswer.isNullOrBlank() }
            val skipped = attempts.size - answered
            val elapsed = attempts.sumOf { it.elapsedSeconds }
            val avgConfidence = CalibrationUtils.computeAverageConfidence(attempts)
            val existingCalibration = runCatching { repository.getCalibrationForRun(runId) }.getOrNull()

            _uiState.update { state ->
                val sameRun = state.runId == runId && state.isLoaded
                val locked = existingCalibration?.predictedScore
                val basePrediction = if (sameRun) state.predictedScore else 50
                state.copy(
                    runId = runId,
                    totalQuestions = attempts.size,
                    answeredCount = answered,
                    skippedCount = skipped,
                    totalElapsedSeconds = elapsed,
                    averageConfidence = avgConfidence,
                    predictedScore = locked ?: basePrediction,
                    predictedScoreText = (locked ?: basePrediction).toString(),
                    lockedPredictedScore = locked,
                    syncedUid = if (sameRun) state.syncedUid else null,
                    errorMessage = if (sameRun) state.errorMessage else null,
                    isLoaded = true
                )
            }
        }
    }

    fun onSliderChange(value: Float) {
        if (_uiState.value.lockedPredictedScore != null || _uiState.value.isSubmitting) return
        val rounded = value.toInt().coerceIn(0, 100)
        _uiState.update {
            it.copy(
                predictedScore = rounded,
                predictedScoreText = rounded.toString(),
                errorMessage = null
            )
        }
    }

    fun onScoreTextChange(text: String) {
        if (_uiState.value.lockedPredictedScore != null || _uiState.value.isSubmitting) return
        val digitsOnly = text.filter { it.isDigit() }.take(3)
        val parsed = CalibrationUtils.parseScoreInput(digitsOnly)
        _uiState.update { state ->
            state.copy(
                predictedScoreText = digitsOnly,
                predictedScore = parsed ?: state.predictedScore,
                errorMessage = null
            )
        }
    }

    fun lockPredictionAndSync() {
        val state = _uiState.value
        if (state.isSubmitting) return
        val runId = state.runId ?: run {
            _uiState.update { it.copy(errorMessage = "Complete Step 3's diagnostic test first.") }
            return
        }
        val predictionToSave = state.lockedPredictedScore
            ?: CalibrationUtils.parseScoreInput(state.predictedScoreText)
            ?: run {
                _uiState.update { it.copy(errorMessage = "Enter a whole number between 0 and 100.") }
                return
            }

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            try {
                val (saved, uid) = repository.saveAndSyncScorePrediction(runId, predictionToSave)
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        predictedScore = saved.predictedScore,
                        predictedScoreText = saved.predictedScore.toString(),
                        lockedPredictedScore = saved.predictedScore,
                        syncedUid = uid,
                        errorMessage = null
                    )
                }
            } catch (e: Exception) {
                val persisted = runCatching { repository.getCalibrationForRun(runId) }.getOrNull()
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        lockedPredictedScore = persisted?.predictedScore ?: it.lockedPredictedScore,
                        syncedUid = null,
                        errorMessage = formatFriendlyError(e)
                    )
                }
            }
        }
    }

    fun retrySync() {
        lockPredictionAndSync()
    }

    private fun formatFriendlyError(e: Exception): String {
        val raw = e.localizedMessage ?: e.javaClass.simpleName
        return when {
            raw.contains("PERMISSION_DENIED", ignoreCase = true) ->
                "Firebase blocked this save (PERMISSION_DENIED). Make sure Firestore rules are deployed, then tap Retry."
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
                        calibrationDao = db.calibrationDao()
                    )
                    return ScorePredictionViewModel(repository) as T
                }
            }
        }
    }
}
