package com.example.ui.navigation

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AttendanceRecord
import com.example.data.model.HafalanRecord
import com.example.data.model.HealthRecord
import com.example.data.model.InstitutionSettings
import com.example.data.model.LaundryItem
import com.example.data.model.MadinAttendanceRecord
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.Student
import com.example.data.model.UserProfile
import com.example.ui.SimpUiState
import com.example.ui.SimpViewModel
import com.example.ui.screens.StudentsScreen

@Composable
fun SantriTabRoute(
    currentUser: UserProfile,
    institution: InstitutionSettings = InstitutionSettings(),
    students: List<Student>,
    hafalanRecords: List<HafalanRecord> = emptyList(),
    attendanceRecords: List<AttendanceRecord> = emptyList(),
    madinAttendanceRecords: List<MadinAttendanceRecord> = emptyList(),
    healthRecords: List<HealthRecord> = emptyList(),
    laundryItems: List<LaundryItem> = emptyList(),
    pocketMoneyTransactions: List<PocketMoneyTransaction> = emptyList(),
    uiState: SimpUiState,
    viewModel: SimpViewModel,
    context: Context
) {
    val uploadingPhotoStudentIds by viewModel.uploadingPhotoStudentIds.collectAsStateWithLifecycle()
    val pendingOfflinePhotoStudentIds by viewModel.pendingOfflinePhotoStudentIds.collectAsStateWithLifecycle()

    StudentsScreen(
        currentUser = currentUser,
        institution = institution,
        students = students,
        hafalanRecords = hafalanRecords,
        attendanceRecords = attendanceRecords,
        madinAttendanceRecords = madinAttendanceRecords,
        healthRecords = healthRecords,
        laundryItems = laundryItems,
        pocketMoneyTransactions = pocketMoneyTransactions,
        uploadingPhotoStudentIds = uploadingPhotoStudentIds,
        pendingOfflinePhotoStudentIds = pendingOfflinePhotoStudentIds,
        searchQuery = uiState.studentSearchQuery,
        selectedClassFilter = uiState.selectedClassFilter,
        showAddStudentDialog = uiState.showAddStudentDialog,
        selectedStudentDetail = uiState.selectedStudentDetail,
        onSearchChange = { viewModel.setStudentSearchQuery(it) },
        onClassFilterChange = { viewModel.setSelectedClassFilter(it) },
        onOpenAddStudent = { viewModel.setAddStudentDialog(it) },
        onAddStudent = { viewModel.addStudent(it) },
        onSelectStudent = { viewModel.selectStudentDetail(it) },
        onUpdateStudentPhoto = { studentId, photoUri ->
            viewModel.updateStudentPhoto(studentId, photoUri, context)
        },
        onUpdateCredentials = { studentId, stUser, stPass, grdUser, grdPass ->
            viewModel.updateStudentAndGuardianCredentials(studentId, stUser, stPass, grdUser, grdPass)
        },
        onUpdateStudent = { viewModel.updateStudent(it) },
        onTakeScheduledDebtAction = { targetStudent ->
            viewModel.openPocketMoneyForStudentDebt(targetStudent)
        },
        onOpenCredentialManager = { viewModel.setCredentialManagerDialog(true) }
    )
}
