package com.jpkm.gaslockin.ui.session

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.jpkm.gaslockin.data.ActiveTeachingSession
import com.jpkm.gaslockin.data.AppDatabase
import com.jpkm.gaslockin.data.CourseRepository
import com.jpkm.gaslockin.data.DiagnosticSelectionUtils
import com.jpkm.gaslockin.data.MasteryStatus
import com.jpkm.gaslockin.data.SessionContractEntity
import com.jpkm.gaslockin.data.SessionContractUtils
import com.jpkm.gaslockin.data.SessionStatus
import com.jpkm.gaslockin.data.TeachingTaskOutcome
import com.jpkm.gaslockin.data.UnitEntity
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class EmbeddedTaskPhase {
    IDLE,
    GENERATING,
    STUDYING,
    GRADING,
    REVIEW
}

data class InAppSessionUiState(
    val courseTitle: String = "",
    val session: SessionContractEntity? = null,
    val unit: UnitEntity? = null,
    val matchedFileName: String = "",
    val masteryStatus: String = MasteryStatus.UNTESTED,
    val isLoading: Boolean = true,
    val isActionBusy: Boolean = false,
    val remainingSeconds: Int = 0,
    val elapsedSeconds: Int = 0,
    val markedPlanDone: Boolean = false,
    val syncedUid: String? = null,
    val syncError: String? = null,
    val errorMessage: String? = null,
    val embeddedPhase: EmbeddedTaskPhase = EmbeddedTaskPhase.IDLE,
    val embeddedStatusMessage: String? = null,
    val embeddedAttemptNumber: Int = 1,
    val embeddedSession: ActiveTeachingSession? = null,
    val embeddedAnswerDraft: String = "",
    val embeddedConfidence: Int? = null,
    val embeddedTaskElapsedSeconds: Int = 0,
    val embeddedOutcome: TeachingTaskOutcome? = null,
    val embeddedError: String? = null
) {
    val isSessionActive: Boolean
        get() = session?.status == SessionStatus.ACTIVE
}

class InAppSessionViewModel(
    private val repository: CourseRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(InAppSessionUiState())
    val uiState: StateFlow<InAppSessionUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null
    private var loadedSessionId: Long? = null

    fun load(sessionId: Long?) {
        val current = _uiState.value.session
        if (current != null &&
            current.status == SessionStatus.ACTIVE &&
            (sessionId == null || current.id == sessionId)
        ) {
            return
        }
        if (loadedSessionId != null && loadedSessionId == sessionId && current != null) {
            return
        }

        timerJob?.cancel()
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val course = repository.getCourseSnapshot()
                val units = repository.getConfirmedUnitsSnapshot()
                val materials = repository.getMaterialsSnapshot()
                val kmByUnitId = repository.getKnowledgeMapSnapshot().associateBy { it.unitId }

                var contract = when {
                    sessionId != null -> repository.getSessionContractById(sessionId)
                    else -> repository.getActiveSessionContract() ?: repository.getLatestSessionContract()
                }

                if (contract == null) {
                    _uiState.update {
                        it.copy(
                            courseTitle = course?.title.orEmpty(),
                            session = null,
                            isLoading = false,
                            errorMessage = "No session contract found. Please create one in Step 8 first."
                        )
                    }
                    return@launch
                }

                var syncUid: String? = null
                var syncErr: String? = null
                if (contract.status == SessionStatus.PLANNED) {
                    val (activated, syncRes) = repository.activateSessionContract(contract.id)
                    contract = activated
                    syncUid = syncRes.first
                    syncErr = syncRes.second?.let(::formatFriendlyMessage)
                }

                loadedSessionId = contract.id
                val targetUnit = units.firstOrNull { it.id == contract.unitId }
                val matchedFile = if (targetUnit != null && materials.isNotEmpty()) {
                    DiagnosticSelectionUtils.matchMaterialForUnit(targetUnit, materials).displayName
                } else {
                    ""
                }
                val mastery = kmByUnitId[contract.unitId]?.masteryStatus ?: MasteryStatus.UNTESTED

                val now = System.currentTimeMillis()
                val remaining = SessionContractUtils.computeRemainingSeconds(contract.plannedEndMillis, now)
                val endRef = contract.endedAtMillis ?: now
                val elapsed = ((endRef - contract.plannedStartMillis) / 1000L).toInt().coerceAtLeast(0)

                _uiState.update {
                    it.copy(
                        courseTitle = course?.title.orEmpty(),
                        session = contract,
                        unit = targetUnit,
                        matchedFileName = matchedFile,
                        masteryStatus = mastery,
                        isLoading = false,
                        remainingSeconds = remaining,
                        elapsedSeconds = elapsed,
                        syncedUid = syncUid,
                        syncError = syncErr,
                        errorMessage = null,
                        embeddedPhase = EmbeddedTaskPhase.IDLE,
                        embeddedStatusMessage = null,
                        embeddedAttemptNumber = 1,
                        embeddedSession = null,
                        embeddedAnswerDraft = "",
                        embeddedConfidence = null,
                        embeddedTaskElapsedSeconds = 0,
                        embeddedOutcome = null,
                        embeddedError = null
                    )
                }

                if (contract.status == SessionStatus.ACTIVE) {
                    startTicker()
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = formatFriendlyMessage(e.localizedMessage ?: e.javaClass.simpleName)
                    )
                }
            }
        }
    }

    fun startGuidedTask() {
        launchEmbeddedTask(attemptNumber = 1, previousMisconception = null)
    }

    fun retryGuidedTaskAnalogy() {
        val state = _uiState.value
        val outcome = state.embeddedOutcome
        val feedback = outcome?.gradedAttempt?.graderFeedback
            ?.takeIf { it.isNotBlank() }
            ?: outcome?.gradedAttempt?.correctAnswer?.let { "Expected answer was: $it" }
        launchEmbeddedTask(
            attemptNumber = state.embeddedAttemptNumber + 1,
            previousMisconception = feedback
        )
    }

    fun onEmbeddedAnswerChange(value: String) {
        _uiState.update { it.copy(embeddedAnswerDraft = value, embeddedError = null) }
    }

    fun onEmbeddedConfidenceSelected(level: Int) {
        _uiState.update { it.copy(embeddedConfidence = level.coerceIn(1, 5), embeddedError = null) }
    }

    fun submitGuidedTaskAnswer() {
        val state = _uiState.value
        if (state.embeddedPhase != EmbeddedTaskPhase.STUDYING) return
        val session = state.session ?: return
        val unit = state.unit ?: return
        val activeTask = state.embeddedSession ?: return
        val answer = state.embeddedAnswerDraft.trim()
        val confidence = state.embeddedConfidence ?: return
        if (answer.isEmpty()) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    embeddedPhase = EmbeddedTaskPhase.GRADING,
                    embeddedError = null
                )
            }
            try {
                val rawOutcome = repository.gradeAndSyncTeachingTask(
                    attempt = activeTask.attempt,
                    unit = unit,
                    planDayId = session.planDayId,
                    answer = answer,
                    confidence = confidence,
                    elapsedSeconds = state.embeddedTaskElapsedSeconds
                )
                val formattedOutcome = rawOutcome.copy(
                    syncError = rawOutcome.syncError?.let(::formatFriendlyMessage)
                )

                if (formattedOutcome.passed && session.status == SessionStatus.ACTIVE) {
                    val (completed, syncRes) = repository.completeSessionContract(
                        session = session,
                        markPlanDayDone = true
                    )
                    timerJob?.cancel()
                    val endMillis = completed.endedAtMillis ?: System.currentTimeMillis()
                    val elapsed = ((endMillis - completed.plannedStartMillis) / 1000L).toInt().coerceAtLeast(0)
                    _uiState.update {
                        it.copy(
                            session = completed,
                            masteryStatus = formattedOutcome.updatedKnowledgeEntry.masteryStatus,
                            elapsedSeconds = elapsed,
                            markedPlanDone = formattedOutcome.markedPlanDone || session.planDayId != null,
                            syncedUid = syncRes.first ?: formattedOutcome.syncedUid,
                            syncError = syncRes.second?.let(::formatFriendlyMessage),
                            embeddedPhase = EmbeddedTaskPhase.REVIEW,
                            embeddedOutcome = formattedOutcome,
                            embeddedError = null
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            masteryStatus = formattedOutcome.updatedKnowledgeEntry.masteryStatus,
                            embeddedPhase = EmbeddedTaskPhase.REVIEW,
                            embeddedOutcome = formattedOutcome,
                            embeddedError = null
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        embeddedPhase = EmbeddedTaskPhase.STUDYING,
                        embeddedError = formatFriendlyMessage(e.localizedMessage ?: e.javaClass.simpleName)
                    )
                }
            }
        }
    }

    fun completeTargetNow() {
        val state = _uiState.value
        val session = state.session ?: return
        if (state.isActionBusy || session.status != SessionStatus.ACTIVE) return

        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true, errorMessage = null) }
            try {
                val (completed, syncRes) = repository.completeSessionContract(
                    session = session,
                    markPlanDayDone = true
                )
                timerJob?.cancel()
                val endMillis = completed.endedAtMillis ?: System.currentTimeMillis()
                val elapsed = ((endMillis - completed.plannedStartMillis) / 1000L).toInt().coerceAtLeast(0)
                _uiState.update {
                    it.copy(
                        session = completed,
                        isActionBusy = false,
                        elapsedSeconds = elapsed,
                        markedPlanDone = session.planDayId != null,
                        syncedUid = syncRes.first,
                        syncError = syncRes.second?.let(::formatFriendlyMessage),
                        errorMessage = null
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isActionBusy = false,
                        errorMessage = formatFriendlyMessage(e.localizedMessage ?: e.javaClass.simpleName)
                    )
                }
            }
        }
    }

    fun confirmEarlyExit(exitReason: String) {
        val state = _uiState.value
        val session = state.session ?: return
        if (state.isActionBusy || session.status != SessionStatus.ACTIVE) return
        if (!SessionContractUtils.isValidExitReason(exitReason)) return

        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true, errorMessage = null) }
            try {
                val (exited, syncRes) = repository.exitSessionContractEarly(
                    session = session,
                    exitReason = exitReason
                )
                timerJob?.cancel()
                val endMillis = exited.endedAtMillis ?: System.currentTimeMillis()
                val elapsed = ((endMillis - exited.plannedStartMillis) / 1000L).toInt().coerceAtLeast(0)
                _uiState.update {
                    it.copy(
                        session = exited,
                        isActionBusy = false,
                        elapsedSeconds = elapsed,
                        syncedUid = syncRes.first,
                        syncError = syncRes.second?.let(::formatFriendlyMessage),
                        errorMessage = null
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isActionBusy = false,
                        errorMessage = formatFriendlyMessage(e.localizedMessage ?: e.javaClass.simpleName)
                    )
                }
            }
        }
    }

    fun retrySyncSession() {
        val state = _uiState.value
        val session = state.session ?: return
        if (state.isActionBusy) return

        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true, syncError = null) }
            try {
                val uid = repository.syncSessionContract(session)
                _uiState.update {
                    it.copy(isActionBusy = false, syncedUid = uid, syncError = null)
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isActionBusy = false,
                        syncError = formatFriendlyMessage(e.localizedMessage ?: e.javaClass.simpleName)
                    )
                }
            }
        }
    }

    private fun launchEmbeddedTask(
        attemptNumber: Int,
        previousMisconception: String?
    ) {
        val state = _uiState.value
        val unit = state.unit
        if (unit == null) {
            _uiState.update {
                it.copy(embeddedError = "Confirm your unit and files in Steps 1–2 to load guided examples.")
            }
            return
        }
        if (state.embeddedPhase == EmbeddedTaskPhase.GENERATING || state.embeddedPhase == EmbeddedTaskPhase.GRADING) {
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    embeddedPhase = EmbeddedTaskPhase.GENERATING,
                    embeddedStatusMessage = "Loading worked example & practice task...",
                    embeddedError = null
                )
            }
            try {
                val session = repository.generateTeachingSession(
                    unit = unit,
                    masteryStatus = state.masteryStatus,
                    attemptNumber = attemptNumber,
                    previousMisconception = previousMisconception,
                    onProgress = { msg ->
                        _uiState.update { it.copy(embeddedStatusMessage = msg) }
                    }
                )
                _uiState.update {
                    it.copy(
                        embeddedPhase = EmbeddedTaskPhase.STUDYING,
                        embeddedStatusMessage = null,
                        embeddedAttemptNumber = attemptNumber,
                        embeddedSession = session,
                        embeddedAnswerDraft = "",
                        embeddedConfidence = null,
                        embeddedTaskElapsedSeconds = 0,
                        embeddedOutcome = null,
                        embeddedError = null
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        embeddedPhase = if (state.embeddedOutcome != null) {
                            EmbeddedTaskPhase.REVIEW
                        } else {
                            EmbeddedTaskPhase.IDLE
                        },
                        embeddedStatusMessage = null,
                        embeddedError = formatFriendlyMessage(e.localizedMessage ?: e.javaClass.simpleName)
                    )
                }
            }
        }
    }

    private fun startTicker() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                val state = _uiState.value
                val session = state.session ?: break
                if (session.status != SessionStatus.ACTIVE) break

                val now = System.currentTimeMillis()
                val remaining = SessionContractUtils.computeRemainingSeconds(session.plannedEndMillis, now)
                val elapsed = ((now - session.plannedStartMillis) / 1000L).toInt().coerceAtLeast(0)
                val taskTick = if (state.embeddedPhase == EmbeddedTaskPhase.STUDYING) {
                    state.embeddedTaskElapsedSeconds + 1
                } else {
                    state.embeddedTaskElapsedSeconds
                }

                _uiState.update {
                    it.copy(
                        remainingSeconds = remaining,
                        elapsedSeconds = elapsed,
                        embeddedTaskElapsedSeconds = taskTick
                    )
                }
                delay(1_000L)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
    }

    private fun formatFriendlyMessage(raw: String): String {
        return when {
            raw.contains("PERMISSION_DENIED", ignoreCase = true) ->
                "Firebase blocked saving your session (PERMISSION_DENIED). Make sure Firestore rules are deployed, then tap Retry."
            raw.contains("QUOTA", ignoreCase = true) || raw.contains("429") ->
                "Free-tier Gemini rate limit reached. Wait ~30 seconds and tap Retry."
            raw.contains("high demand", ignoreCase = true) || raw.contains("503") ->
                "Gemini is busy right now. Please tap Retry in a few seconds."
            raw.contains("Unable to resolve host", ignoreCase = true) || raw.contains("network", ignoreCase = true) ->
                "No internet connection on the phone. Saved locally; reconnect and tap Retry Sync."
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
                    return InAppSessionViewModel(repository) as T
                }
            }
        }
    }
}
