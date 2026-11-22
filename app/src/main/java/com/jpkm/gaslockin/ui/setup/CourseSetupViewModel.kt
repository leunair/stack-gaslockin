package com.jpkm.gaslockin.ui.setup

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.jpkm.gaslockin.data.AppDatabase
import com.jpkm.gaslockin.data.CourseRepository
import com.jpkm.gaslockin.data.MaterialEntity
import com.jpkm.gaslockin.data.daysUntilExam
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CourseSetupUiState(
    val courseTitle: String = "",
    val examDateUtcMillis: Long? = null,
    val materials: List<MaterialEntity> = emptyList(),
    val isImportingFiles: Boolean = false,
    val isSaving: Boolean = false,
    val hasSavedCourse: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class CourseSetupViewModel(
    private val repository: CourseRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(CourseSetupUiState())
    val uiState: StateFlow<CourseSetupUiState> = _uiState.asStateFlow()

    private var hasLoadedInitialCourse = false

    init {
        viewModelScope.launch {
            repository.observeCourse().collect { course ->
                _uiState.update { state ->
                    if (!hasLoadedInitialCourse && course != null) {
                        hasLoadedInitialCourse = true
                        state.copy(
                            courseTitle = course.title,
                            examDateUtcMillis = course.examDateUtcMillis,
                            hasSavedCourse = true
                        )
                    } else {
                        state.copy(hasSavedCourse = course != null)
                    }
                }
            }
        }

        viewModelScope.launch {
            repository.observeMaterials().collect { materials ->
                _uiState.update { state ->
                    state.copy(materials = materials)
                }
            }
        }
    }

    fun onTitleChange(title: String) {
        _uiState.update {
            it.copy(
                courseTitle = title,
                statusMessage = null,
                errorMessage = null
            )
        }
    }

    fun onExamDateSelected(utcMillis: Long) {
        _uiState.update {
            it.copy(
                examDateUtcMillis = utcMillis,
                statusMessage = null,
                errorMessage = null
            )
        }
    }

    fun onFilesPicked(uris: List<Uri>, kind: String) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isImportingFiles = true,
                    statusMessage = null,
                    errorMessage = null
                )
            }
            try {
                val count = repository.importMaterials(uris, kind)
                _uiState.update {
                    it.copy(
                        isImportingFiles = false,
                        statusMessage = "Added $count file(s) on your phone."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isImportingFiles = false,
                        errorMessage = "Could not copy that file (${e.localizedMessage ?: "unknown error"}). Please try picking it again."
                    )
                }
            }
        }
    }

    fun onRemoveMaterial(material: MaterialEntity) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    statusMessage = null,
                    errorMessage = null
                )
            }
            try {
                repository.removeMaterial(material)
                _uiState.update {
                    it.copy(statusMessage = "Removed ${material.displayName}")
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        errorMessage = "Could not remove ${material.displayName}: ${e.localizedMessage ?: "unknown error"}"
                    )
                }
            }
        }
    }

    fun onSaveCourse() {
        val current = _uiState.value
        val trimmedTitle = current.courseTitle.trim()
        val examDate = current.examDateUtcMillis

        if (trimmedTitle.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Please enter your course name first.") }
            return
        }
        if (examDate == null) {
            _uiState.update { it.copy(errorMessage = "Please pick your exam date first.") }
            return
        }
        if (daysUntilExam(examDate) < 0) {
            _uiState.update {
                it.copy(errorMessage = "This exam date is in the past. Pick today or a future date.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSaving = true,
                    statusMessage = null,
                    errorMessage = null
                )
            }
            try {
                repository.saveCourse(trimmedTitle, examDate)
                hasLoadedInitialCourse = true
                _uiState.update {
                    it.copy(
                        courseTitle = trimmedTitle,
                        isSaving = false,
                        hasSavedCourse = true,
                        statusMessage = "Course saved on your phone! Ready for Step 2 (cloud upload & unit extraction)."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = "Could not save course: ${e.localizedMessage ?: "unknown error"}"
                    )
                }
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
                    val repository = CourseRepository(appContext, db.courseDao(), db.unitDao())
                    return CourseSetupViewModel(repository) as T
                }
            }
        }
    }
}
