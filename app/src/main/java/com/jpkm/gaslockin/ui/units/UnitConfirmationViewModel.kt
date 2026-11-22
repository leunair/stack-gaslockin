package com.jpkm.gaslockin.ui.units

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.jpkm.gaslockin.data.AppDatabase
import com.jpkm.gaslockin.data.CourseRepository
import com.jpkm.gaslockin.data.MaterialKind
import com.jpkm.gaslockin.data.UnitEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UnitConfirmationUiState(
    val courseTitle: String = "",
    val materialCount: Int = 0,
    val hasPastPapers: Boolean = false,
    val units: List<UnitEntity> = emptyList(),
    val isExtracting: Boolean = false,
    val extractionProgressText: String? = null,
    val isConfirming: Boolean = false,
    val isSyncedToCloud: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class UnitConfirmationViewModel(
    private val repository: CourseRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(UnitConfirmationUiState())
    val uiState: StateFlow<UnitConfirmationUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observeCourse().collect { course ->
                _uiState.update { state ->
                    state.copy(courseTitle = course?.title.orEmpty())
                }
            }
        }

        viewModelScope.launch {
            repository.observeMaterials().collect { materials ->
                _uiState.update { state ->
                    state.copy(
                        materialCount = materials.size,
                        hasPastPapers = materials.any { it.kind == MaterialKind.PAST_PAPER }
                    )
                }
            }
        }

        viewModelScope.launch {
            repository.observeUnits().collect { units ->
                _uiState.update { state ->
                    state.copy(units = units)
                }
            }
        }
    }

    fun extractUnits() {
        if (_uiState.value.isExtracting) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isExtracting = true,
                    extractionProgressText = "Preparing your files...",
                    isSyncedToCloud = false,
                    statusMessage = null,
                    errorMessage = null
                )
            }
            try {
                val count = repository.extractUnitsFromSavedMaterials { progress ->
                    _uiState.update { it.copy(extractionProgressText = progress) }
                }
                _uiState.update {
                    it.copy(
                        isExtracting = false,
                        extractionProgressText = null,
                        statusMessage = "Extracted $count syllabus unit(s) from your uploaded materials. Review or edit them below, then confirm."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isExtracting = false,
                        extractionProgressText = null,
                        errorMessage = formatFriendlyError(e)
                    )
                }
            }
        }
    }

    fun updateUnit(
        existing: UnitEntity,
        name: String,
        sourceReference: String,
        pastPaperWeight: Int?
    ) {
        if (name.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Unit name cannot be empty.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(statusMessage = null, errorMessage = null, isSyncedToCloud = false) }
            try {
                repository.saveEditedUnit(existing, name, sourceReference, pastPaperWeight)
                _uiState.update { it.copy(statusMessage = "Updated ${existing.code}.") }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = formatFriendlyError(e)) }
            }
        }
    }

    fun addUnit(
        name: String,
        sourceReference: String,
        pastPaperWeight: Int?
    ) {
        if (name.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Unit name cannot be empty.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(statusMessage = null, errorMessage = null, isSyncedToCloud = false) }
            try {
                repository.addUnit(name, sourceReference, pastPaperWeight)
                _uiState.update { it.copy(statusMessage = "Added unit '${name.trim()}'.") }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = formatFriendlyError(e)) }
            }
        }
    }

    fun deleteUnit(unit: UnitEntity) {
        viewModelScope.launch {
            _uiState.update { it.copy(statusMessage = null, errorMessage = null, isSyncedToCloud = false) }
            try {
                repository.deleteUnit(unit.id)
                _uiState.update { it.copy(statusMessage = "Removed ${unit.name}.") }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = formatFriendlyError(e)) }
            }
        }
    }

    fun confirmAndSyncUnits() {
        if (_uiState.value.isConfirming) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isConfirming = true,
                    statusMessage = null,
                    errorMessage = null
                )
            }
            try {
                val uid = repository.confirmUnitsAndSync()
                _uiState.update {
                    it.copy(
                        isConfirming = false,
                        isSyncedToCloud = true,
                        statusMessage = "Units confirmed on phone and synced to Firestore! (User ID: ${uid.take(8)}...)"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isConfirming = false,
                        errorMessage = formatFriendlyError(e)
                    )
                }
            }
        }
    }

    private fun formatFriendlyError(e: Exception): String {
        val raw = e.localizedMessage ?: e.javaClass.simpleName
        return when {
            raw.contains("PERMISSION_DENIED", ignoreCase = true) ->
                "Firebase blocked the request (PERMISSION_DENIED). Make sure Firebase AI Logic / Firestore is enabled on gas-lockin, then tap Retry."
            raw.contains("QUOTA", ignoreCase = true) || raw.contains("429") ->
                "Free-tier Gemini rate limit reached. Wait ~30 seconds and tap Retry."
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
                    val repository = CourseRepository(appContext, db.courseDao(), db.unitDao())
                    return UnitConfirmationViewModel(repository) as T
                }
            }
        }
    }
}
