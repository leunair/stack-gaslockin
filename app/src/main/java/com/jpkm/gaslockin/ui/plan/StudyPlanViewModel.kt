package com.jpkm.gaslockin.ui.plan

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.jpkm.gaslockin.data.AppDatabase
import com.jpkm.gaslockin.data.CourseRepository
import com.jpkm.gaslockin.data.FitCheckResult
import com.jpkm.gaslockin.data.PlanDayEntity
import com.jpkm.gaslockin.data.PlanEntity
import com.jpkm.gaslockin.data.StudyPlanGenerator
import com.jpkm.gaslockin.data.UnitEntity
import com.jpkm.gaslockin.data.KnowledgeMapEntryEntity
import com.jpkm.gaslockin.data.daysUntilExam
import com.jpkm.gaslockin.data.formatExamDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

data class StudyPlanDayGroup(
    val dayOffsetFromExam: Int,
    val dayLabel: String,
    val dateText: String,
    val totalMinutes: Int,
    val items: List<PlanDayEntity>
)

data class StudyPlanUiState(
    val courseTitle: String = "",
    val examDateText: String = "",
    val daysUntilExam: Int = 0,
    val hasConfirmedUnits: Boolean = false,
    val dailyStudyHours: Double = 2.0,
    val previewFitCheck: FitCheckResult? = null,
    val activePlan: PlanEntity? = null,
    val scheduledDayGroups: List<StudyPlanDayGroup> = emptyList(),
    val pendingItems: List<PlanDayEntity> = emptyList(),
    val isGenerating: Boolean = false,
    val syncedUid: String? = null,
    val errorMessage: String? = null,
    val isLoaded: Boolean = false
)

class StudyPlanViewModel(
    private val repository: CourseRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(StudyPlanUiState())
    val uiState: StateFlow<StudyPlanUiState> = _uiState.asStateFlow()

    private var cachedUnits: List<UnitEntity> = emptyList()
    private var cachedKnowledgeMap: Map<Long, KnowledgeMapEntryEntity> = emptyMap()
    private var cachedDaysUntilExam: Int = 0

    init {
        refresh()
    }

    fun refresh() {
        if (_uiState.value.isGenerating) return
        viewModelScope.launch {
            val course = runCatching { repository.getCourseSnapshot() }.getOrNull()
            val units = runCatching { repository.getConfirmedUnitsSnapshot() }.getOrNull().orEmpty()
            val kmEntries = runCatching { repository.getKnowledgeMapSnapshot() }.getOrNull().orEmpty()
            val latest = runCatching { repository.getLatestStudyPlan() }.getOrNull()

            cachedUnits = units
            cachedKnowledgeMap = kmEntries.associateBy { it.unitId }

            if (course == null || units.isEmpty()) {
                _uiState.update {
                    it.copy(
                        courseTitle = course?.title.orEmpty(),
                        examDateText = course?.let { c -> formatExamDate(c.examDateUtcMillis) }.orEmpty(),
                        daysUntilExam = course?.let { c -> daysUntilExam(c.examDateUtcMillis) } ?: 0,
                        hasConfirmedUnits = units.isNotEmpty(),
                        isLoaded = true
                    )
                }
                return@launch
            }

            cachedDaysUntilExam = daysUntilExam(course.examDateUtcMillis)
            val savedHours = latest?.first?.dailyStudyHours ?: _uiState.value.dailyStudyHours
            val fitPreview = StudyPlanGenerator.computeFitCheck(
                units = units,
                knowledgeMap = cachedKnowledgeMap,
                daysUntilExam = cachedDaysUntilExam,
                dailyStudyHours = savedHours
            )

            if (latest == null) {
                _uiState.update {
                    it.copy(
                        courseTitle = course.title,
                        examDateText = formatExamDate(course.examDateUtcMillis),
                        daysUntilExam = cachedDaysUntilExam,
                        hasConfirmedUnits = true,
                        dailyStudyHours = savedHours,
                        previewFitCheck = fitPreview,
                        isLoaded = true
                    )
                }
                generateAndSyncInternal(useLearnerOverride = false)
            } else {
                val (plan, days) = latest
                val (groups, pending) = partitionDays(days)
                _uiState.update {
                    it.copy(
                        courseTitle = course.title,
                        examDateText = formatExamDate(course.examDateUtcMillis),
                        daysUntilExam = cachedDaysUntilExam,
                        hasConfirmedUnits = true,
                        dailyStudyHours = savedHours,
                        previewFitCheck = fitPreview,
                        activePlan = plan,
                        scheduledDayGroups = groups,
                        pendingItems = pending,
                        isLoaded = true
                    )
                }
            }
        }
    }

    fun onDailyHoursChange(hours: Double) {
        if (_uiState.value.isGenerating) return
        val snapped = ((hours * 2.0).roundToInt() / 2.0).coerceIn(0.5, 8.0)
        val updatedFit = if (cachedUnits.isNotEmpty()) {
            StudyPlanGenerator.computeFitCheck(
                units = cachedUnits,
                knowledgeMap = cachedKnowledgeMap,
                daysUntilExam = cachedDaysUntilExam,
                dailyStudyHours = snapped
            )
        } else {
            null
        }
        _uiState.update {
            it.copy(
                dailyStudyHours = snapped,
                previewFitCheck = updatedFit,
                errorMessage = null
            )
        }
    }

    fun rebuildAndSyncPlan(useLearnerOverride: Boolean = false) {
        if (_uiState.value.isGenerating) return
        viewModelScope.launch {
            generateAndSyncInternal(useLearnerOverride = useLearnerOverride)
        }
    }

    fun retrySync() {
        if (_uiState.value.isGenerating) return
        viewModelScope.launch {
            _uiState.update { it.copy(isGenerating = true, errorMessage = null) }
            try {
                val uid = repository.syncActiveStudyPlan()
                _uiState.update {
                    it.copy(isGenerating = false, syncedUid = uid, errorMessage = null)
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isGenerating = false, syncedUid = null, errorMessage = formatFriendlyError(e))
                }
            }
        }
    }

    private suspend fun generateAndSyncInternal(useLearnerOverride: Boolean) {
        _uiState.update { it.copy(isGenerating = true, errorMessage = null) }
        try {
            val hours = _uiState.value.dailyStudyHours
            val generated = repository.generateAndSaveStudyPlanLocal(
                dailyStudyHours = hours,
                useLearnerOverride = useLearnerOverride
            )
            val (groups, pending) = partitionDays(generated.days)
            cachedKnowledgeMap = repository.getKnowledgeMapSnapshot().associateBy { it.unitId }

            // Show saved local plan immediately, then sync to Firebase.
            _uiState.update {
                it.copy(
                    previewFitCheck = generated.fitCheck,
                    activePlan = generated.plan,
                    scheduledDayGroups = groups,
                    pendingItems = pending,
                    isLoaded = true
                )
            }

            val uid = repository.syncActiveStudyPlan()
            _uiState.update {
                it.copy(
                    isGenerating = false,
                    syncedUid = uid,
                    errorMessage = null
                )
            }
        } catch (e: Exception) {
            _uiState.update {
                it.copy(
                    isGenerating = false,
                    syncedUid = null,
                    errorMessage = formatFriendlyError(e),
                    isLoaded = true
                )
            }
        }
    }

    private fun partitionDays(days: List<PlanDayEntity>): Pair<List<StudyPlanDayGroup>, List<PlanDayEntity>> {
        val pending = days.filter { it.dayOffsetFromExam <= 0 }
        val scheduled = days.filter { it.dayOffsetFromExam > 0 }

        val groups = scheduled
            .groupBy { it.dayOffsetFromExam }
            .entries
            .sortedByDescending { it.key }
            .map { (offset, items) ->
                val ordered = items.sortedBy { it.sortOrder }
                val first = ordered.first()
                StudyPlanDayGroup(
                    dayOffsetFromExam = offset,
                    dayLabel = first.dayLabel,
                    dateText = formatExamDate(first.studyDateUtcMillis),
                    totalMinutes = ordered.sumOf { it.plannedMinutes },
                    items = ordered
                )
            }
        return groups to pending
    }

    private fun formatFriendlyError(e: Exception): String {
        val raw = e.localizedMessage ?: e.javaClass.simpleName
        return when {
            raw.contains("PERMISSION_DENIED", ignoreCase = true) ->
                "Firebase blocked saving your study plan (PERMISSION_DENIED). Make sure Firestore rules are deployed, then tap Retry."
            raw.contains("Unable to resolve host", ignoreCase = true) || raw.contains("network", ignoreCase = true) ->
                "No internet connection on the phone. Your study plan is saved locally; reconnect and tap Retry."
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
                        studyPlanDao = db.studyPlanDao()
                    )
                    return StudyPlanViewModel(repository) as T
                }
            }
        }
    }
}
