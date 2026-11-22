package com.jpkm.gaslockin.ui.session

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.jpkm.gaslockin.data.AppDatabase
import com.jpkm.gaslockin.data.CourseRepository
import com.jpkm.gaslockin.data.ExamPointCostEstimate
import com.jpkm.gaslockin.data.MasteryStatus
import com.jpkm.gaslockin.data.PlanDayEntity
import com.jpkm.gaslockin.data.PlanTreatment
import com.jpkm.gaslockin.data.SessionContractEntity
import com.jpkm.gaslockin.data.SessionContractUtils
import com.jpkm.gaslockin.data.SessionStatus
import com.jpkm.gaslockin.data.TeachingSessionParser
import com.jpkm.gaslockin.data.UnitEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ForceUnitOption(
    val unit: UnitEntity,
    val planDay: PlanDayEntity?,
    val masteryStatus: String,
    val costEstimate: ExamPointCostEstimate,
    val isCompleted: Boolean
)

data class ForceModeContractUiState(
    val courseTitle: String = "",
    val isLoaded: Boolean = false,
    val hasConfirmedUnits: Boolean = false,
    val unitOptions: List<ForceUnitOption> = emptyList(),
    val selectedUnitId: Long? = null,
    val isForceMode: Boolean = true,
    val durationMinutes: Int = 20,
    val targetSummaryDraft: String = "",
    val previewStartMillis: Long = System.currentTimeMillis(),
    val savedContract: SessionContractEntity? = null,
    val recentContracts: List<SessionContractEntity> = emptyList(),
    val isSaving: Boolean = false,
    val syncedUid: String? = null,
    val syncError: String? = null,
    val errorMessage: String? = null
) {
    val selectedOption: ForceUnitOption?
        get() = unitOptions.firstOrNull { it.unit.id == selectedUnitId } ?: unitOptions.firstOrNull()
}

class ForceModeContractViewModel(
    private val repository: CourseRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ForceModeContractUiState())
    val uiState: StateFlow<ForceModeContractUiState> = _uiState.asStateFlow()

    private var allUnitsCache: List<UnitEntity> = emptyList()

    init {
        refresh()
    }

    fun refresh() {
        if (_uiState.value.isSaving) return
        viewModelScope.launch {
            val course = runCatching { repository.getCourseSnapshot() }.getOrNull()
            val units = runCatching { repository.getConfirmedUnitsSnapshot() }.getOrNull().orEmpty()
            val kmEntries = runCatching { repository.getKnowledgeMapSnapshot() }.getOrNull().orEmpty()
            val kmByUnitId = kmEntries.associateBy { it.unitId }
            val planDays = runCatching { repository.getLatestStudyPlan()?.second }.getOrNull().orEmpty()
            val recent = runCatching { repository.getRecentSessionContracts() }.getOrNull().orEmpty()

            allUnitsCache = units
            if (units.isEmpty()) {
                _uiState.update {
                    it.copy(
                        courseTitle = course?.title.orEmpty(),
                        isLoaded = true,
                        hasConfirmedUnits = false,
                        unitOptions = emptyList(),
                        recentContracts = recent
                    )
                }
                return@launch
            }

            val scheduledByUnitId = linkedMapOf<Long, PlanDayEntity>()
            for (day in planDays
                .filter { it.unitId != null && it.treatment != PlanTreatment.PENDING_TIME_LIMIT }
                .sortedWith(compareBy<PlanDayEntity> { it.isCompleted }.thenBy { it.priorityRank }.thenBy { it.sortOrder })) {
                val uid = day.unitId ?: continue
                if (!scheduledByUnitId.containsKey(uid)) {
                    scheduledByUnitId[uid] = day
                }
            }

            val allPlanByUnitId = linkedMapOf<Long, PlanDayEntity>()
            for (day in planDays.sortedWith(compareBy<PlanDayEntity> { it.priorityRank }.thenBy { it.sortOrder })) {
                val uid = day.unitId ?: continue
                if (!allPlanByUnitId.containsKey(uid)) {
                    allPlanByUnitId[uid] = day
                }
            }

            val orderedUnits = buildList {
                val added = mutableSetOf<Long>()
                val byId = units.associateBy { it.id }
                for (day in planDays
                    .filter { it.unitId != null && it.treatment != PlanTreatment.PENDING_TIME_LIMIT }
                    .sortedWith(compareBy<PlanDayEntity> { it.priorityRank }.thenBy { it.sortOrder })) {
                    val uid = day.unitId ?: continue
                    val u = byId[uid] ?: continue
                    if (added.add(uid)) add(u)
                }
                for (u in units.sortedWith(compareBy<UnitEntity> { it.sortOrder }.thenBy { it.id })) {
                    if (added.add(u.id)) add(u)
                }
            }

            val options = orderedUnits.map { unit ->
                val day = scheduledByUnitId[unit.id] ?: allPlanByUnitId[unit.id]
                val mastery = kmByUnitId[unit.id]?.masteryStatus ?: MasteryStatus.UNTESTED
                ForceUnitOption(
                    unit = unit,
                    planDay = day,
                    masteryStatus = mastery,
                    costEstimate = SessionContractUtils.computeExamPointCost(unit, units),
                    isCompleted = day?.isCompleted == true
                )
            }

            val defaultUnitId = TeachingSessionParser.selectDefaultTeachingUnitId(
                planDays = planDays,
                units = units,
                knowledgeMap = kmByUnitId
            )

            _uiState.update { state ->
                val keepSelected = state.selectedUnitId?.takeIf { id -> options.any { it.unit.id == id } }
                val resolvedId = keepSelected ?: defaultUnitId ?: options.first().unit.id
                val selectedOpt = options.first { it.unit.id == resolvedId }
                val resolvedDraft = if (keepSelected != null && state.targetSummaryDraft.isNotBlank()) {
                    state.targetSummaryDraft
                } else {
                    SessionContractUtils.buildDefaultTargetSummary(selectedOpt.unit, selectedOpt.planDay)
                }
                state.copy(
                    courseTitle = course?.title.orEmpty(),
                    isLoaded = true,
                    hasConfirmedUnits = true,
                    unitOptions = options,
                    selectedUnitId = resolvedId,
                    targetSummaryDraft = resolvedDraft,
                    previewStartMillis = System.currentTimeMillis(),
                    savedContract = state.savedContract ?: recent.firstOrNull(),
                    recentContracts = recent
                )
            }
        }
    }

    fun selectUnit(unitId: Long) {
        val option = _uiState.value.unitOptions.firstOrNull { it.unit.id == unitId } ?: return
        _uiState.update {
            it.copy(
                selectedUnitId = unitId,
                targetSummaryDraft = SessionContractUtils.buildDefaultTargetSummary(option.unit, option.planDay),
                previewStartMillis = System.currentTimeMillis(),
                errorMessage = null
            )
        }
    }

    fun onForceModeToggle(enabled: Boolean) {
        _uiState.update { it.copy(isForceMode = enabled, errorMessage = null) }
    }

    fun onDurationSelected(minutes: Int) {
        _uiState.update {
            it.copy(
                durationMinutes = minutes.coerceIn(5, 180),
                previewStartMillis = System.currentTimeMillis(),
                errorMessage = null
            )
        }
    }

    fun onTargetSummaryChange(text: String) {
        _uiState.update { it.copy(targetSummaryDraft = text.take(400), errorMessage = null) }
    }

    fun saveContract() {
        val state = _uiState.value
        if (state.isSaving) return
        val option = state.selectedOption ?: return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSaving = true,
                    errorMessage = null,
                    syncError = null
                )
            }
            try {
                val (saved, syncResult) = repository.createSessionContract(
                    unit = option.unit,
                    allUnits = allUnitsCache.ifEmpty { state.unitOptions.map { it.unit } },
                    planDay = option.planDay,
                    targetSummary = state.targetSummaryDraft,
                    durationMinutes = state.durationMinutes,
                    isForceMode = state.isForceMode
                )
                val recent = runCatching { repository.getRecentSessionContracts() }.getOrNull().orEmpty()
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        savedContract = saved,
                        recentContracts = recent,
                        syncedUid = syncResult.first,
                        syncError = syncResult.second?.let(::formatFriendlyMessage),
                        errorMessage = null
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = formatFriendlyMessage(e.localizedMessage ?: e.javaClass.simpleName)
                    )
                }
            }
        }
    }

    fun saveAndStartSession(onStarted: (Long) -> Unit) {
        val state = _uiState.value
        if (state.isSaving) return
        val option = state.selectedOption ?: return
        val existing = state.savedContract
        val trimmedSummary = state.targetSummaryDraft.trim()

        if (existing != null &&
            (existing.status == SessionStatus.PLANNED || existing.status == SessionStatus.ACTIVE) &&
            existing.unitId == option.unit.id &&
            existing.durationMinutes == state.durationMinutes &&
            existing.isForceMode == state.isForceMode &&
            existing.targetSummary == trimmedSummary
        ) {
            onStarted(existing.id)
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSaving = true,
                    errorMessage = null,
                    syncError = null
                )
            }
            try {
                val (saved, syncResult) = repository.createSessionContract(
                    unit = option.unit,
                    allUnits = allUnitsCache.ifEmpty { state.unitOptions.map { it.unit } },
                    planDay = option.planDay,
                    targetSummary = state.targetSummaryDraft,
                    durationMinutes = state.durationMinutes,
                    isForceMode = state.isForceMode
                )
                val recent = runCatching { repository.getRecentSessionContracts() }.getOrNull().orEmpty()
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        savedContract = saved,
                        recentContracts = recent,
                        syncedUid = syncResult.first,
                        syncError = syncResult.second?.let(::formatFriendlyMessage),
                        errorMessage = null
                    )
                }
                onStarted(saved.id)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = formatFriendlyMessage(e.localizedMessage ?: e.javaClass.simpleName)
                    )
                }
            }
        }
    }

    fun retrySyncContract() {
        val state = _uiState.value
        if (state.isSaving) return
        val contract = state.savedContract ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, syncError = null) }
            try {
                val uid = repository.syncSessionContract(contract)
                _uiState.update {
                    it.copy(isSaving = false, syncedUid = uid, syncError = null)
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        syncError = formatFriendlyMessage(e.localizedMessage ?: e.javaClass.simpleName)
                    )
                }
            }
        }
    }

    private fun formatFriendlyMessage(raw: String): String {
        return when {
            raw.contains("PERMISSION_DENIED", ignoreCase = true) ->
                "Firebase blocked saving this session contract (PERMISSION_DENIED). Make sure Firestore rules are deployed, then tap Retry."
            raw.contains("Unable to resolve host", ignoreCase = true) || raw.contains("network", ignoreCase = true) ->
                "No internet connection on the phone. Contract is saved locally; reconnect and tap Retry Sync."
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
                    return ForceModeContractViewModel(repository) as T
                }
            }
        }
    }
}
