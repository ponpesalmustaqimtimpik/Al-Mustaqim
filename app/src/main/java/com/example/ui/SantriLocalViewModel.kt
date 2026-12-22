package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.entity.SantriEntity
import com.example.data.local.repository.SantriLocalRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class SantriRoomFormUiState(
    val name: String = "",
    val studentId: String = "2026.01.${(100..999).random()}",
    val registrationDate: String = "2026-10-30",
    val gender: String = "Putra",
    val className: String = "Kelas 1 Ula A",
    val roomName: String = "Kamar Abu Bakar",
    val guardianName: String = "",
    val nameError: String? = null,
    val studentIdError: String? = null,
    val registrationDateError: String? = null,
    val isSaving: Boolean = false,
    val statusMessage: String? = null,
    val lastSavedSantri: SantriEntity? = null
)

/**
 * ViewModel managing local Room database operations for Santri records.
 * Follows the Repository Pattern and exposes reactive StateFlows for Jetpack Compose.
 */
class SantriLocalViewModel(
    private val repository: SantriLocalRepository
) : ViewModel() {

    val allSantri: StateFlow<List<SantriEntity>> = repository.allSantri
        .catch { e ->
            runCatching { Log.e("SantriLocalViewModel", "Error observing local santri list", e) }
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val santriCount: StateFlow<Int> = repository.santriCount
        .catch { e ->
            runCatching { Log.e("SantriLocalViewModel", "Error observing local santri count", e) }
            emit(0)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0
        )

    private val _formState = MutableStateFlow(SantriRoomFormUiState())
    val formState: StateFlow<SantriRoomFormUiState> = _formState.asStateFlow()

    fun onNameChange(value: String) {
        _formState.update {
            it.copy(
                name = value,
                nameError = if (value.isNotBlank()) null else it.nameError,
                statusMessage = null
            )
        }
    }

    fun onStudentIdChange(value: String) {
        _formState.update {
            it.copy(
                studentId = value,
                studentIdError = if (value.isNotBlank()) null else it.studentIdError,
                statusMessage = null
            )
        }
    }

    fun onRegistrationDateChange(value: String) {
        _formState.update {
            it.copy(
                registrationDate = value,
                registrationDateError = if (value.isNotBlank()) null else it.registrationDateError,
                statusMessage = null
            )
        }
    }

    fun onGenderChange(value: String) {
        val defaultRoom = if (value.equals("Putri", ignoreCase = true)) "Kamar Sayyidah Khadijah" else "Kamar Abu Bakar"
        _formState.update {
            it.copy(gender = value, roomName = defaultRoom)
        }
    }

    fun onClassNameChange(value: String) {
        _formState.update { it.copy(className = value) }
    }

    fun onRoomNameChange(value: String) {
        _formState.update { it.copy(roomName = value) }
    }

    fun onGuardianNameChange(value: String) {
        _formState.update { it.copy(guardianName = value) }
    }

    fun generateNewStudentId() {
        val yearPrefix = _formState.value.registrationDate.take(4).ifBlank { "2026" }
        val randomSuffix = (100..999).random()
        _formState.update {
            it.copy(
                studentId = "$yearPrefix.01.$randomSuffix",
                studentIdError = null
            )
        }
    }

    fun clearStatusMessage() {
        _formState.update { it.copy(statusMessage = null) }
    }

    /**
     * Validates and inserts a new [SantriEntity] into the Room database.
     */
    fun saveNewSantri(
        onSaved: (SantriEntity) -> Unit = {}
    ) {
        val current = _formState.value
        val trimmedName = current.name.trim()
        val trimmedStudentId = current.studentId.trim()
        val trimmedRegDate = current.registrationDate.trim()

        var hasError = false
        var nameErr: String? = null
        var idErr: String? = null
        var dateErr: String? = null

        if (trimmedName.isEmpty()) {
            nameErr = "Nama lengkap"
            hasError = true
        }
        if (trimmedStudentId.isEmpty()) {
            idErr = "Nomor Induk"
            hasError = true
        }
        if (trimmedRegDate.isEmpty()) {
            dateErr = "Tanggal pendaftaran"
            hasError = true
        }

        if (hasError) {
            _formState.update {
                it.copy(
                    nameError = nameErr,
                    studentIdError = idErr,
                    registrationDateError = dateErr
                )
            }
            return
        }

        _formState.update { it.copy(isSaving = true) }

        viewModelScope.launch {
            try {
                val computedClassId = when {
                    current.className.contains("1", ignoreCase = true) || current.className.contains("Ula", ignoreCase = true) -> "cls_01"
                    current.className.contains("2", ignoreCase = true) || current.className.contains("Wustho", ignoreCase = true) -> "cls_02"
                    current.className.contains("3", ignoreCase = true) || current.className.contains("Ulya", ignoreCase = true) -> "cls_03"
                    current.className.contains("4", ignoreCase = true) || current.className.contains("Jami", ignoreCase = true) -> "cls_04"
                    else -> "cls_01"
                }
                val newSantri = SantriEntity(
                    id = "san_room_${UUID.randomUUID().toString().take(8)}",
                    studentId = trimmedStudentId,
                    name = trimmedName,
                    registrationDate = trimmedRegDate,
                    nickName = trimmedName.substringBefore(" "),
                    gender = current.gender,
                    className = current.className,
                    classId = computedClassId,
                    groupName = current.className,
                    roomName = current.roomName,
                    guardianName = current.guardianName.trim().ifBlank { "Wali Santri" },
                    status = "Aktif"
                )

                repository.insertSantri(newSantri)

                val nextRandomId = "${trimmedRegDate.take(4).ifBlank { "2026" }}.01.${(100..999).random()}"
                _formState.update {
                    it.copy(
                        name = "",
                        studentId = nextRandomId,
                        guardianName = "",
                        nameError = null,
                        studentIdError = null,
                        registrationDateError = null,
                        isSaving = false,
                        lastSavedSantri = newSantri,
                        statusMessage = "Data santri '${newSantri.name}' (NIS: ${newSantri.studentId}) berhasil disimpan ke Room Database!"
                    )
                }
                onSaved(newSantri)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                runCatching { Log.e("SantriLocalViewModel", "Gagal menyimpan data santri ke Room", e) }
                _formState.update {
                    it.copy(
                        isSaving = false,
                        statusMessage = "Gagal menyimpan ke database lokal: ${e.localizedMessage ?: "Kesalahan penyimpanan"}"
                    )
                }
            }
        }
    }

    fun deleteSantri(santri: SantriEntity) {
        viewModelScope.launch {
            try {
                repository.deleteSantri(santri)
                _formState.update {
                    it.copy(
                        statusMessage = "Data santri '${santri.name}' (${santri.studentId}) dihapus dari Room Database."
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                runCatching { Log.e("SantriLocalViewModel", "Gagal menghapus data santri dari Room", e) }
                _formState.update {
                    it.copy(
                        statusMessage = "Gagal menghapus dari database lokal: ${e.localizedMessage ?: "Kesalahan penyimpanan"}"
                    )
                }
            }
        }
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val db = AppDatabase.getDatabase(context.applicationContext)
            val repo = SantriLocalRepository(db.santriDao())
            return SantriLocalViewModel(repo) as T
        }
    }
}
