package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import com.example.data.model.DailyLesson
import com.example.data.model.DormPiketAssignment
import com.example.data.model.DormRoom
import com.example.data.model.HafalanRecord
import com.example.data.model.HafalanStatus
import com.example.data.model.MadinClass
import com.example.data.model.MadinClassConfig
import com.example.data.model.MadinDailyScheduleItem
import com.example.data.model.MadinScoreRecord
import com.example.data.model.MadinSession
import com.example.data.model.MasterKitab
import com.example.data.model.MasterTeacher
import com.example.data.model.SambanganVisitTicket
import com.example.data.repository.AcademicDormRepository
import com.example.data.repository.SimpRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Domain ViewModel khusus Tahfidz, Nilai & Kurikulum Madin, Kamar Asrama, Jadwal Piket, Sambangan, dan Mutaba'ah.
 */
class AcademicDormViewModel(
    private val repository: SimpRepository = SimpRepository.getInstance(),
    private val sharedUiState: MutableStateFlow<SimpUiState> = MutableStateFlow(SimpUiState()),
    @Suppress("UNUSED_PARAMETER") private val externalScope: CoroutineScope? = null
) : ViewModel() {

    constructor() : this(SimpRepository.getInstance())

    private val academicRepo: AcademicDormRepository get() = repository.academicDormRepository

    val hafalanRecords: StateFlow<List<HafalanRecord>> = academicRepo.hafalanRecords
    val madinClasses: List<MadinClass> = academicRepo.madinClasses
    val madinSessions: StateFlow<List<MadinSession>> = academicRepo.madinSessions
    val madinWeeklySchedule: List<MadinDailyScheduleItem> = academicRepo.madinWeeklySchedule
    val dailyLessons: StateFlow<List<DailyLesson>> = academicRepo.dailyLessons
    val masterTeachers: StateFlow<List<MasterTeacher>> = academicRepo.masterTeachers
    val masterKitabs: StateFlow<List<MasterKitab>> = academicRepo.masterKitabs
    val madinClassConfigs: StateFlow<List<MadinClassConfig>> = academicRepo.madinClassConfigs
    val dormRooms: StateFlow<List<DormRoom>> = academicRepo.dormRooms
    val madinScores: StateFlow<List<MadinScoreRecord>> = academicRepo.madinScores
    val piketAssignments: StateFlow<List<DormPiketAssignment>> = academicRepo.piketAssignments
    val sambanganTickets: StateFlow<List<SambanganVisitTicket>> = academicRepo.sambanganTickets
    val completedMutabaahIds: StateFlow<Set<String>> = academicRepo.completedMutabaahIds
    val studentDailyDays: StateFlow<Map<String, Set<Int>>> = academicRepo.studentDailyDays

    fun updateSambanganTickets(tickets: List<SambanganVisitTicket>) {
        academicRepo.updateSambanganTickets(tickets)
    }

    fun updateCompletedMutabaahIds(ids: Set<String>) {
        academicRepo.updateCompletedMutabaahIds(ids)
    }

    fun updateStudentDailyDays(daysMap: Map<String, Set<Int>>) {
        academicRepo.updateStudentDailyDays(daysMap)
    }

    fun updatePiketAssignmentsAndSync(assignments: List<DormPiketAssignment>) {
        academicRepo.updatePiketAssignmentsAndSync(assignments)
    }

    fun saveMasterTeacher(teacher: MasterTeacher, context: Context? = null) {
        academicRepo.saveMasterTeacher(teacher, context) { success ->
            val msg = if (success) "Master data guru '${teacher.name}' tersimpan di Firestore." else "Data guru tersimpan secara lokal."
            sharedUiState.update { it.copy(snackbarMessage = msg) }
        }
    }

    fun deleteMasterTeacher(teacherId: String, context: Context? = null) {
        academicRepo.deleteMasterTeacher(teacherId, context) { _ ->
            sharedUiState.update { it.copy(snackbarMessage = "Data guru berhasil dihapus.") }
        }
    }

    fun saveMasterKitab(kitab: MasterKitab, context: Context? = null) {
        academicRepo.saveMasterKitab(kitab, context) { success ->
            val msg = if (success) "Data kitab '${kitab.title}' tersimpan di Firestore." else "Data kitab tersimpan secara lokal."
            sharedUiState.update { it.copy(snackbarMessage = msg) }
        }
    }

    fun deleteMasterKitab(kitabId: String, context: Context? = null) {
        academicRepo.deleteMasterKitab(kitabId, context) { _ ->
            sharedUiState.update { it.copy(snackbarMessage = "Data kitab berhasil dihapus.") }
        }
    }

    fun saveMadinClassConfig(config: MadinClassConfig, context: Context? = null) {
        academicRepo.saveMadinClassConfig(config, context) { success ->
            val msg = if (success) "Konfigurasi '${config.className}' tersimpan di Firestore." else "Konfigurasi kelas tersimpan secara lokal."
            sharedUiState.update { it.copy(snackbarMessage = msg) }
        }
    }

    fun moveStudentRoom(studentId: String, targetRoomId: String, reason: String = "") {
        val msg = when (academicRepo.moveStudentRoomWithOutcome(studentId, targetRoomId, reason)) {
            AcademicDormRepository.MoveRoomOutcome.SUCCESS ->
                "Santri berhasil dipindahkan ke kamar baru (lokal)."
            AcademicDormRepository.MoveRoomOutcome.SAME_ROOM ->
                "Santri sudah menempati kamar tujuan tersebut."
            AcademicDormRepository.MoveRoomOutcome.ROOM_FULL ->
                "Gagal memindahkan: kapasitas kamar tujuan sudah penuh."
            AcademicDormRepository.MoveRoomOutcome.ROOM_CAPACITY_INVALID ->
                "Gagal memindahkan: kapasitas kamar tujuan tidak valid."
            AcademicDormRepository.MoveRoomOutcome.ROOM_NOT_FOUND ->
                "Gagal memindahkan: kamar tujuan tidak ditemukan."
            AcademicDormRepository.MoveRoomOutcome.STUDENT_NOT_FOUND ->
                "Gagal memindahkan: data santri tidak ditemukan."
        }
        sharedUiState.update { it.copy(snackbarMessage = msg) }
    }

    fun addDormRoom(room: DormRoom) {
        academicRepo.addDormRoom(room)
        sharedUiState.update { it.copy(snackbarMessage = "Kamar ${room.namaKamar} ditambahkan.") }
    }

    fun updateDormRoom(room: DormRoom) {
        academicRepo.updateDormRoom(room)
        sharedUiState.update { it.copy(snackbarMessage = "Data kamar ${room.namaKamar} diperbarui.") }
    }

    fun saveMadinScore(record: MadinScoreRecord) {
        academicRepo.saveMadinScore(record)
        sharedUiState.update { it.copy(snackbarMessage = "Nilai kitab '${record.kitabTitle}' berhasil disimpan.") }
    }

    fun batchSaveMadinScores(records: List<MadinScoreRecord>) {
        academicRepo.batchSaveMadinScores(records)
        sharedUiState.update { it.copy(snackbarMessage = "Berhasil menyimpan ${records.size} nilai ujian Madin.") }
    }

    fun setAddHafalanDialog(show: Boolean) {
        sharedUiState.update { it.copy(showAddHafalanDialog = show) }
    }

    fun recordHafalan(record: HafalanRecord) {
        academicRepo.addHafalanRecord(record)
        val role = repository.currentUser.value.role
        sharedUiState.update {
            it.copy(
                showAddHafalanDialog = false,
                snackbarMessage = "🔔 [${role.title}] Setoran QS. ${record.surahName} (${record.studentName}) tercatat & dikirim ke Wali/Santri!",
                snackbarActionLabel = "Lihat Tahfidz",
                snackbarActionType = SnackbarActionType.NAVIGATE_TO_TAB,
                snackbarTargetTab = MainNavigationTab.EDUCATION,
                isAlertSnackbar = true
            )
        }
    }

    fun approveHafalan(recordId: String, newStatus: HafalanStatus) {
        academicRepo.approveHafalanRecord(recordId, newStatus)
        sharedUiState.update {
            it.copy(
                snackbarMessage = "🔔 Evaluasi Tahfidz: Status setoran diperbarui ke '${newStatus.title}' (Notifikasi diteruskan ke Santri & Wali).",
                snackbarActionLabel = "Detail",
                snackbarActionType = SnackbarActionType.NAVIGATE_TO_TAB,
                snackbarTargetTab = MainNavigationTab.EDUCATION,
                isAlertSnackbar = true
            )
        }
    }

    fun updateMadinSession(sessionId: String, newKitabTitle: String, newTeacherName: String, newCategory: String) {
        if (!repository.currentUser.value.role.canManageMadinCurriculum) {
            sharedUiState.update { it.copy(snackbarMessage = "Akses ditolak: Hanya Admin Pesantren yang dapat mengubah Kitab & Pengampu Madin!") }
            return
        }
        academicRepo.updateMadinSession(sessionId, newKitabTitle, newTeacherName, newCategory)
        sharedUiState.update { it.copy(snackbarMessage = "Berhasil memperbarui Kitab ($newKitabTitle) & Ustaz Pengampu ($newTeacherName)") }
    }

    fun addMadinSession(sessionName: String, timeRange: String, kitabTitle: String, teacherName: String, category: String) {
        if (!repository.currentUser.value.role.canManageMadinCurriculum) {
            sharedUiState.update { it.copy(snackbarMessage = "Akses ditolak: Hanya Admin Pesantren yang dapat menambahkan Sesi Kitab Madin!") }
            return
        }
        academicRepo.addMadinSession(sessionName, timeRange, kitabTitle, teacherName, category)
        sharedUiState.update { it.copy(snackbarMessage = "Sesi & Kitab Diniyah Baru ($kitabTitle) berhasil ditambahkan!") }
    }
}
