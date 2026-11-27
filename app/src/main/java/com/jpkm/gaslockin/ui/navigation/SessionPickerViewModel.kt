package com.jpkm.gaslockin.ui.navigation

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.jpkm.gaslockin.data.AppDatabase
import com.jpkm.gaslockin.data.CourseRepository
import com.jpkm.gaslockin.data.PlanTreatment
import com.jpkm.gaslockin.data.SessionContractEntity
import com.jpkm.gaslockin.data.daysUntilExam
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Immutable UI state for the single-course Session Picker Drawer.
 */
data class SessionPickerUiState(
    val courseTitle: String = "",
    val examDateUtcMillis: Long? = null,
    val daysUntilExam: Int? = null,
    val confirmedUnitsCount: Int = 0,
    val completedPlanDays: Int = 0,
    val totalScheduledPlanDays: Int = 0,
    val activeSession: SessionContractEntity? = null,
    val recentSessions: List<SessionContractEntity> = emptyList(),
    val isLoading: Boolean = true
)

/**
 * Observes single-course metadata and loads saved Force Mode contracts
 * and study plan progress from [CourseRepository].
 */
class SessionPickerViewModel(
    private val repository: CourseRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SessionPickerUiState())
    val uiState: StateFlow<SessionPickerUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observeCourse().collect { course ->
                _uiState.update {
                    it.copy(
                        courseTitle = course?.title.orEmpty(),
                        examDateUtcMillis = course?.examDateUtcMillis,
                        daysUntilExam = course?.let { saved -> daysUntilExam(saved.examDateUtcMillis) }
                    )
                }
            }
        }

        viewModelScope.launch {
            repository.observeUnits().collect { units ->
                val confirmedCount = units.count { it.isConfirmed }
                    .let { confirmed -> if (confirmed > 0) confirmed else units.size }
                _uiState.update { it.copy(confirmedUnitsCount = confirmedCount) }
            }
        }

        refreshSessions()
    }

    fun refreshSessions() {
        viewModelScope.launch {
            val active = runCatching { repository.getActiveSessionContract() }.getOrNull()
            val recent = runCatching { repository.getRecentSessionContracts() }.getOrNull().orEmpty()
            val planDays = runCatching { repository.getLatestStudyPlan()?.second }.getOrNull().orEmpty()
            val scheduledDays = planDays.filter {
                it.dayOffsetFromExam > 0 && it.treatment != PlanTreatment.PENDING_TIME_LIMIT
            }

            _uiState.update { state ->
                val refreshedDays = state.examDateUtcMillis?.let { daysUntilExam(it) }
                state.copy(
                    daysUntilExam = refreshedDays,
                    completedPlanDays = scheduledDays.count { it.isCompleted },
                    totalScheduledPlanDays = scheduledDays.size,
                    activeSession = active,
                    recentSessions = recent,
                    isLoading = false
                )
            }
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
                    return SessionPickerViewModel(repository) as T
                }
            }
        }
    }
}
