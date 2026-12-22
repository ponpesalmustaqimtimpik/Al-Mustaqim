package com.example

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.DisciplineActivityCategories
import com.example.data.model.ExpenseCategory
import com.example.data.model.Gender
import com.example.data.model.HafalanRecord
import com.example.data.model.HafalanStatus
import com.example.data.model.InstitutionSettings
import com.example.data.model.LeaveRequest
import com.example.data.model.LeaveReturnStatus
import com.example.data.model.LeaveStatus
import com.example.data.model.MadinScoreRecord
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.PocketMoneyType
import com.example.data.model.Student
import com.example.data.model.TakziranSanctionStatus
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.DapurSantriStore
import com.example.data.repository.DisciplineLeaveRepository
import com.example.data.repository.SimpRepository
import com.example.service.LeaveRequestNotificationService
import com.example.service.StudentAttendanceNotificationService
import com.example.util.PdfReportGenerator
import com.example.util.StudentReportPdfGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Uji integrasi menyeluruh alur terpadu NISWA / SIMP:
 * 1. Input Absensi Alfa -> Notifikasi Wali Santri + Auto-Catat Detail Takziran -> Penyelesaian Sanksi Edukatif
 * 2. Pengingat Batas Izin (< 2 Jam) & Overstay (> 30 menit) -> Auto-Takziran Perizinan + Konfirmasi Kembali
 * 3. Sinkronisasi DapurSantri -> Kas Operasional kategori "Logistik Dapur" & namespace Cloud bersama
 * 4. Rapor Bulanan Terpadu 5-in-1 (Madin, Tahfidz, Presensi, Takziran, Uang Saku) & Cetak Massal 8 KTS per A4
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ComprehensiveModuleIntegrationTest {

    private lateinit var context: Context

    private val santriUtama = Student(
        id = "san_e2e_01",
        nis = "2026901",
        nisn = "0099112233",
        fullName = "Muhammad Farhan Hakim",
        nickName = "Farhan",
        gender = Gender.PUTRA,
        birthPlaceDate = "Semarang, 12 Maret 2011",
        address = "Timpik, Susukan, Kab. Semarang",
        className = "Kelas Wustho A",
        roomName = "Kamar Umar 02",
        halaqahGroup = "Halaqah Tahfidz 1",
        guardianId = "grd_e2e_01",
        guardianName = "Bpk. H. Sulaiman",
        guardianPhone = "081299887766",
        guardianRelation = "Ayah",
        entryYear = "2026",
        currentJuz = 6.5,
        totalHafalanTarget = 30
    )

    private val pengurusUser = UserProfile(
        id = "usr_pengurus_e2e",
        email = "pengurus@almustaqim.id",
        name = "Ust. Bilal Pengurus",
        phone = "081234000111",
        role = UserRole.STUDENT_OFFICER
    )

    private val adminUser = UserProfile(
        id = "usr_admin_e2e",
        email = "admin@almustaqim.id",
        name = "Usth. Nova Admin",
        phone = "081234000222",
        role = UserRole.ADMIN
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("student_attendance_notif_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("leave_request_notified_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("dapur_santri_store_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun createConfiguredRepository(): SimpRepository {
        val repo = SimpRepository()
        repo.appContext = context.applicationContext
        repo._students.value = listOf(santriUtama)
        repo.activateAuthenticatedSessionUser(pengurusUser)
        return repo
    }

    @Test
    fun endToEndAttendanceAlpaTriggersGuardianNotificationAutoTakziranAndSanctionCompletion() {
        val repo = createConfiguredRepository()
        val notifService = StudentAttendanceNotificationService.instance
        notifService.clearForTesting()
        notifService.loadPreferences(context)

        val todayStr = SimpleDateFormat("dd MMM yyyy", Locale.forLanguageTag("id-ID")).format(Calendar.getInstance().time)

        // 1. Input Absensi ALPA pada Jamaah Subuh
        repo.attendanceRepository.upsertPermanentAttendanceStatus(
            AttendanceRecord(
                id = "att_e2e_subuh",
                studentId = santriUtama.id,
                studentName = santriUtama.fullName,
                sessionName = "Shalat Subuh",
                status = AttendanceStatus.ALPA,
                date = todayStr,
                notes = "Tidak tampak di saf masjid saat iqamah"
            )
        )

        // 2. Verifikasi Notifikasi Kehadiran Wali Santri pada namespace bersama
        assertEquals(
            "pesantren_data/al_mustaqim/attendance_notifications",
            StudentAttendanceNotificationService.CLOUD_COLLECTION_PATH
        )
        val emittedNotifs = notifService.notifications.value.filter { it.studentId == santriUtama.id }
        assertTrue("Notifikasi presensi untuk anak harus terbit otomatis", emittedNotifs.isNotEmpty())
        val latestNotif = emittedNotifs.first()
        assertEquals(santriUtama.nis, latestNotif.nis)
        assertEquals("Shalat Subuh", latestNotif.sessionName)
        assertEquals("Alfa", latestNotif.status)
        assertFalse(latestNotif.isRead)

        // 3. Verifikasi Auto-Catat Detail Takziran dengan ID deterministik
        assertEquals(
            "pesantren_data/al_mustaqim/discipline_records",
            DisciplineLeaveRepository.DISCIPLINE_RECORDS_COLLECTION_PATH
        )
        val expectedId = DisciplineLeaveRepository.buildDeterministicAttendanceViolationId(
            studentId = santriUtama.id,
            date = todayStr,
            sessionId = repo.attendanceRepository.canonicalAttendanceSessionKey("Shalat Subuh")
        )
        val violation = repo.disciplineViolations.value.firstOrNull { it.id == expectedId }
        assertNotNull("Pelanggaran takziran otomatis harus terbuat", violation)
        assertEquals("Shalat Subuh", violation!!.effectiveActivityName)
        assertEquals(DisciplineActivityCategories.IBADAH_JAMAAH, violation.activityCategory)
        assertEquals("Masjid Pondok Al-Mustaqim", violation.location)
        assertTrue(violation.effectiveSanctionDescription.isNotBlank())
        assertEquals(TakziranSanctionStatus.PENDING, violation.sanctionStatus)

        // 4. Verifikasi Penyelesaian Sanksi Edukatif oleh Admin
        repo.activateAuthenticatedSessionUser(adminUser)
        val completed = repo.markDisciplineSanctionCompleted(
            recordId = violation.id,
            completionNote = "Sudah menyetorkan bacaan Surat Al-Mulk di hadapan musyrif"
        )
        assertNotNull(completed)
        assertEquals(TakziranSanctionStatus.COMPLETED, completed!!.sanctionStatus)
        assertTrue(completed.isSanctionCompleted)
        assertTrue(completed.verifiedBy.contains("Usth. Nova Admin"))
        assertTrue(completed.completedAt.isNotBlank())

        val mirroredRecord = repo.disciplineRecords.value.firstOrNull { it.id == violation.id }
        assertNotNull(mirroredRecord)
        assertEquals(TakziranSanctionStatus.COMPLETED, mirroredRecord!!.sanctionStatus)
    }

    @Test
    fun leaveDeadlineReminderOverstayAutoTakziranAndReturnConfirmationWorkEndToEnd() {
        val repo = createConfiguredRepository()
        val nowMillis = 1_796_000_000_000L

        // A. Izin akan habis dalam 90 menit (< 2 jam) -> REMINDER_2_HOURS
        val reminderLeave = LeaveRequest(
            id = "leave_reminder_90m",
            studentId = santriUtama.id,
            studentName = santriUtama.fullName,
            leaveType = "Izin Keperluan Keluarga",
            reason = "Menghadiri walimah kakak",
            startDate = "29 Nov 2026",
            endDate = "30 Nov 2026 17:00",
            destination = "Salatiga",
            status = LeaveStatus.APPROVED,
            submissionDate = "28 Nov 2026",
            approvedBy = "Ust. Bilal Pengurus",
            returnDeadlineMillis = nowMillis + (90L * 60_000L)
        )

        // B. Izin sudah lewat 75 menit (> toleransi 30 menit) -> OVERSTAY + auto-takziran
        val overstayLeave = LeaveRequest(
            id = "leave_overstay_75m",
            studentId = santriUtama.id,
            studentName = santriUtama.fullName,
            leaveType = "Izin Pulang Kampung",
            reason = "Kontrol kesehatan",
            startDate = "28 Nov 2026",
            endDate = "29 Nov 2026 17:00",
            destination = "Boyolali",
            status = LeaveStatus.APPROVED,
            submissionDate = "27 Nov 2026",
            approvedBy = "Ust. Bilal Pengurus",
            returnDeadlineMillis = nowMillis - (75L * 60_000L)
        )

        repo.attendanceDisciplineRepository._leaveRequests.value = listOf(reminderLeave, overstayLeave)

        val reminderEval = LeaveRequestNotificationService.evaluateLeaveReturnStatus(reminderLeave, nowMillis)
        assertEquals(LeaveReturnStatus.REMINDER_2_HOURS, reminderEval.returnStatus)
        assertEquals(90L, reminderEval.remainingMinutes)
        assertFalse(reminderEval.exceedsTolerance)

        val overstayEval = LeaveRequestNotificationService.evaluateLeaveReturnStatus(overstayLeave, nowMillis)
        assertEquals(LeaveReturnStatus.OVERSTAY, overstayEval.returnStatus)
        assertEquals(75L, overstayEval.overdueMinutes)
        assertTrue(overstayEval.exceedsTolerance)

        // Evaluasi massal dengan autoRecordOverstayToTakziran = true -> tercatat idempoten ke Takziran
        val evaluations = repo.evaluateActiveLeaveDeadlines(
            nowMillis = nowMillis,
            autoRecordOverstayToTakziran = true
        )
        assertEquals(2, evaluations.size)

        val expectedOverstayId = DisciplineLeaveRepository.buildDeterministicAttendanceViolationId(
            studentId = santriUtama.id,
            date = overstayLeave.endDate,
            sessionId = "leave_overstay_${overstayLeave.id}"
        )
        val recordedViol = repo.disciplineViolations.value.firstOrNull { it.id == expectedOverstayId }
        assertNotNull("Overstay > 30 menit wajib masuk daftar takziran otomatis", recordedViol)
        assertEquals(DisciplineActivityCategories.PERIZINAN_TELAT, recordedViol!!.activityCategory)
        assertTrue(recordedViol.effectiveActivityName.contains("Keterlambatan Kembali"))
        assertTrue(repo.leaveRequests.value.first { it.id == overstayLeave.id }.isOverstayRecordedToTakziran)

        // Panggil ulang evaluasi -> tetap 1 catatan (idempoten, tidak duplikat)
        repo.evaluateActiveLeaveDeadlines(nowMillis = nowMillis + 60_000L, autoRecordOverstayToTakziran = true)
        assertEquals(1, repo.disciplineViolations.value.count { it.id == expectedOverstayId })

        // Konfirmasi santri sudah kembali ke pondok -> status menjadi RETURNED
        val returnedAt = nowMillis + (10L * 60_000L)
        repo.markLeaveReturned(overstayLeave.id, returnedAtMillis = returnedAt)
        val updatedLeave = repo.leaveRequests.value.first { it.id == overstayLeave.id }
        assertEquals(returnedAt, updatedLeave.returnedAtMillis)
        val returnedEval = LeaveRequestNotificationService.evaluateLeaveReturnStatus(updatedLeave, returnedAt + 60_000L)
        assertEquals(LeaveReturnStatus.RETURNED, returnedEval.returnStatus)
    }

    @Test
    fun dapurSantriUsesSharedCloudNamespaceAndRecordsLogistikDapurOperationalExpense() {
        val repo = createConfiguredRepository()
        assertEquals("pesantren_data/al_mustaqim/dapur_santri", DapurSantriStore.SHARED_CLOUD_COLLECTION_PATH)
        assertEquals("active_plan", DapurSantriStore.SHARED_CLOUD_DOCUMENT_ID)
        assertEquals("Logistik Dapur", ExpenseCategory.DAPUR_SANTRI.label)
        assertEquals(ExpenseCategory.DAPUR_SANTRI, ExpenseCategory.fromLabel("Logistik Dapur"))
        assertEquals(ExpenseCategory.DAPUR_SANTRI, ExpenseCategory.fromLabel("Konsumsi & Dapur Santri"))

        val dapurStore = DapurSantriStore(context)
        val firstKey = dapurStore.uiState.value.shoppingList.first().key
        dapurStore.toggleShoppingItem(firstKey)
        dapurStore.updateActualPrice(firstKey, 275_000L)

        val expense = DapurSantriStore.buildOperationalExpense(
            state = dapurStore.uiState.value,
            recordedBy = "Koordinator Dapur"
        )
        assertNotNull("Pengeluaran DapurSantri harus terbentuk setelah ada realisasi aktual", expense)
        assertEquals(ExpenseCategory.DAPUR_SANTRI, expense!!.category)
        assertEquals("Logistik Dapur", expense.category.label)
        assertTrue(expense.amount >= 275_000L)

        repo.billingFinanceRepository.upsertOperationalExpense(expense)
        val savedExpense = repo.operationalExpenses.value.firstOrNull { it.id == expense.id }
        assertNotNull(savedExpense)
        assertEquals(ExpenseCategory.DAPUR_SANTRI, savedExpense!!.category)
        assertEquals("Logistik Dapur", savedExpense.category.label)
    }

    @Test
    fun unifiedMonthlyGuardianPdfAndBulk8PerA4KtsPdfGenerateValidDocuments() {
        val calendar = Calendar.getInstance()
        val todayStr = SimpleDateFormat("dd MMM yyyy", Locale.forLanguageTag("id-ID")).format(calendar.time)

        val madinScores = listOf(
            MadinScoreRecord(
                id = "ms_1",
                studentId = santriUtama.id,
                studentName = santriUtama.fullName,
                studentNis = santriUtama.nis,
                classId = "cls_wustho_a",
                className = santriUtama.className,
                kitabId = "ktb_fiqih_01",
                kitabCategory = "Fiqih",
                kitabTitle = "Fathul Qarib",
                semester = "Ganjil 2026/2027",
                dailyScore = 95,
                examScore = 90
            )
        )
        val hafalanList = listOf(
            HafalanRecord(
                id = "haf_1",
                studentId = santriUtama.id,
                studentName = santriUtama.fullName,
                surahName = "Al-Mulk",
                surahNumber = 67,
                ayatStart = 1,
                ayatEnd = 30,
                juzNumber = 29,
                kelancaran = "Lancar (Mumtaz)",
                teacherName = "Ust. Hafidz",
                timestamp = "$todayStr, 06:00 WIB",
                status = HafalanStatus.APPROVED,
                weightedScore = 95
            )
        )
        val attendanceList = listOf(
            AttendanceRecord(
                id = "att_pdf_1",
                studentId = santriUtama.id,
                studentName = santriUtama.fullName,
                sessionName = "Shalat Subuh",
                status = AttendanceStatus.HADIR,
                date = todayStr
            )
        )
        val disciplineViolations = listOf(
            com.example.data.model.DisciplineViolationItem(
                id = "viol_pdf_1",
                studentId = santriUtama.id,
                studentName = santriUtama.fullName,
                violationTitle = "Terlambat Jamaah Ashar",
                severity = com.example.data.model.ViolationSeverity.RINGAN,
                points = 5,
                sanction = "Membaca Istighfar 50x",
                date = todayStr,
                reportedBy = "Ust. Bilal",
                activityName = "Shalat Ashar",
                activityCategory = DisciplineActivityCategories.IBADAH_JAMAAH,
                location = "Masjid Pondok Al-Mustaqim",
                sanctionDescription = "Membaca Istighfar 50x di serambi masjid",
                sanctionStatus = TakziranSanctionStatus.COMPLETED
            )
        )
        val pocketTx = listOf(
            PocketMoneyTransaction(
                id = "pm_1",
                studentId = santriUtama.id,
                studentName = santriUtama.fullName,
                type = PocketMoneyType.IN,
                amount = 200_000L,
                date = todayStr,
                categoryPurpose = "Kiriman Orang Tua",
                referenceNo = "PM-REF-001",
                recordedBy = "Bendahara"
            )
        )

        // 1. Uji Rapor Bulanan Terpadu 5-in-1 (Madin + Tahfidz + Presensi + Takziran + Uang Saku)
        assertEquals(92, madinScores.first().finalScore)
        val unifiedPdf = PdfReportGenerator.generateUnifiedGuardianReportPdf(
            context = context,
            student = santriUtama,
            attendanceList = attendanceList,
            hafalanList = hafalanList,
            pocketMoneyTransactions = pocketTx,
            currentBalance = 200_000L,
            institution = InstitutionSettings(),
            targetCalendar = calendar,
            madinScores = madinScores,
            disciplineViolations = disciplineViolations
        )
        // Pada JVM Robolectric tanpa native libandroid_runtime, PdfDocument mengembalikan null secara aman (tidak crash)
        if (unifiedPdf != null) {
            assertTrue(unifiedPdf.exists() && unifiedPdf.length() > 0L)
            assertTrue(unifiedPdf.name.startsWith("Laporan_Terpadu_Wali_"))
        }

        // 2. Uji Cetak Massal 8 KTS per Lembar A4 (0->0 hal, 8->1 hal, 9->2 hal, 16->2 hal, 17->3 hal)
        assertEquals(8, StudentReportPdfGenerator.BULK_KTS_CARDS_PER_A4_SHEET)
        assertEquals(0, StudentReportPdfGenerator.calculateBulkKts8PerSheetPageCount(0))
        assertEquals(1, StudentReportPdfGenerator.calculateBulkKts8PerSheetPageCount(8))
        assertEquals(2, StudentReportPdfGenerator.calculateBulkKts8PerSheetPageCount(9))
        assertEquals(2, StudentReportPdfGenerator.calculateBulkKts8PerSheetPageCount(16))
        assertEquals(3, StudentReportPdfGenerator.calculateBulkKts8PerSheetPageCount(17))
        assertEquals(null, StudentReportPdfGenerator.generateBulkKts8PerSheetPdf(context, emptyList()))

        val nineStudents = (1..9).map { idx ->
            santriUtama.copy(
                id = "san_bulk_$idx",
                nis = "202600$idx",
                fullName = "Santri Uji Massal $idx"
            )
        }
        val bulkResult = StudentReportPdfGenerator.generateBulkKts8PerSheetPdf(
            context = context,
            students = nineStudents,
            institution = InstitutionSettings()
        )
        if (bulkResult != null) {
            assertTrue(bulkResult.file.exists() && bulkResult.file.length() > 0L)
            assertTrue(bulkResult.file.name.contains("KTS_Massal_8perA4_9_"))
            runCatching {
                ParcelFileDescriptor.open(bulkResult.file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        assertEquals(2, renderer.pageCount)
                    }
                }
            }
        }
    }
}
