package com.example.data.model

import com.example.data.repository.DisciplineLeaveRepository
import java.util.Locale

/**
 * Ringkasan agregasi jumlah ketidakhadiran / takziran santri per jenis kegiatan.
 * Hanya kegiatan dengan totalCount > 0 yang disertakan dalam daftar rekap agar tampilan
 * di layar HP Pengurus maupun Wali Santri tetap bersih, padat, dan langsung terbaca.
 */
data class ActivityAbsenceCountItem(
    val activityLabel: String,
    val activityCategory: String = DisciplineActivityCategories.TATA_TERTIB_UMUM,
    val activeCount: Int = 0,
    val completedCount: Int = 0,
    val totalCount: Int = activeCount + completedCount,
    val activePoints: Int = 0,
    val pendingViolationIds: List<String> = emptyList()
) {
    val hasActiveObligation: Boolean get() = activeCount > 0
    val isFullyCompleted: Boolean get() = activeCount == 0 && completedCount > 0
}

/**
 * Rekap lengkap jumlah ketidakhadiran per kegiatan untuk satu santri.
 */
data class StudentDisciplineActivityRecap(
    val studentId: String,
    val studentName: String,
    val className: String = "",
    val roomName: String = "",
    val items: List<ActivityAbsenceCountItem> = emptyList()
) {
    val activeItems: List<ActivityAbsenceCountItem>
        get() = items.filter { it.activeCount > 0 }

    val completedItems: List<ActivityAbsenceCountItem>
        get() = items.filter { it.completedCount > 0 }

    val totalActiveCount: Int
        get() = items.sumOf { it.activeCount }

    val totalCompletedCount: Int
        get() = items.sumOf { it.completedCount }

    val totalCount: Int
        get() = items.sumOf { it.totalCount }

    val totalActivePoints: Int
        get() = items.sumOf { it.activePoints }

    val pendingViolationIds: List<String>
        get() = items.flatMap { it.pendingViolationIds }.distinct()
}

/**
 * Engine agregasi murni untuk mengelompokkan catatan ketidakhadiran / takziran santri
 * dari koleksi Cloud bersama (`discipline_records`, `attendance_records`, presensi Madin & Sekolah)
 * menjadi ringkasan jumlah per kegiatan tanpa duplikasi.
 */
object DisciplineActivityRecapAggregator {

    const val LABEL_JAMAAH_SUBUH = "Jamaah Salat Subuh"
    const val LABEL_JAMAAH_DZUHUR_ASHAR = "Jamaah Salat Dzuhur / Ashar"
    const val LABEL_JAMAAH_MAGHRIB_ISYA = "Jamaah Salat Maghrib / Isya"
    const val LABEL_JAMAAH_LAINNYA = "Jamaah Salat / Ibadah"
    const val LABEL_MADIN = "Madrasah Diniyah (Madin)"
    const val LABEL_SEKOLAH = "Pelajaran Harian / Sekolah"
    const val LABEL_ABSEN_MALAM = "Absen Malam Asrama"
    const val LABEL_PIKET_ROAN = "Piket Kebersihan / Roan"
    const val LABEL_PERIZINAN_TELAT = "Keterlambatan Kembali Izin"

    private val CANONICAL_DISPLAY_ORDER = listOf(
        LABEL_JAMAAH_SUBUH,
        LABEL_JAMAAH_DZUHUR_ASHAR,
        LABEL_JAMAAH_MAGHRIB_ISYA,
        LABEL_JAMAAH_LAINNYA,
        LABEL_MADIN,
        LABEL_SEKOLAH,
        LABEL_ABSEN_MALAM,
        LABEL_PIKET_ROAN,
        LABEL_PERIZINAN_TELAT
    )

    private data class MutableActivityBucket(
        val activityLabel: String,
        var activityCategory: String,
        var activeCount: Int = 0,
        var completedCount: Int = 0,
        var activePoints: Int = 0,
        val pendingViolationIds: MutableList<String> = mutableListOf()
    )

    fun canonicalizeActivityLabel(
        activityName: String,
        activityCategory: String = "",
        moduleLabel: String = "",
        location: String = "",
        chronologyNote: String = "",
        recordId: String = ""
    ): String {
        val nameLower = activityName.lowercase(Locale.ROOT).trim()
        val catLower = activityCategory.lowercase(Locale.ROOT).trim()
        val modLower = moduleLabel.lowercase(Locale.ROOT).trim()
        val locLower = location.lowercase(Locale.ROOT).trim()
        val chronLower = chronologyNote.lowercase(Locale.ROOT).trim()
        val idLower = recordId.lowercase(Locale.ROOT).trim()
        val combined = "$nameLower $catLower $modLower"

        return when {
            nameLower.contains("subuh") -> LABEL_JAMAAH_SUBUH
            nameLower.contains("maghrib") || nameLower.contains("isya") -> LABEL_JAMAAH_MAGHRIB_ISYA
            nameLower.contains("dzuhur") || nameLower.contains("zuhur") ||
                nameLower.contains("ashar") || nameLower.contains("asar") -> LABEL_JAMAAH_DZUHUR_ASHAR
            nameLower.contains("absen malam") || nameLower.contains("apel malam") ||
                combined.contains("absen malam") -> LABEL_ABSEN_MALAM
            activityCategory.equals(DisciplineActivityCategories.KEBERSIHAN_PIKET, ignoreCase = true) ||
                combined.contains("piket") || combined.contains("roan") ||
                combined.contains("ro'an") || combined.contains("kebersihan") -> LABEL_PIKET_ROAN
            modLower == "sekolah" || idLower.contains("_school_") ||
                locLower.startsWith("ruang kelas") || chronLower.contains("pada pelajaran ") ||
                nameLower.contains("sekolah") || nameLower.contains("pelajaran") ||
                nameLower.contains("mts") || nameLower.contains("smp") ||
                nameLower.contains("sma") || Regex("\\bma\\b").containsMatchIn(nameLower) -> LABEL_SEKOLAH
            modLower == "madin" || idLower.contains("_madin_") ||
                locLower.startsWith("kelas madin") ||
                activityCategory.equals(DisciplineActivityCategories.MADRASAH_DINIYAH, ignoreCase = true) ||
                combined.contains("madin") || combined.contains("diniyah") ||
                combined.contains("sorogan") || combined.contains("kitab") -> LABEL_MADIN
            activityCategory.equals(DisciplineActivityCategories.PERIZINAN_TELAT, ignoreCase = true) ||
                combined.contains("overstay") || combined.contains("kembali izin") -> LABEL_PERIZINAN_TELAT
            activityCategory.equals(DisciplineActivityCategories.IBADAH_JAMAAH, ignoreCase = true) ||
                combined.contains("jamaah") || combined.contains("shalat") ||
                combined.contains("salat") || combined.contains("dhuha") ||
                combined.contains("tahajud") -> LABEL_JAMAAH_LAINNYA
            else -> activityName.trim().ifBlank {
                activityCategory.trim().ifBlank { "Kegiatan Pesantren" }
            }
        }
    }

    private fun inferCategoryForLabel(label: String, fallback: String): String = when (label) {
        LABEL_JAMAAH_SUBUH, LABEL_JAMAAH_DZUHUR_ASHAR, LABEL_JAMAAH_MAGHRIB_ISYA, LABEL_JAMAAH_LAINNYA ->
            DisciplineActivityCategories.IBADAH_JAMAAH
        LABEL_MADIN, LABEL_SEKOLAH ->
            DisciplineActivityCategories.MADRASAH_DINIYAH
        LABEL_PIKET_ROAN ->
            DisciplineActivityCategories.KEBERSIHAN_PIKET
        LABEL_PERIZINAN_TELAT ->
            DisciplineActivityCategories.PERIZINAN_TELAT
        else -> fallback.ifBlank { DisciplineActivityCategories.TATA_TERTIB_UMUM }
    }

    private fun normalizeKey(raw: String): String =
        raw.trim().lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_").trim('_')

    private fun isAutoFillNote(notes: String?): Boolean {
        val text = notes.orEmpty()
        return text.contains("Auto-Fill", ignoreCase = true) ||
            text.contains("Otomatis Hadir", ignoreCase = true)
    }

    /**
     * Agregasi jumlah ketidakhadiran/takziran untuk satu santri dari `discipline_records`
     * (`DisciplineViolationItem`) dan data presensi (`AttendanceRecord`, `MadinAttendanceRecord`,
     * `SchoolAttendanceRecord`) dengan deduplikasi penuh.
     */
    fun aggregateForStudent(
        studentId: String,
        studentName: String,
        className: String = "",
        roomName: String = "",
        violations: List<DisciplineViolationItem> = emptyList(),
        attendanceRecords: List<AttendanceRecord> = emptyList(),
        madinAttendanceRecords: List<MadinAttendanceRecord> = emptyList(),
        schoolAttendanceRecords: List<SchoolAttendanceRecord> = emptyList()
    ): StudentDisciplineActivityRecap {
        val buckets = linkedMapOf<String, MutableActivityBucket>()

        fun addToBucket(
            label: String,
            category: String,
            isCompleted: Boolean,
            points: Int = 0,
            pendingViolationId: String? = null
        ) {
            val bucket = buckets.getOrPut(label) {
                MutableActivityBucket(
                    activityLabel = label,
                    activityCategory = inferCategoryForLabel(label, category)
                )
            }
            if (isCompleted) {
                bucket.completedCount += 1
            } else {
                bucket.activeCount += 1
                bucket.activePoints += points
                if (!pendingViolationId.isNullOrBlank()) {
                    bucket.pendingViolationIds.add(pendingViolationId)
                }
            }
        }

        val studentViolations = violations.filter { it.studentId == studentId }
        val coveredSourceIds = mutableSetOf<String>()
        val coveredViolationIds = mutableSetOf<String>()
        val coveredDateSessionKeys = mutableSetOf<String>()

        studentViolations.forEach { v ->
            coveredViolationIds.add(v.id)
            if (v.sourceAttendanceId.isNotBlank()) {
                coveredSourceIds.add(v.sourceAttendanceId)
            }
            val dateKey = normalizeKey(v.date)
            val actKey = normalizeKey(v.effectiveActivityName)
            if (dateKey.isNotBlank() && actKey.isNotBlank()) {
                coveredDateSessionKeys.add("$dateKey|$actKey")
            }

            val label = canonicalizeActivityLabel(
                activityName = v.effectiveActivityName,
                activityCategory = v.activityCategory,
                location = v.location,
                chronologyNote = v.chronologyNote,
                recordId = v.id
            )
            addToBucket(
                label = label,
                category = v.activityCategory,
                isCompleted = v.isSanctionCompleted,
                points = v.points,
                pendingViolationId = if (v.isSanctionCompleted) null else v.id
            )
        }

        // Lengkapi dari attendance_records (ALPA saja agar tidak tertinggal bila belum disinkronkan ke discipline_records)
        attendanceRecords
            .filter { it.studentId == studentId && it.status == AttendanceStatus.ALPA && !isAutoFillNote(it.notes) }
            .forEach { rec ->
                val sessionKey = normalizeKey(rec.sessionName).ifBlank { rec.id }
                val detId = DisciplineLeaveRepository.buildDeterministicAttendanceViolationId(
                    studentId = rec.studentId,
                    date = rec.date,
                    sessionId = sessionKey
                )
                val dateSessionKey = "${normalizeKey(rec.date)}|${normalizeKey(rec.sessionName)}"
                if (rec.id in coveredSourceIds || detId in coveredViolationIds || dateSessionKey in coveredDateSessionKeys) {
                    return@forEach
                }
                coveredSourceIds.add(rec.id)
                coveredDateSessionKeys.add(dateSessionKey)
                val label = canonicalizeActivityLabel(
                    activityName = rec.sessionName,
                    moduleLabel = "Harian"
                )
                addToBucket(
                    label = label,
                    category = inferCategoryForLabel(label, DisciplineActivityCategories.IBADAH_JAMAAH),
                    isCompleted = false,
                    points = 15
                )
            }

        madinAttendanceRecords
            .filter { it.studentId == studentId && it.status == AttendanceStatus.ALPA && !isAutoFillNote(it.notes) }
            .forEach { rec ->
                val sesRaw = rec.sessionId.ifBlank { rec.sessionName }
                val sessionKey = "madin_${normalizeKey(rec.className)}_${normalizeKey(sesRaw)}"
                val detId = DisciplineLeaveRepository.buildDeterministicAttendanceViolationId(
                    studentId = rec.studentId,
                    date = rec.date,
                    sessionId = sessionKey
                )
                val activityTitle = if (rec.kitabTitle.isNotBlank() && !rec.sessionName.contains(rec.kitabTitle, ignoreCase = true)) {
                    "${rec.className} - ${rec.sessionName} (${rec.kitabTitle})"
                } else {
                    "${rec.className} - ${rec.sessionName.ifBlank { "Madrasah Diniyah" }}"
                }
                val dateSessionKey = "${normalizeKey(rec.date)}|${normalizeKey(activityTitle)}"
                if (rec.id in coveredSourceIds || detId in coveredViolationIds || dateSessionKey in coveredDateSessionKeys) {
                    return@forEach
                }
                coveredSourceIds.add(rec.id)
                coveredDateSessionKeys.add(dateSessionKey)
                addToBucket(
                    label = LABEL_MADIN,
                    category = DisciplineActivityCategories.MADRASAH_DINIYAH,
                    isCompleted = false,
                    points = 15
                )
            }

        schoolAttendanceRecords
            .filter { it.studentId == studentId && it.status == AttendanceStatus.ALPA && !isAutoFillNote(it.notes) }
            .forEach { rec ->
                val sessionKey = "school_${normalizeKey(rec.className)}_${normalizeKey(rec.subjectName)}_${normalizeKey(rec.periodName)}"
                val detId = DisciplineLeaveRepository.buildDeterministicAttendanceViolationId(
                    studentId = rec.studentId,
                    date = rec.date,
                    sessionId = sessionKey
                )
                val activityTitle = "${rec.subjectName} (${rec.className})"
                val dateSessionKey = "${normalizeKey(rec.date)}|${normalizeKey(activityTitle)}"
                if (rec.id in coveredSourceIds || detId in coveredViolationIds || dateSessionKey in coveredDateSessionKeys) {
                    return@forEach
                }
                coveredSourceIds.add(rec.id)
                coveredDateSessionKeys.add(dateSessionKey)
                addToBucket(
                    label = LABEL_SEKOLAH,
                    category = DisciplineActivityCategories.MADRASAH_DINIYAH,
                    isCompleted = false,
                    points = 15
                )
            }

        return StudentDisciplineActivityRecap(
            studentId = studentId,
            studentName = studentName,
            className = className,
            roomName = roomName,
            items = toSortedItems(buckets)
        )
    }

    /**
     * Agregasi dari daftar `DisciplineRecord` (mirrored dari `discipline_records`),
     * dikelompokkan per santri dan menyembunyikan kegiatan dengan jumlah 0.
     */
    fun aggregateByStudentFromDisciplineRecords(
        records: List<DisciplineRecord>
    ): List<StudentDisciplineActivityRecap> {
        return records
            .groupBy { it.studentId }
            .mapNotNull { (studentId, stRecords) ->
                val first = stRecords.firstOrNull() ?: return@mapNotNull null
                val buckets = linkedMapOf<String, MutableActivityBucket>()
                stRecords.forEach { rec ->
                    val label = canonicalizeActivityLabel(
                        activityName = rec.effectiveActivityName,
                        activityCategory = rec.activityCategory,
                        location = rec.location,
                        chronologyNote = rec.chronologyNote,
                        recordId = rec.id
                    )
                    val bucket = buckets.getOrPut(label) {
                        MutableActivityBucket(
                            activityLabel = label,
                            activityCategory = inferCategoryForLabel(label, rec.activityCategory)
                        )
                    }
                    if (rec.sanctionStatus == TakziranSanctionStatus.COMPLETED) {
                        bucket.completedCount += 1
                    } else {
                        bucket.activeCount += 1
                        bucket.activePoints += rec.points
                        bucket.pendingViolationIds.add(rec.id)
                    }
                }
                val items = toSortedItems(buckets)
                if (items.isEmpty()) return@mapNotNull null
                StudentDisciplineActivityRecap(
                    studentId = studentId,
                    studentName = first.studentName.ifBlank { "Santri" },
                    items = items
                )
            }
            .sortedWith(
                compareByDescending<StudentDisciplineActivityRecap> { it.totalActiveCount }
                    .thenByDescending { it.totalCount }
                    .thenBy { it.studentName }
            )
    }

    /**
     * Agregasi langsung dari daftar `TakziranAttendanceViolationDetail` (dipakai pada dialog / kartu ringkas).
     */
    fun aggregateFromViolationDetails(
        details: List<TakziranAttendanceViolationDetail>
    ): List<ActivityAbsenceCountItem> {
        val buckets = linkedMapOf<String, MutableActivityBucket>()
        details.forEach { detail ->
            val label = canonicalizeActivityLabel(
                activityName = detail.activityTitle,
                moduleLabel = detail.moduleLabel
            )
            val bucket = buckets.getOrPut(label) {
                MutableActivityBucket(
                    activityLabel = label,
                    activityCategory = inferCategoryForLabel(label, detail.moduleLabel)
                )
            }
            bucket.activeCount += 1
        }
        return toSortedItems(buckets)
    }

    /**
     * Format ringkasan satu baris untuk WhatsApp Wali Santri dan Rapor PDF:
     * Contoh: "Rekap Ketidakhadiran Takzir: Jamaah Salat Subuh (3x), Madrasah Diniyah (Madin) (2x), Absen Malam Asrama (4x)"
     */
    fun formatCompactRecapSummary(
        recap: StudentDisciplineActivityRecap,
        activeOnly: Boolean = true
    ): String {
        val entries = if (activeOnly) {
            recap.items.filter { it.activeCount > 0 }.map { "${it.activityLabel} (${it.activeCount}x)" }
        } else {
            recap.items.filter { it.totalCount > 0 }.map { "${it.activityLabel} (${it.totalCount}x)" }
        }
        return if (entries.isEmpty()) {
            if (recap.totalCompletedCount > 0 && activeOnly) {
                "Rekap Ketidakhadiran Takzir: Seluruh tanggungan takzir (${recap.totalCompletedCount}x) telah Selesai Pembinaan"
            } else {
                "Rekap Ketidakhadiran Takzir: Tidak ada ketidakhadiran / tanggungan aktif"
            }
        } else {
            "Rekap Ketidakhadiran Takzir: ${entries.joinToString(", ")}"
        }
    }

    /**
     * Format daftar bullet per baris untuk body pesan WhatsApp agar mudah dibaca Wali Santri.
     */
    fun formatBulletLines(
        recap: StudentDisciplineActivityRecap,
        activeOnly: Boolean = true
    ): String {
        val targetItems = if (activeOnly) {
            recap.items.filter { it.activeCount > 0 }
        } else {
            recap.items.filter { it.totalCount > 0 }
        }
        if (targetItems.isEmpty()) {
            return if (recap.totalCompletedCount > 0 && activeOnly) {
                "• Seluruh tanggungan pembinaan (${recap.totalCompletedCount}x) telah selesai."
            } else {
                "• Tidak ada catatan ketidakhadiran aktif."
            }
        }
        return targetItems.joinToString("\n") { item ->
            val count = if (activeOnly) item.activeCount else item.totalCount
            "• ${item.activityLabel} : *${count}x*"
        }
    }

    private fun toSortedItems(buckets: Map<String, MutableActivityBucket>): List<ActivityAbsenceCountItem> {
        return buckets.values
            .map { b ->
                ActivityAbsenceCountItem(
                    activityLabel = b.activityLabel,
                    activityCategory = b.activityCategory,
                    activeCount = b.activeCount,
                    completedCount = b.completedCount,
                    totalCount = b.activeCount + b.completedCount,
                    activePoints = b.activePoints,
                    pendingViolationIds = b.pendingViolationIds.distinct()
                )
            }
            .filter { it.totalCount > 0 }
            .sortedWith(
                compareBy<ActivityAbsenceCountItem> { item ->
                    val idx = CANONICAL_DISPLAY_ORDER.indexOf(item.activityLabel)
                    if (idx >= 0) idx else CANONICAL_DISPLAY_ORDER.size
                }.thenByDescending { it.activeCount }
                    .thenBy { it.activityLabel }
            )
    }
}
