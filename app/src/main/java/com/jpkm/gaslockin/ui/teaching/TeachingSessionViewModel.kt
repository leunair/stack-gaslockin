package com.jpkm.gaslockin.ui.teaching

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.jpkm.gaslockin.data.ActiveTeachingSession
import com.jpkm.gaslockin.data.AppDatabase
import com.jpkm.gaslockin.data.CourseRepository
import com.jpkm.gaslockin.data.DiagnosticSelectionUtils
import com.jpkm.gaslockin.data.MasteryStatus
import com.jpkm.gaslockin.data.PlanDayEntity
import com.jpkm.gaslockin.data.PlanTreatment
import com.jpkm.gaslockin.data.TeachingSessionParser
import com.jpkm.gaslockin.data.TeachingTaskOutcome
import com.jpkm.gaslockin.data.UnitEntity
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class TeachingPhase {
    READY,
    GENERATING,
    STUDYING,
    GRADING,
    REVIEW
}

data class TeachingUnitOption(
    val unit: UnitEntity,
    val planDay: PlanDayEntity?,
    val masteryStatus: String,
    val matchedFileName: String,
    val isCompleted: Boolean
)

data class TeachingSessionUiState(
    val courseTitle: String = "",
    val isLoaded: Boolean = false,
    val hasUnitsAndMaterials: Boolean = false,
    val unitOptions: List<TeachingUnitOption> = emptyList(),
    val selectedUnitId: Long? = null,
    val phase: TeachingPhase = TeachingPhase.READY,
    val statusMessage: String? = null,
    val attemptNumber: Int = 1,
    val activeSession: ActiveTeachingSession? = null,
    val answerDraft: String = "",
    val selectedConfidence: Int? = null,
    val elapsedSeconds: Int = 0,
    val lastOutcome: TeachingTaskOutcome? = null,
    val errorMessage: String? = null,
    val isRetryingSync: Boolean = false
) {
    val selectedUnitOption: TeachingUnitOption?
        get() = unitOptions.firstOrNull { it.unit.id == selectedUnitId } ?: unitOptions.firstOrNull()

    val hasNextIncompleteUnit: Boolean
        get() = unitOptions.any { !it.isCompleted && it.unit.id != selectedUnitId }
}

class TeachingSessionViewModel(
    private val repository: CourseRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(TeachingSessionUiState())
    val uiState: StateFlow<TeachingSessionUiState> = _uiState.asStateFlow()

    private var elapsedTickerJob: Job? = null

    init {
        refresh()
    }

    fun refresh() {
        val currentPhase = _uiState.value.phase
        if (currentPhase == TeachingPhase.GENERATING || currentPhase == TeachingPhase.GRADING) {
            return
        }

        viewModelScope.launch {
            val snapshot = loadSnapshotData()
            _uiState.update { state ->
                val validSelection = state.selectedUnitId?.takeIf { id ->
                    snapshot.options.any { it.unit.id == id }
                }
                val resolvedSelection = if (state.phase == TeachingPhase.STUDYING && validSelection != null) {
                    validSelection
                } else {
                    validSelection ?: snapshot.defaultUnitId
                }

                state.copy(
                    courseTitle = snapshot.courseTitle,
                    isLoaded = true,
                    hasUnitsAndMaterials = snapshot.hasUnitsAndMaterials,
                    unitOptions = snapshot.options,
                    selectedUnitId = resolvedSelection
                )
            }
        }
    }

    fun selectUnit(unitId: Long) {
        val currentPhase = _uiState.value.phase
        if (currentPhase == TeachingPhase.GENERATING || currentPhase == TeachingPhase.GRADING) return
        if (_uiState.value.unitOptions.none { it.unit.id == unitId }) return

        elapsedTickerJob?.cancel()
        _uiState.update {
            it.copy(
                selectedUnitId = unitId,
                phase = TeachingPhase.READY,
                statusMessage = null,
                attemptNumber = 1,
                activeSession = null,
                answerDraft = "",
                selectedConfidence = null,
                elapsedSeconds = 0,
                lastOutcome = null,
                errorMessage = null
            )
        }
    }

    fun startSession() {
        launchGeneration(
            nextAttemptNumber = 1,
            previousMisconception = null,
            fallbackPhaseOnError = TeachingPhase.READY
        )
    }

    fun retryWithDifferentAnalogy() {
        val state = _uiState.value
        val outcome = state.lastOutcome
        val feedback = outcome?.gradedAttempt?.graderFeedback
            ?.takeIf { it.isNotBlank() }
            ?: outcome?.gradedAttempt?.correctAnswer?.let { "Expected answer was: $it" }

        launchGeneration(
            nextAttemptNumber = state.attemptNumber + 1,
            previousMisconception = feedback,
            fallbackPhaseOnError = if (outcome != null) TeachingPhase.REVIEW else TeachingPhase.READY
        )
    }

    fun onAnswerDraftChange(value: String) {
        _uiState.update { it.copy(answerDraft = value, errorMessage = null) }
    }

    fun onConfidenceSelected(level: Int) {
        _uiState.update {
            it.copy(selectedConfidence = level.coerceIn(1, 5), errorMessage = null)
        }
    }

    fun submitTaskAnswer() {
        val state = _uiState.value
        if (state.phase != TeachingPhase.STUDYING) return
        val session = state.activeSession ?: return
        val selected = state.selectedUnitOption ?: return
        val answer = state.answerDraft.trim()
        val confidence = state.selectedConfidence ?: return
        if (answer.isEmpty()) return

        elapsedTickerJob?.cancel()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    phase = TeachingPhase.GRADING,
                    errorMessage = null
                )
            }
            try {
                val rawOutcome = repository.gradeAndSyncTeachingTask(
                    attempt = session.attempt,
                    unit = selected.unit,
                    planDayId = selected.planDay?.id,
                    answer = answer,
                    confidence = confidence,
                    elapsedSeconds = state.elapsedSeconds
                )
                val formattedOutcome = rawOutcome.copy(
                    syncError = rawOutcome.syncError?.let { formatFriendlyMessage(it) }
                )
                val updatedSnapshot = loadSnapshotData()
                _uiState.update { current ->
                    current.copy(
                        courseTitle = updatedSnapshot.courseTitle,
                        hasUnitsAndMaterials = updatedSnapshot.hasUnitsAndMaterials,
                        unitOptions = updatedSnapshot.options,
                        phase = TeachingPhase.REVIEW,
                        lastOutcome = formattedOutcome,
                        errorMessage = null
                    )
                }
            } catch (e: Exception) {
                startElapsedTicker()
                _uiState.update {
                    it.copy(
                        phase = TeachingPhase.STUDYING,
                        errorMessage = formatFriendlyError(e)
                    )
                }
            }
        }
    }

    fun retryCloudSync() {
        val state = _uiState.value
        if (state.isRetryingSync) return
        val outcome = state.lastOutcome ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isRetryingSync = true) }
            try {
                val uid = repository.syncTeachingOutcomeToCloud(outcome.gradedAttempt)
                _uiState.update { current ->
                    current.copy(
                        isRetryingSync = false,
                        lastOutcome = outcome.copy(syncedUid = uid, syncError = null)
                    )
                }
            } catch (e: Exception) {
                _uiState.update { current ->
                    current.copy(
                        isRetryingSync = false,
                        lastOutcome = outcome.copy(syncError = formatFriendlyError(e))
                    )
                }
            }
        }
    }

    fun selectNextIncompleteUnit() {
        val currentId = _uiState.value.selectedUnitId
        val next = _uiState.value.unitOptions.firstOrNull { !it.isCompleted && it.unit.id != currentId }
            ?: return
        selectUnit(next.unit.id)
    }

    private fun launchGeneration(
        nextAttemptNumber: Int,
        previousMisconception: String?,
        fallbackPhaseOnError: TeachingPhase
    ) {
        val state = _uiState.value
        if (state.phase == TeachingPhase.GENERATING || state.phase == TeachingPhase.GRADING) return
        val selected = state.selectedUnitOption ?: return

        elapsedTickerJob?.cancel()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    phase = TeachingPhase.GENERATING,
                    statusMessage = "Matching slide file for ${selected.unit.name}...",
                    errorMessage = null
                )
            }
            try {
                val session = repository.generateTeachingSession(
                    unit = selected.unit,
                    masteryStatus = selected.masteryStatus,
                    attemptNumber = nextAttemptNumber,
                    previousMisconception = previousMisconception,
                    onProgress = { progress ->
                        _uiState.update { it.copy(statusMessage = progress) }
                    }
                )
                _uiState.update {
                    it.copy(
                        phase = TeachingPhase.STUDYING,
                        statusMessage = null,
                        attemptNumber = nextAttemptNumber,
                        activeSession = session,
                        answerDraft = "",
                        selectedConfidence = null,
                        elapsedSeconds = 0,
                        lastOutcome = null,
                        errorMessage = null
                    )
                }
                startElapsedTicker()
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        phase = fallbackPhaseOnError,
                        statusMessage = null,
                        errorMessage = formatFriendlyError(e)
                    )
                }
            }
        }
    }

    private fun startElapsedTicker() {
        elapsedTickerJob?.cancel()
        elapsedTickerJob = viewModelScope.launch {
            while (_uiState.value.phase == TeachingPhase.STUDYING) {
                delay(1_000L)
                if (_uiState.value.phase == TeachingPhase.STUDYING) {
                    _uiState.update { it.copy(elapsedSeconds = it.elapsedSeconds + 1) }
                }
            }
        }
    }

    private suspend fun loadSnapshotData(): SnapshotLoad {
        val course = runCatching { repository.getCourseSnapshot() }.getOrNull()
        val units = runCatching { repository.getConfirmedUnitsSnapshot() }.getOrNull().orEmpty()
        val materials = runCatching { repository.getMaterialsSnapshot() }.getOrNull().orEmpty()
        val knowledgeEntries = runCatching { repository.getKnowledgeMapSnapshot() }.getOrNull().orEmpty()
        val knowledgeByUnitId = knowledgeEntries.associateBy { it.unitId }
        val planDays = runCatching { repository.getLatestStudyPlan()?.second }.getOrNull().orEmpty()

        val hasUnitsAndMaterials = units.isNotEmpty() && materials.isNotEmpty()
        if (!hasUnitsAndMaterials) {
            return SnapshotLoad(
                courseTitle = course?.title.orEmpty(),
                hasUnitsAndMaterials = false,
                options = emptyList(),
                defaultUnitId = null
            )
        }

        val scheduledPlanDayByUnitId = linkedMapOf<Long, PlanDayEntity>()
        val scheduledOrder = planDays
            .filter { it.unitId != null && it.treatment != PlanTreatment.PENDING_TIME_LIMIT }
            .sortedWith(compareBy<PlanDayEntity> { it.isCompleted }.thenBy { it.priorityRank }.thenBy { it.sortOrder })
        for (day in scheduledOrder) {
            val uid = day.unitId ?: continue
            if (!scheduledPlanDayByUnitId.containsKey(uid)) {
                scheduledPlanDayByUnitId[uid] = day
            }
        }

        val allPlanDayByUnitId = linkedMapOf<Long, PlanDayEntity>()
        for (day in planDays.sortedWith(compareBy<PlanDayEntity> { it.priorityRank }.thenBy { it.sortOrder })) {
            val uid = day.unitId ?: continue
            if (!allPlanDayByUnitId.containsKey(uid)) {
                allPlanDayByUnitId[uid] = day
            }
        }

        val orderedUnits = buildList {
            val addedIds = mutableSetOf<Long>()
            val unitsById = units.associateBy { it.id }
            for (day in planDays
                .filter { it.unitId != null && it.treatment != PlanTreatment.PENDING_TIME_LIMIT }
                .sortedWith(compareBy<PlanDayEntity> { it.priorityRank }.thenBy { it.sortOrder })) {
                val uid = day.unitId ?: continue
                val unit = unitsById[uid] ?: continue
                if (addedIds.add(uid)) {
                    add(unit)
                }
            }
            for (unit in units.sortedWith(compareBy<UnitEntity> { it.sortOrder }.thenBy { it.id })) {
                if (addedIds.add(unit.id)) {
                    add(unit)
                }
            }
        }

        val options = orderedUnits.map { unit ->
            val planDay = scheduledPlanDayByUnitId[unit.id] ?: allPlanDayByUnitId[unit.id]
            val mastery = knowledgeByUnitId[unit.id]?.masteryStatus ?: MasteryStatus.UNTESTED
            val matchedFile = DiagnosticSelectionUtils.matchMaterialForUnit(unit, materials).displayName
            TeachingUnitOption(
                unit = unit,
                planDay = planDay,
                masteryStatus = mastery,
                matchedFileName = matchedFile,
                isCompleted = planDay?.isCompleted == true
            )
        }

        val defaultId = TeachingSessionParser.selectDefaultTeachingUnitId(
            planDays = planDays,
            units = units,
            knowledgeMap = knowledgeByUnitId
        )

        return SnapshotLoad(
            courseTitle = course?.title.orEmpty(),
            hasUnitsAndMaterials = true,
            options = options,
            defaultUnitId = defaultId
        )
    }

    override fun onCleared() {
        super.onCleared()
        elapsedTickerJob?.cancel()
    }

    private fun formatFriendlyError(e: Exception): String {
        return formatFriendlyMessage(e.localizedMessage ?: e.javaClass.simpleName)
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
                "No internet connection on the phone. Check Wi-Fi or mobile data and tap Retry."
            else -> raw
        }
    }

    private data class SnapshotLoad(
        val courseTitle: String,
        val hasUnitsAndMaterials: Boolean,
        val options: List<TeachingUnitOption>,
        val defaultUnitId: Long?
    )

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
                        studyPlanDao = db.studyPlanDao()
                    )
                    return TeachingSessionViewModel(repository) as T
                }
            }
        }
    }
}
