package com.example.data.repository

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.example.data.model.*
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

/**
 * Repository Manajemen Penerimaan Peserta Didik Baru (PPDB) Pondok Pesantren MTsT Al-Mustaqim.
 * Mendukung:
 * - Offline-first persistence (disimpan aman di local storage)
 * - Sinkronisasi asynchronous ke Firestore collection "tbl_ppdb"
 * - Konversi calon santri berstatus Lulus/Daftar Ulang menjadi santri aktif di database pesantren
 * - Pemformatan pesan notifikasi WhatsApp resmi ber-Kop Surat Pesantren
 */
class PpdbRepository(
    context: Context,
    customFirestore: FirebaseFirestore? = null
) {
    private val appContext: Context = context.applicationContext
    private val firestore: FirebaseFirestore? by lazy {
        customFirestore ?: runCatching { FirebaseFirestore.getInstance() }.getOrNull()
    }
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs: SharedPreferences = createProtectedPrefs(appContext)

    private val _applicants = MutableStateFlow<List<PpdbApplicant>>(emptyList())
    val applicants: StateFlow<List<PpdbApplicant>> = _applicants.asStateFlow()

    init {
        loadLocalApplicants()
    }

    private fun loadLocalApplicants() {
        val rawJson = prefs.getString(KEY_APPLICANTS_JSON, null)
        if (rawJson.isNullOrBlank()) {
            val seeded = seedInitialApplicants()
            _applicants.value = seeded
            saveToPreferences(seeded)
        } else {
            try {
                val parsed = parseApplicantsJson(rawJson)
                _applicants.value = if (parsed.isEmpty()) {
                    val seeded = seedInitialApplicants()
                    saveToPreferences(seeded)
                    seeded
                } else {
                    parsed
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed parsing PPDB JSON from storage", e)
                val seeded = seedInitialApplicants()
                _applicants.value = seeded
            }
        }
    }

    private fun saveToPreferences(list: List<PpdbApplicant>) {
        try {
            val jsonArray = JSONArray()
            list.forEach { item ->
                jsonArray.put(applicantToJson(item))
            }
            prefs.edit().putString(KEY_APPLICANTS_JSON, jsonArray.toString()).apply()
        } catch (e: Exception) {
            Log.e(TAG, "Error saving PPDB applicants to preferences", e)
        }
    }

    private fun applicantToJson(item: PpdbApplicant): JSONObject {
        return JSONObject().apply {
            put("id", item.id)
            put("registrationNumber", item.registrationNumber)
            put("fullName", item.fullName)
            put("nickName", item.nickName)
            put("gender", item.gender.name)
            put("nisn", item.nisn)
            put("nik", item.nik)
            put("birthPlace", item.birthPlace)
            put("birthDate", item.birthDate)
            put("schoolOrigin", item.schoolOrigin)
            put("chosenProgram", item.chosenProgram.name)
            put("track", item.track.name)
            put("wave", item.wave.name)
            put("guardianName", item.guardianName)
            put("guardianRelation", item.guardianRelation)
            put("guardianPhone", item.guardianPhone)
            put("guardianJob", item.guardianJob)
            put("fullAddress", item.fullAddress)
            put("medicalHistory", item.medicalHistory)
            put("status", item.status.name)
            put("testSchedule", item.testSchedule)
            put("testLocation", item.testLocation)
            put("scoreQuran", item.scoreQuran)
            put("scoreIslamicKnowledge", item.scoreIslamicKnowledge)
            put("scoreInterview", item.scoreInterview)
            put("examinerNotes", item.examinerNotes)
            put("registrationFeePaid", item.registrationFeePaid)
            put("downPaymentPaid", item.downPaymentPaid)
            put("hasKk", item.hasKk)
            put("hasAkta", item.hasAkta)
            put("hasIjazahOrSkl", item.hasIjazahOrSkl)
            put("hasPhoto", item.hasPhoto)
            put("hasSuratSehat", item.hasSuratSehat)
            put("kkUri", item.kkUri)
            put("aktaUri", item.aktaUri)
            put("photoUri", item.photoUri)
            put("ijazahOrSklUri", item.ijazahOrSklUri)
            put("suratSehatUri", item.suratSehatUri)
            put("sertifikatOrSktmUri", item.sertifikatOrSktmUri)
            put("isTransferredToActiveStudent", item.isTransferredToActiveStudent)
            put("transferredStudentId", item.transferredStudentId ?: "")
            put("registeredAt", item.registeredAt)
            put("updatedAtEpoch", item.updatedAtEpoch)
        }
    }

    private fun parseApplicantsJson(rawJson: String): List<PpdbApplicant> {
        val list = mutableListOf<PpdbApplicant>()
        val array = JSONArray(rawJson)
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val applicant = PpdbApplicant(
                id = obj.optString("id", UUID.randomUUID().toString()),
                registrationNumber = obj.optString("registrationNumber", "PPDB-2026-000"),
                fullName = obj.optString("fullName", "Calon Santri"),
                nickName = obj.optString("nickName", ""),
                gender = runCatching { Gender.valueOf(obj.optString("gender", Gender.PUTRA.name)) }.getOrDefault(Gender.PUTRA),
                nisn = obj.optString("nisn", ""),
                nik = obj.optString("nik", ""),
                birthPlace = obj.optString("birthPlace", "Semarang"),
                birthDate = obj.optString("birthDate", "15 Jan 2013"),
                schoolOrigin = obj.optString("schoolOrigin", ""),
                chosenProgram = runCatching { PpdbProgram.valueOf(obj.optString("chosenProgram", PpdbProgram.MTST_TAHFIDZ.name)) }.getOrDefault(PpdbProgram.MTST_TAHFIDZ),
                track = runCatching { PpdbTrack.valueOf(obj.optString("track", PpdbTrack.REGULER.name)) }.getOrDefault(PpdbTrack.REGULER),
                wave = runCatching { PpdbWave.valueOf(obj.optString("wave", PpdbWave.GELOMBANG_1.name)) }.getOrDefault(PpdbWave.GELOMBANG_1),
                guardianName = obj.optString("guardianName", ""),
                guardianRelation = obj.optString("guardianRelation", "Ayah"),
                guardianPhone = obj.optString("guardianPhone", ""),
                guardianJob = obj.optString("guardianJob", ""),
                fullAddress = obj.optString("fullAddress", ""),
                medicalHistory = obj.optString("medicalHistory", "Tidak ada alergi"),
                status = runCatching { PpdbStatus.valueOf(obj.optString("status", PpdbStatus.MENUNGGU_VERIFIKASI.name)) }.getOrDefault(PpdbStatus.MENUNGGU_VERIFIKASI),
                testSchedule = obj.optString("testSchedule", ""),
                testLocation = obj.optString("testLocation", "Gedung Utama Ponpes Al-Mustaqim Timpik Susukan"),
                scoreQuran = obj.optDouble("scoreQuran", 0.0),
                scoreIslamicKnowledge = obj.optDouble("scoreIslamicKnowledge", 0.0),
                scoreInterview = obj.optDouble("scoreInterview", 0.0),
                examinerNotes = obj.optString("examinerNotes", ""),
                registrationFeePaid = obj.optBoolean("registrationFeePaid", false),
                downPaymentPaid = obj.optLong("downPaymentPaid", 0L),
                hasKk = obj.optBoolean("hasKk", false),
                hasAkta = obj.optBoolean("hasAkta", false),
                hasIjazahOrSkl = obj.optBoolean("hasIjazahOrSkl", false),
                hasPhoto = obj.optBoolean("hasPhoto", false),
                hasSuratSehat = obj.optBoolean("hasSuratSehat", false),
                kkUri = obj.optString("kkUri", ""),
                aktaUri = obj.optString("aktaUri", ""),
                photoUri = obj.optString("photoUri", ""),
                ijazahOrSklUri = obj.optString("ijazahOrSklUri", ""),
                suratSehatUri = obj.optString("suratSehatUri", ""),
                sertifikatOrSktmUri = obj.optString("sertifikatOrSktmUri", ""),
                isTransferredToActiveStudent = obj.optBoolean("isTransferredToActiveStudent", false),
                transferredStudentId = obj.optString("transferredStudentId").takeIf { it.isNotBlank() },
                registeredAt = obj.optString("registeredAt", "10 Jan 2026"),
                updatedAtEpoch = obj.optLong("updatedAtEpoch", System.currentTimeMillis())
            )
            list.add(applicant)
        }
        return list
    }

    /**
     * Menghasilkan nomor registrasi otomatis berikutnya: PPDB-2026-001, PPDB-2026-002, dst.
     */
    @Synchronized
    fun generateNextRegistrationNumber(): String {
        val currentMax = _applicants.value.mapNotNull { applicant ->
            val numStr = applicant.registrationNumber.substringAfterLast("-", "")
            numStr.toIntOrNull()
        }.maxOrNull() ?: 0
        val next = currentMax + 1
        return "PPDB-2026-%03d".format(next)
    }

    /**
     * Mendaftarkan Calon Santri Baru secara offline-first dan sinkronkan ke cloud.
     */
    suspend fun registerApplicant(applicant: PpdbApplicant): Result<PpdbApplicant> = withContext(Dispatchers.IO) {
        try {
            val regNum = if (applicant.registrationNumber.isBlank() || applicant.registrationNumber.contains("000")) {
                generateNextRegistrationNumber()
            } else {
                applicant.registrationNumber
            }
            val dateStr = if (applicant.registeredAt.isBlank()) {
                SimpleDateFormat("dd MMM yyyy", Locale.forLanguageTag("id-ID")).format(Date())
            } else {
                applicant.registeredAt
            }
            val prepared = applicant.copy(
                registrationNumber = regNum,
                registeredAt = dateStr,
                updatedAtEpoch = System.currentTimeMillis()
            )

            val updatedList = listOf(prepared) + _applicants.value.filter { it.id != prepared.id }
            _applicants.value = updatedList
            saveToPreferences(updatedList)

            // Async sync to Firestore
            ioScope.launch {
                syncToFirestore(prepared)
            }

            Result.success(prepared)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed registering applicant", t)
            Result.failure(t)
        }
    }

    /**
     * Memperbarui data pendaftar (termasuk status, nilai seleksi, atau jadwal tes).
     */
    suspend fun updateApplicant(applicant: PpdbApplicant): Result<PpdbApplicant> = withContext(Dispatchers.IO) {
        try {
            val updated = applicant.copy(updatedAtEpoch = System.currentTimeMillis())
            val current = _applicants.value.toMutableList()
            val index = current.indexOfFirst { it.id == updated.id }
            if (index >= 0) {
                current[index] = updated
            } else {
                current.add(0, updated)
            }
            _applicants.value = current
            saveToPreferences(current)

            ioScope.launch {
                syncToFirestore(updated)
            }

            Result.success(updated)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed updating applicant", t)
            Result.failure(t)
        }
    }

    suspend fun updateStatus(id: String, status: PpdbStatus, notes: String? = null) {
        val applicant = _applicants.value.find { it.id == id } ?: return
        val updated = applicant.copy(
            status = status,
            examinerNotes = notes ?: applicant.examinerNotes
        )
        updateApplicant(updated)
    }

    suspend fun updateScores(id: String, quran: Double, islamic: Double, interview: Double, notes: String) {
        val applicant = _applicants.value.find { it.id == id } ?: return
        val total = (quran * 0.40) + (islamic * 0.30) + (interview * 0.30)
        val calculated = (total * 10.0).toLong() / 10.0
        val determinedStatus = if (calculated >= 70.0) PpdbStatus.LULUS_SELEKSI else PpdbStatus.TIDAK_LULUS
        val updated = applicant.copy(
            scoreQuran = quran,
            scoreIslamicKnowledge = islamic,
            scoreInterview = interview,
            examinerNotes = notes,
            status = determinedStatus
        )
        updateApplicant(updated)
    }

    suspend fun setTestSchedule(id: String, schedule: String, location: String) {
        val applicant = _applicants.value.find { it.id == id } ?: return
        val updated = applicant.copy(
            testSchedule = schedule,
            testLocation = location,
            status = PpdbStatus.JADWAL_TES
        )
        updateApplicant(updated)
    }

    suspend fun updatePayment(id: String, feePaid: Boolean, downPayment: Long) {
        val applicant = _applicants.value.find { it.id == id } ?: return
        val updated = applicant.copy(
            registrationFeePaid = feePaid,
            downPaymentPaid = downPayment
        )
        updateApplicant(updated)
    }

    /**
     * Menyimpan berkas persyaratan calon santri dari Uri (dari photo picker / document picker)
     * ke penyimpanan internal aplikasi agar persisten across app restarts & process recreation.
     * Mengembalikan URI file lokal (file:// URI).
     */
    suspend fun saveDocumentFile(
        applicantId: String,
        docType: PpdbDocumentType,
        sourceUri: Uri
    ): String = withContext(Dispatchers.IO) {
        try {
            val docsDir = File(appContext.filesDir, "ppdb_documents/$applicantId").apply {
                if (!exists()) mkdirs()
            }
            val mimeType = appContext.contentResolver.getType(sourceUri)
            val extension = when {
                mimeType?.contains("pdf") == true -> "pdf"
                mimeType?.contains("png") == true -> "png"
                mimeType?.contains("webp") == true -> "webp"
                else -> "jpg"
            }
            val destFile = File(docsDir, "${docType.code}_${System.currentTimeMillis()}.$extension")

            appContext.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext sourceUri.toString()

            Uri.fromFile(destFile).toString()
        } catch (e: Exception) {
            Log.e(TAG, "Error saving document file for applicant $applicantId (${docType.code})", e)
            sourceUri.toString()
        }
    }

    /**
     * Melampirkan berkas persyaratan ke pendaftar dan sinkronkan ke local storage & cloud.
     */
    suspend fun attachDocument(
        applicantId: String,
        docType: PpdbDocumentType,
        fileUri: String
    ): Result<PpdbApplicant> = withContext(Dispatchers.IO) {
        try {
            val applicant = _applicants.value.find { it.id == applicantId }
                ?: return@withContext Result.failure(IllegalArgumentException("Pendaftar dengan ID $applicantId tidak ditemukan."))

            val updated = applicant.withDocument(docType, fileUri)
            val current = _applicants.value.toMutableList()
            val index = current.indexOfFirst { it.id == applicantId }
            if (index >= 0) {
                current[index] = updated
            } else {
                current.add(0, updated)
            }
            _applicants.value = current
            saveToPreferences(current)

            ioScope.launch {
                syncToFirestore(updated)
            }
            Result.success(updated)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed attaching document $docType to applicant $applicantId", t)
            Result.failure(t)
        }
    }

    /**
     * Menghapus lampiran berkas persyaratan dari pendaftar.
     */
    suspend fun removeDocument(
        applicantId: String,
        docType: PpdbDocumentType
    ): Result<PpdbApplicant> = withContext(Dispatchers.IO) {
        try {
            val applicant = _applicants.value.find { it.id == applicantId }
                ?: return@withContext Result.failure(IllegalArgumentException("Pendaftar dengan ID $applicantId tidak ditemukan."))

            val oldUri = applicant.getDocumentUri(docType)
            if (oldUri.isNotBlank()) {
                runCatching {
                    val file = if (oldUri.startsWith("file://")) {
                        File(Uri.parse(oldUri).path ?: "")
                    } else {
                        File(oldUri)
                    }
                    if (file.exists()) {
                        file.delete()
                    }
                }
            }

            val updated = applicant.withDocument(docType, "")
            val current = _applicants.value.toMutableList()
            val index = current.indexOfFirst { it.id == applicantId }
            if (index >= 0) {
                current[index] = updated
            }
            _applicants.value = current
            saveToPreferences(current)

            ioScope.launch {
                syncToFirestore(updated)
            }
            Result.success(updated)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed removing document $docType from applicant $applicantId", t)
            Result.failure(t)
        }
    }

    suspend fun deleteApplicant(id: String): Boolean = withContext(Dispatchers.IO) {
        val current = _applicants.value.toMutableList()
        val removed = current.removeAll { it.id == id }
        if (removed) {
            _applicants.value = current
            saveToPreferences(current)
            ioScope.launch {
                runCatching {
                    firestore?.collection("tbl_ppdb")?.document(id)?.delete()?.await()
                }
            }
        }
        removed
    }

    fun findApplicant(query: String): PpdbApplicant? {
        val clean = query.trim()
        if (clean.isBlank()) return null
        val lower = clean.lowercase(Locale.ROOT)
        return _applicants.value.find { applicant ->
            applicant.registrationNumber.equals(clean, ignoreCase = true) ||
                    applicant.guardianPhone.replace(Regex("[^0-9]"), "").endsWith(clean.replace(Regex("[^0-9]"), "")) ||
                    applicant.nisn.equals(clean, ignoreCase = true) ||
                    applicant.nik.equals(clean, ignoreCase = true) ||
                    applicant.fullName.lowercase(Locale.ROOT).contains(lower)
        }
    }

    /**
     * Konversi Calon Santri Diterima/Daftar Ulang langsung menjadi Santri Aktif di database Pesantren.
     * Secara otomatis membuat entitas Student dengan NIS resmi, pembagian kelas, kamar asrama, dan halaqah.
     */
    suspend fun convertToActiveStudent(
        applicantId: String,
        simpRepository: SimpRepository
    ): Result<Student> = withContext(Dispatchers.IO) {
        try {
            val applicant = _applicants.value.find { it.id == applicantId }
                ?: return@withContext Result.failure(IllegalArgumentException("Data pendaftar tidak ditemukan."))

            if (applicant.isTransferredToActiveStudent && !applicant.transferredStudentId.isNullOrBlank()) {
                val existing = simpRepository.students.value.find { it.id == applicant.transferredStudentId }
                if (existing != null) {
                    return@withContext Result.success(existing)
                }
            }

            // Hitung NIS Baru otomatis (contoh: 2026001, 2026002, dst)
            val existingStudents = simpRepository.students.value
            val currentYearPrefix = "2026"
            val highestNisSuffix = existingStudents.mapNotNull {
                if (it.nis.startsWith(currentYearPrefix)) {
                    it.nis.removePrefix(currentYearPrefix).toIntOrNull()
                } else null
            }.maxOrNull() ?: 0
            val newNis = "%s%03d".format(currentYearPrefix, highestNisSuffix + 1)

            val assignedClass = when (applicant.chosenProgram) {
                PpdbProgram.MTST_TAHFIDZ -> "Kelas 1 MTsT"
                PpdbProgram.MTST_REGULER -> "Kelas 1 Ula"
                PpdbProgram.TAHFIDZ_MUKIM -> "Takhasus Tahfidz"
            }

            val assignedRoom = if (applicant.gender == Gender.PUTRI) {
                "Kamar Khadijah"
            } else {
                "Kamar Abu Bakar"
            }

            val assignedHalaqah = if (applicant.gender == Gender.PUTRI) {
                "Halaqah Putri Wustho"
            } else {
                "Halaqah Ula Al-Mustaqim"
            }

            val newStudentId = "st_ppdb_${applicant.id.take(8)}"
            val newStudent = Student(
                id = newStudentId,
                nis = newNis,
                nisn = applicant.nisn.ifBlank { "00" + newNis },
                fullName = applicant.fullName,
                nickName = applicant.nickName.ifBlank { applicant.fullName.substringBefore(" ") },
                gender = applicant.gender,
                birthPlaceDate = "${applicant.birthPlace}, ${applicant.birthDate}",
                address = applicant.fullAddress,
                className = assignedClass,
                roomName = assignedRoom,
                halaqahGroup = assignedHalaqah,
                guardianId = "g_$newStudentId",
                guardianName = applicant.guardianName,
                guardianPhone = applicant.guardianPhone,
                guardianRelation = applicant.guardianRelation,
                entryYear = "2026",
                status = "Aktif",
                isBoarding = true,
                currentJuz = 0.0,
                totalHafalanTarget = 30,
                schoolInfaqAmount = 100_000L
            )

            // Masukkan ke database SimpRepository
            simpRepository.addStudent(newStudent)

            // Tandai pendaftar bahwa sudah resmi menjadi santri aktif
            val updatedApplicant = applicant.copy(
                isTransferredToActiveStudent = true,
                transferredStudentId = newStudentId,
                status = PpdbStatus.DAFTAR_ULANG,
                updatedAtEpoch = System.currentTimeMillis()
            )
            updateApplicant(updatedApplicant)

            Log.i(TAG, "Successfully transferred PPDB applicant ${applicant.fullName} ($newNis) to active students!")
            Result.success(newStudent)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed transferring applicant to active student", t)
            Result.failure(t)
        }
    }

    fun getStatisticSummary(): PpdbStatisticSummary {
        val list = _applicants.value
        return PpdbStatisticSummary(
            totalApplicants = list.size,
            putraCount = list.count { it.gender == Gender.PUTRA },
            putriCount = list.count { it.gender == Gender.PUTRI },
            verifiedCount = list.count { it.status == PpdbStatus.TERVERIFIKASI },
            testScheduledCount = list.count { it.status == PpdbStatus.JADWAL_TES },
            passedCount = list.count { it.status == PpdbStatus.LULUS_SELEKSI || it.status == PpdbStatus.DAFTAR_ULANG },
            enrolledCount = list.count { it.status == PpdbStatus.DAFTAR_ULANG },
            pendingVerificationCount = list.count { it.status == PpdbStatus.MENUNGGU_VERIFIKASI }
        )
    }

    private suspend fun syncToFirestore(applicant: PpdbApplicant) {
        try {
            val map = hashMapOf(
                "id" to applicant.id,
                "registrationNumber" to applicant.registrationNumber,
                "fullName" to applicant.fullName,
                "nickName" to applicant.nickName,
                "gender" to applicant.gender.name,
                "nisn" to applicant.nisn,
                "nik" to applicant.nik,
                "birthPlace" to applicant.birthPlace,
                "birthDate" to applicant.birthDate,
                "schoolOrigin" to applicant.schoolOrigin,
                "chosenProgram" to applicant.chosenProgram.name,
                "track" to applicant.track.name,
                "wave" to applicant.wave.name,
                "guardianName" to applicant.guardianName,
                "guardianRelation" to applicant.guardianRelation,
                "guardianPhone" to applicant.guardianPhone,
                "guardianJob" to applicant.guardianJob,
                "fullAddress" to applicant.fullAddress,
                "medicalHistory" to applicant.medicalHistory,
                "status" to applicant.status.name,
                "testSchedule" to applicant.testSchedule,
                "testLocation" to applicant.testLocation,
                "scoreQuran" to applicant.scoreQuran,
                "scoreIslamicKnowledge" to applicant.scoreIslamicKnowledge,
                "scoreInterview" to applicant.scoreInterview,
                "examinerNotes" to applicant.examinerNotes,
                "registrationFeePaid" to applicant.registrationFeePaid,
                "downPaymentPaid" to applicant.downPaymentPaid,
                "hasKk" to applicant.hasKk,
                "hasAkta" to applicant.hasAkta,
                "hasIjazahOrSkl" to applicant.hasIjazahOrSkl,
                "hasPhoto" to applicant.hasPhoto,
                "hasSuratSehat" to applicant.hasSuratSehat,
                "kkUri" to applicant.kkUri,
                "aktaUri" to applicant.aktaUri,
                "photoUri" to applicant.photoUri,
                "ijazahOrSklUri" to applicant.ijazahOrSklUri,
                "suratSehatUri" to applicant.suratSehatUri,
                "sertifikatOrSktmUri" to applicant.sertifikatOrSktmUri,
                "isTransferredToActiveStudent" to applicant.isTransferredToActiveStudent,
                "transferredStudentId" to (applicant.transferredStudentId ?: ""),
                "registeredAt" to applicant.registeredAt,
                "updatedAtEpoch" to applicant.updatedAtEpoch
            )
            val fs = firestore ?: return
            fs.collection("tbl_ppdb").document(applicant.id).set(map, SetOptions.merge()).await()
            Log.d(TAG, "Successfully synced applicant ${applicant.registrationNumber} to Firestore")
        } catch (e: Exception) {
            Log.w(TAG, "Firestore sync pending for ${applicant.registrationNumber}: ${e.message}")
        }
    }

    /**
     * Format Template WhatsApp Resmi untuk Bukti Pendaftaran Santri Baru.
     */
    fun formatWhatsAppRegistrationReceipt(applicant: PpdbApplicant): String {
        return """
            *BUKTI PENDAFTARAN SANTRI BARU (PPDB 2026/2027)*
            *PONDOK PESANTREN MTsT AL-MUSTAQIM*
            _Timpik, Kec. Susukan, Kab. Semarang, Jawa Tengah_
            ━━━━━━━━━━━━━━━━━━━━━
            Assalamu'alaikum Wr. Wb.
            Yth. Bapak/Ibu *${applicant.guardianName}*,

            Alhamdulillah, pendaftaran calon santri baru telah kami terima dengan rincian:

            📋 *No. Registrasi:* ${applicant.registrationNumber}
            👤 *Nama Calon Santri:* ${applicant.fullName}
            🚻 *Jenis Kelamin:* ${applicant.gender.label}
            🏫 *Asal Sekolah:* ${applicant.schoolOrigin.ifBlank { "-" }}
            📖 *Pilihan Program:* ${applicant.chosenProgram.title}
            🎯 *Jalur Seleksi:* ${applicant.track.title}
            📅 *Gelombang:* ${applicant.wave.title}
            📌 *Status Berkas:* ${applicant.status.label}

            *Tahapan Selanjutnya:*
            1. Panitia PPDB akan memverifikasi kelengkapan berkas fisik & administrasi.
            2. Jadwal tes seleksi baca Al-Qur'an & wawancara akan diberitahukan melalui WhatsApp ini.
            3. Pantau status pendaftaran secara mandiri melalui menu PPDB di aplikasi NISWA Al-Mustaqim.

            *Sekretariat & Layanan Informasi PPDB:*
            • Pengurus / Kepala MTsT (Ust. H. Widodo): 0857-0022-0282
            • Sekretaris PPDB (Usth. Nova): 0881-0368-15670
            • Bendahara PPDB (Usth. Siti Munawaroh): 0813-9012-3456
            • Email Resmi: ${UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_EMAIL}

            Wassalamu'alaikum Wr. Wb.
        """.trimIndent()
    }

    /**
     * Format Template WhatsApp Undangan Tes Seleksi.
     */
    fun formatWhatsAppInvitationTest(applicant: PpdbApplicant): String {
        val schedule = applicant.testSchedule.ifBlank { "Ahad, 15 Maret 2026 (Pukul 08:30 WIB - Selesai)" }
        val location = applicant.testLocation.ifBlank { "Gedung Tahfidz Ponpes Al-Mustaqim Timpik Susukan" }
        return """
            *UNDANGAN TES SELEKSI CALON SANTRI BARU*
            *PONDOK PESANTREN MTsT AL-MUSTAQIM*
            ━━━━━━━━━━━━━━━━━━━━━
            Assalamu'alaikum Wr. Wb.
            Yth. Wali Calon Santri *${applicant.guardianName}*,

            Berdasarkan verifikasi berkas pendaftaran dengan No. Registrasi *${applicant.registrationNumber}*, ananda:

            👤 *Nama:* ${applicant.fullName}
            📖 *Program:* ${applicant.chosenProgram.title}

            Dinyatakan *LOLOS ADMINISTRASI* dan diundang untuk mengikuti Tes Seleksi pada:

            📅 *Waktu:* $schedule
            📍 *Lokasi:* $location
            📝 *Materi Seleksi:*
               1. Tes Membaca Al-Qur'an & Makhorijul Huruf
               2. Praktik Wudhu & Sholat Fardhu
               3. Wawancara Komitmen Orang Tua / Wali

            *Perlengkapan yang Wajib Dibawa:*
            • Bukti Kartu Pendaftaran PPDB
            • Fotokopi KK & Akta Kelahiran (2 Lembar)
            • Mushaf Al-Qur'an Pribadi
            • Berpakaian sopan, rapi & muslim/muslimah

            Konfirmasi kehadiran: Balas pesan ini atau hubungi Panitia PPDB (0857-0022-0282).

            Wassalamu'alaikum Wr. Wb.
        """.trimIndent()
    }

    /**
     * Format Template WhatsApp Pengumuman Kelulusan / Penerimaan Santri.
     */
    fun formatWhatsAppGraduationAnnouncement(applicant: PpdbApplicant): String {
        return """
            *SURAT KEPUTUSAN KELULUSAN SELEKSI PPDB 2026/2027*
            *PONDOK PESANTREN MTsT AL-MUSTAQIM SUSUKAN*
            ━━━━━━━━━━━━━━━━━━━━━
            Assalamu'alaikum Wr. Wb.
            Yth. Bapak/Ibu *${applicant.guardianName}*,

            Alhamdulillah, berdasarkan hasil tes seleksi membaca Al-Qur'an dan wawancara, Panitia PPDB memutuskan bahwa ananda:

            📋 *No. Registrasi:* ${applicant.registrationNumber}
            👤 *Nama Calon Santri:* ${applicant.fullName}
            🌟 *Nilai Akhir Seleksi:* ${applicant.finalSelectionScore} / 100
            🎉 *HASIL KEPUTUSAN:* *DINYATAKAN DITERIMA* di Pondok Pesantren MTsT Al-Mustaqim.

            *Prosedur Daftar Ulang:*
            1. Pelunasan uang pangkal & perlengkapan santri mulai tanggal 15 - 31 Maret 2026.
            2. Pengambilan paket seragam, modul kitab, dan pembagian kamar asrama.
            3. Jadwal Masuk Asrama & Khutbah Ta'aruf: Ahad, 12 Juli 2026.

            Selamat bergabung di keluarga besar Pondok Pesantren MTsT Al-Mustaqim. Semoga ananda menjadi santri yang sholeh/sholehah, mutafaqqih fiddin, dan hafidz/hafidzah 30 Juz.

            *Kontak Sekretariat & Layanan Daftar Ulang:*
            • Pengurus Pesantren (Ust. H. Widodo): 0857-0022-0282
            • Sekretaris PPDB (Usth. Nova): 0881-0368-15670
            • Email Resmi: ${UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_EMAIL}

            Wassalamu'alaikum Wr. Wb.
        """.trimIndent()
    }

    private fun seedInitialApplicants(): List<PpdbApplicant> {
        return listOf(
            PpdbApplicant(
                id = "ppdb_app_001",
                registrationNumber = "PPDB-2026-001",
                fullName = "Ahmad Fauzan Hakim",
                nickName = "Fauzan",
                gender = Gender.PUTRA,
                nisn = "0112345678",
                nik = "3322011501130001",
                birthPlace = "Semarang",
                birthDate = "15 Jan 2013",
                schoolOrigin = "SDN 1 Susukan",
                chosenProgram = PpdbProgram.MTST_TAHFIDZ,
                track = PpdbTrack.PRESTASI_TAHFIDZ,
                wave = PpdbWave.GELOMBANG_1,
                guardianName = "H. Suparman",
                guardianRelation = "Ayah",
                guardianPhone = "0812-2554-3210",
                guardianJob = "Wiraswasta",
                fullAddress = "Dsn. Timpik RT 02/RW 01, Kec. Susukan, Kab. Semarang",
                medicalHistory = "Sehat wal afiat, tidak ada riwayat asma",
                status = PpdbStatus.LULUS_SELEKSI,
                testSchedule = "Sabtu, 14 Februari 2026, 09:00 WIB",
                scoreQuran = 92.0,
                scoreIslamicKnowledge = 85.0,
                scoreInterview = 90.0,
                examinerNotes = "Hafalan lancar 2 Juz mutqin, makhraj fasih, motivasi sangat tinggi.",
                registrationFeePaid = true,
                downPaymentPaid = 2_500_000L,
                hasKk = false,
                hasAkta = false,
                hasIjazahOrSkl = false,
                hasPhoto = false,
                hasSuratSehat = false,
                kkUri = "",
                aktaUri = "",
                photoUri = "",
                ijazahOrSklUri = "",
                suratSehatUri = "",
                sertifikatOrSktmUri = "",
                registeredAt = "15 Jan 2026"
            ),
            PpdbApplicant(
                id = "ppdb_app_002",
                registrationNumber = "PPDB-2026-002",
                fullName = "Nabila Putri Azzahra",
                nickName = "Nabila",
                gender = Gender.PUTRI,
                nisn = "0123456789",
                nik = "3322014503130002",
                birthPlace = "Salatiga",
                birthDate = "23 Mar 2013",
                schoolOrigin = "MI Ma'arif Salatiga",
                chosenProgram = PpdbProgram.MTST_TAHFIDZ,
                track = PpdbTrack.REGULER,
                wave = PpdbWave.GELOMBANG_1,
                guardianName = "Hj. Siti Rohmah",
                guardianRelation = "Ibu",
                guardianPhone = "0858-7654-3210",
                guardianJob = "Guru",
                fullAddress = "Jl. Sukowati No. 45, Sidorejo, Kota Salatiga",
                medicalHistory = "Alergi debu ringan",
                status = PpdbStatus.JADWAL_TES,
                testSchedule = "Ahad, 15 Maret 2026, 08:30 WIB",
                testLocation = "Gedung Putri MTsT Al-Mustaqim",
                registrationFeePaid = true,
                downPaymentPaid = 0L,
                hasKk = false,
                hasAkta = false,
                hasPhoto = false,
                hasSuratSehat = false,
                hasIjazahOrSkl = false,
                kkUri = "",
                aktaUri = "",
                photoUri = "",
                suratSehatUri = "",
                registeredAt = "02 Feb 2026"
            ),
            PpdbApplicant(
                id = "ppdb_app_003",
                registrationNumber = "PPDB-2026-003",
                fullName = "Muhammad Rayhan Al-Ghifari",
                nickName = "Rayhan",
                gender = Gender.PUTRA,
                nisn = "0134567890",
                nik = "3322011005130003",
                birthPlace = "Boyolali",
                birthDate = "10 Mei 2013",
                schoolOrigin = "SDN 2 Karanggede",
                chosenProgram = PpdbProgram.MTST_REGULER,
                track = PpdbTrack.PRESTASI_AKADEMIK,
                wave = PpdbWave.GELOMBANG_1,
                guardianName = "Bambang Triyono",
                guardianRelation = "Ayah",
                guardianPhone = "0813-9012-3456",
                guardianJob = "PNS",
                fullAddress = "Jl. Karanggede - Susukan Km. 3, Boyolali",
                status = PpdbStatus.TERVERIFIKASI,
                registrationFeePaid = true,
                hasKk = false,
                hasAkta = false,
                hasPhoto = false,
                hasSuratSehat = false,
                hasIjazahOrSkl = false,
                kkUri = "",
                aktaUri = "",
                registeredAt = "18 Feb 2026"
            ),
            PpdbApplicant(
                id = "ppdb_app_004",
                registrationNumber = "PPDB-2026-004",
                fullName = "Fatimah Zahra Kusuma",
                nickName = "Zahra",
                gender = Gender.PUTRI,
                nisn = "0145678901",
                nik = "3322016208130004",
                birthPlace = "Semarang",
                birthDate = "22 Agu 2013",
                schoolOrigin = "SD Islam Al-Azhar",
                chosenProgram = PpdbProgram.TAHFIDZ_MUKIM,
                track = PpdbTrack.BEASISWA_YATIM,
                wave = PpdbWave.GELOMBANG_1,
                guardianName = "Endang Sulastri",
                guardianRelation = "Ibu",
                guardianPhone = "0821-3456-7890",
                guardianJob = "Pedagang",
                fullAddress = "Dsn. Duren RT 04/RW 02, Kec. Tengaran, Kab. Semarang",
                status = PpdbStatus.MENUNGGU_VERIFIKASI,
                registrationFeePaid = false,
                hasKk = false,
                hasAkta = false,
                hasPhoto = false,
                hasSuratSehat = false,
                hasIjazahOrSkl = false,
                registeredAt = "28 Feb 2026"
            )
        )
    }

    companion object {
        private const val TAG = "PpdbRepository"
        private const val PREFS_NAME = "ppdb_storage_prefs"
        private const val ENCRYPTED_PREFS_NAME = "ppdb_storage_encrypted_prefs"
        private const val KEY_APPLICANTS_JSON = "key_ppdb_applicants_json"

        private fun createProtectedPrefs(context: Context): SharedPreferences {
            return runCatching {
                val masterKey = MasterKey.Builder(context.applicationContext)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                EncryptedSharedPreferences.create(
                    context.applicationContext,
                    ENCRYPTED_PREFS_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            }.onFailure { err ->
                Log.w(TAG, "EncryptedSharedPreferences tidak tersedia, memakai penyimpanan privat lokal sementara", err)
            }.getOrElse {
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            }
        }

        val officialFeeItems = listOf(
            PpdbFeeItem(
                title = "Infaq Pendaftaran & Ujian Seleksi",
                amountPutra = 150_000L,
                amountPutri = 150_000L,
                description = "Biaya administrasi berkas, modul seleksi & konsumsi saat ujian"
            ),
            PpdbFeeItem(
                title = "Infaq Pembangunan & Sarana Pesantren",
                amountPutra = 2_500_000L,
                amountPutri = 2_500_000L,
                description = "Pembangunan ruang kelas, asrama, masjid & laboratorium (Bisa diangsur)"
            ),
            PpdbFeeItem(
                title = "Paket Seragam Resmi Santri (4 Stel)",
                amountPutra = 850_000L,
                amountPutri = 950_000L,
                description = "Seragam Biru Putih MTs, Pramuka Lengkap, Gamis Pesantren, Kaos Olahraga (+ Jilbab Putri)"
            ),
            PpdbFeeItem(
                title = "Kitab Salaf, Modul Pelajaran & Mushaf",
                amountPutra = 650_000L,
                amountPutri = 650_000L,
                description = "Mushaf Madinah standar, Kitab Mabadi Fiqhiyah, Jurumiyah, Aqidatul Awam, Khulasoh"
            ),
            PpdbFeeItem(
                title = "Perlengkapan Kamar Asrama",
                amountPutra = 1_250_000L,
                amountPutri = 1_250_000L,
                description = "Kasur busa Inoac bergaransi, sprei, bantal & lemari santri nomor urut"
            ),
            PpdbFeeItem(
                title = "Syahriyah & Konsumsi Dapur Perdana",
                amountPutra = 600_000L,
                amountPutri = 600_000L,
                description = "SPP bulan pertama, makan 3x sehari bergizi, laundry harian, listrik & air"
            )
        )

        val officialContactPersons = listOf(
            // 1. Pengurus & Pengasuh Pesantren
            PpdbContactPerson(
                name = "KH. Ahmad Syuhada / Dewan Pengasuh",
                roleOrTitle = "Pengasuh Pondok Pesantren Al-Mustaqim",
                category = PpdbContactCategory.PENGURUS_PESANTREN,
                phone = "0857-0022-0282",
                description = "Konsultasi kurikulum tahfidz & pengasuhan santri mukim",
                isPrimaryForWhatsApp = true
            ),
            PpdbContactPerson(
                name = "Ust. H. Widodo, S.Pd.I",
                roleOrTitle = "Direktur Pendidikan & Kepala MTsT",
                category = PpdbContactCategory.PENGURUS_PESANTREN,
                phone = "0857-0022-0282",
                description = "Kebijakan akademik madrasah formal & pendaftaran santri baru",
                isPrimaryForWhatsApp = true
            ),
            PpdbContactPerson(
                name = "Ust. M. Khoiruddin, S.Pd",
                roleOrTitle = "Kepala Keasramaan & Kedisiplinan",
                category = PpdbContactCategory.PENGURUS_PESANTREN,
                phone = "0812-2554-3210",
                description = "Informasi fasilitas asrama, kamar santri & tata tertib mukim"
            ),

            // 2. Panitia Penerimaan Santri Baru (PPDB)
            PpdbContactPerson(
                name = "Ust. H. Widodo, S.Pd.I",
                roleOrTitle = "Ketua Panitia PPDB 2026/2027",
                category = PpdbContactCategory.PANITIA_PPDB,
                phone = "0857-0022-0282",
                description = "Penanggung jawab utama pendaftaran & jadwal ujian seleksi",
                isPrimaryForWhatsApp = true
            ),
            PpdbContactPerson(
                name = "Usth. Nova Zakiyatun Niswa, S.Pd",
                roleOrTitle = "Sekretaris PPDB & Verifikasi Dokumen",
                category = PpdbContactCategory.PANITIA_PPDB,
                phone = "0881-0368-15670",
                description = "Verifikasi berkas persyaratan, legalisir rapor, NISN & KK",
                isPrimaryForWhatsApp = true
            ),
            PpdbContactPerson(
                name = "Usth. Siti Munawaroh, S.E",
                roleOrTitle = "Bendahara PPDB & Administrasi Keuangan",
                category = PpdbContactCategory.PANITIA_PPDB,
                phone = "0813-9012-3456",
                description = "Konfirmasi pembayaran infaq formulir & daftar ulang santri"
            ),
            PpdbContactPerson(
                name = "Ust. M. Rizal (Narahubung Putra)",
                roleOrTitle = "Layanan Informasi Calon Santriwan",
                category = PpdbContactCategory.PANITIA_PPDB,
                phone = "0858-7654-3210",
                description = "Konsultasi pendaftaran khusus santri putra"
            ),
            PpdbContactPerson(
                name = "Usth. Zahra Nurul (Narahubung Putri)",
                roleOrTitle = "Layanan Informasi Calon Santriwati",
                category = PpdbContactCategory.PANITIA_PPDB,
                phone = "0821-3456-7890",
                description = "Konsultasi pendaftaran khusus santri putri"
            ),

            // 3. Email Resmi & Surat Digital
            PpdbContactPerson(
                name = "Email Resmi Pondok Pesantren",
                roleOrTitle = "Surat Resmi & Administrasi Umum",
                category = PpdbContactCategory.LAYANAN_EMAIL,
                email = UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_EMAIL,
                description = "Kirim berkas digital, surat rekomendasi beasiswa & surat permohonan"
            ),
            PpdbContactPerson(
                name = "Email Panitia PPDB",
                roleOrTitle = "Sekretariat Penerimaan Santri Baru",
                category = PpdbContactCategory.LAYANAN_EMAIL,
                email = "ppdb@almustaqim.id",
                description = "Layanan tanya-jawab dan konfirmasi pendaftaran online"
            ),

            // 4. Kantor Sekretariat & Alamat
            PpdbContactPerson(
                name = "Kantor Sekretariat PPDB Kampus Al-Mustaqim",
                roleOrTitle = "Dsn. Timpik RT 02/RW 01, Kec. Susukan, Kab. Semarang, Jawa Tengah 50777",
                category = PpdbContactCategory.KANTOR_SEKRETARIAT,
                phone = "0857-0022-0282",
                email = UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_EMAIL,
                description = "Buka setiap hari pukul 07.30 - 16.30 WIB (Sabtu-Ahad tetap melayani formulir & survei asrama)"
            )
        )

        // Safe: PpdbRepository only stores context.applicationContext (never an Activity/Fragment context).
        @SuppressLint("StaticFieldLeak")
        @Volatile
        private var INSTANCE: PpdbRepository? = null

        fun getInstance(context: Context): PpdbRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: PpdbRepository(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
