package com.example.util

import com.example.data.model.UserRole
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Pengaturan batas durasi waktu pengisian absensi setelah kegiatan selesai.
 * Batas maksimal dikunci pada 120 menit (2 jam) setelah kegiatan berakhir.
 */
data class AttendanceWindowSettings(
    val isEnabled: Boolean = true,
    val durationMinutes: Int = AttendanceTimeWindowHelper.MAX_DURATION_MINUTES,
    val allowAdminOverride: Boolean = true
) {
    val clampedDurationMinutes: Int
        get() = durationMinutes.coerceIn(
            AttendanceTimeWindowHelper.MIN_DURATION_MINUTES,
            AttendanceTimeWindowHelper.MAX_DURATION_MINUTES
        )
}

data class ActivityTimeRange(
    val startMinutes: Int,
    val endMinutes: Int
) {
    fun formatScheduleLabel(): String =
        "${AttendanceTimeWindowHelper.formatMinutesOfDay(startMinutes)} - ${AttendanceTimeWindowHelper.formatMinutesOfDay(endMinutes)} WIB"
}

enum class AttendanceWindowPhase {
    DISABLED,
    NOT_STARTED,
    OPEN_IN_PROGRESS,
    OPEN_GRACE_PERIOD,
    EXPIRED,
    ADMIN_OVERRIDE
}

data class AttendanceWindowEvaluation(
    val phase: AttendanceWindowPhase,
    val canRecord: Boolean,
    val activityScheduleLabel: String,
    val deadlineLabel: String,
    val durationLabel: String,
    val statusTitle: String,
    val statusMessage: String,
    val minutesRemaining: Int = 0
)

object AttendanceTimeWindowHelper {
    const val MIN_DURATION_MINUTES = 15
    const val MAX_DURATION_MINUTES = 120 // Maksimal 2 jam setelah kegiatan selesai

    val WIB_TIME_ZONE: TimeZone = TimeZone.getTimeZone("Asia/Jakarta")
    val ID_LOCALE: Locale = Locale.forLanguageTag("id-ID")

    val PRESET_DURATIONS_MINUTES: List<Int> = listOf(30, 60, 90, 120)

    private val TIME_RANGE_REGEX = Regex("""(\d{1,2})[:.](\d{2})\s*[-–]\s*(\d{1,2})[:.](\d{2})""")
    private val SINGLE_TIME_REGEX = Regex("""(\d{1,2})[:.](\d{2})""")
    private val WHITESPACE_REGEX = Regex("""\s+""")

    private val MONTH_NORMALIZE_RULES: List<Pair<Regex, String>> = listOf(
        Regex("""\boct\b""") to "okt",
        Regex("""\bmay\b""") to "mei",
        Regex("""\baug\b|\bags\b|\bagt\b""") to "agu",
        Regex("""\bdec\b""") to "des",
        Regex("""\bfebruari\b|\bpeb\b""") to "feb",
        Regex("""\bjanuari\b""") to "jan",
        Regex("""\bmaret\b""") to "mar",
        Regex("""\bapril\b""") to "apr",
        Regex("""\bjuni\b""") to "jun",
        Regex("""\bjuli\b""") to "jul",
        Regex("""\bseptember\b|\bsept\b""") to "sep",
        Regex("""\boktober\b""") to "okt",
        Regex("""\bnovember\b|\bnop\b""") to "nov",
        Regex("""\bdesember\b""") to "des"
    )

    private val shortDateFmt = ThreadLocal.withInitial {
        SimpleDateFormat("dd MMM yyyy", ID_LOCALE).apply { timeZone = WIB_TIME_ZONE }
    }
    private val fullDateFmt = ThreadLocal.withInitial {
        SimpleDateFormat("EEEE, dd MMM yyyy", ID_LOCALE).apply { timeZone = WIB_TIME_ZONE }
    }
    private val wibTimeFmt = ThreadLocal.withInitial {
        SimpleDateFormat("HH:mm 'WIB'", ID_LOCALE).apply { timeZone = WIB_TIME_ZONE }
    }
    private val parseShortDateIdFmt = ThreadLocal.withInitial {
        SimpleDateFormat("dd MMM yyyy", ID_LOCALE).apply { isLenient = true; timeZone = WIB_TIME_ZONE }
    }
    private val parseShortDateEnFmt = ThreadLocal.withInitial {
        SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).apply { isLenient = true; timeZone = WIB_TIME_ZONE }
    }
    private val normalizedDateCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun nowWibCalendar(): Calendar = Calendar.getInstance(WIB_TIME_ZONE)

    fun formatDateShort(date: Date = Date()): String =
        (shortDateFmt.get() ?: SimpleDateFormat("dd MMM yyyy", ID_LOCALE).apply { timeZone = WIB_TIME_ZONE }).format(date)

    fun formatDateFull(date: Date = Date()): String =
        (fullDateFmt.get() ?: SimpleDateFormat("EEEE, dd MMM yyyy", ID_LOCALE).apply { timeZone = WIB_TIME_ZONE }).format(date)

    fun formatCurrentWibTime(date: Date = Date()): String =
        (wibTimeFmt.get() ?: SimpleDateFormat("HH:mm 'WIB'", ID_LOCALE).apply { timeZone = WIB_TIME_ZONE }).format(date)

    fun normalizeDateStringForCompare(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        normalizedDateCache[trimmed]?.let { return it }
        var normalized = trimmed.lowercase(Locale.ROOT)
        for ((regex, replacement) in MONTH_NORMALIZE_RULES) {
            normalized = normalized.replace(regex, replacement)
        }
        normalized = normalized.replace(WHITESPACE_REGEX, " ")
        if (normalizedDateCache.size > 256) normalizedDateCache.clear()
        normalizedDateCache[trimmed] = normalized
        return normalized
    }

    fun isSameDate(dateA: String, dateB: String): Boolean {
        if (dateA.equals(dateB, ignoreCase = true)) return true
        val normA = normalizeDateStringForCompare(dateA)
        val normB = normalizeDateStringForCompare(dateB)
        if (normA == normB) return true
        if (normA.length >= 6 && normB.length >= 6 && normA.take(6) == normB.take(6) && normA.takeLast(4) == normB.takeLast(4)) {
            return true
        }
        return false
    }

    fun isAutoFillAttendanceNote(notes: String): Boolean {
        val trimmed = notes.trim()
        return trimmed.contains("Auto-Fill", ignoreCase = true) ||
            trimmed.equals("Auto Fill", ignoreCase = true) ||
            trimmed.contains("Otomatis Hadir", ignoreCase = true)
    }

    fun clampDurationMinutes(minutes: Int): Int =
        minutes.coerceIn(MIN_DURATION_MINUTES, MAX_DURATION_MINUTES)

    fun formatDurationLabel(minutes: Int): String {
        val safe = clampDurationMinutes(minutes)
        val hours = safe / 60
        val rem = safe % 60
        return when {
            hours > 0 && rem > 0 -> "$hours jam $rem menit"
            hours > 0 -> "$hours jam"
            else -> "$rem menit"
        }
    }

    fun formatCountdownLabel(totalMinutes: Int): String {
        val safe = totalMinutes.coerceAtLeast(0)
        val hours = safe / 60
        val rem = safe % 60
        return when {
            hours > 0 && rem > 0 -> "$hours jam $rem mnt"
            hours > 0 -> "$hours jam"
            rem > 0 -> "$rem mnt"
            else -> "< 1 mnt"
        }
    }

    fun formatMinutesOfDay(totalMinutes: Int): String {
        val normalized = ((totalMinutes % 1440) + 1440) % 1440
        val hour = normalized / 60
        val minute = normalized % 60
        return String.format(Locale.ROOT, "%02d:%02d", hour, minute)
    }

    fun currentMinutesOfDay(calendar: Calendar = nowWibCalendar()): Int =
        calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)

    /**
     * Menghitung selisih hari antara [selectedDateText] (format "dd MMM yyyy") dengan hari ini (WIB).
     * 0 = hari ini, < 0 = hari lalu, > 0 = hari mendatang.
     */
    fun resolveDayOffsetFromToday(
        selectedDateText: String,
        referenceDate: Date = Date()
    ): Int {
        val trimmed = selectedDateText.trim()
        if (trimmed.isEmpty()) return 0
        val todayShort = formatDateShort(referenceDate)
        if (isSameDate(trimmed, todayShort)) return 0

        val parsedDate = runCatching { parseShortDateIdFmt.get()?.parse(trimmed) }.getOrNull()
            ?: runCatching { parseShortDateEnFmt.get()?.parse(trimmed) }.getOrNull()
            ?: runCatching {
                SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).apply {
                    isLenient = true
                    timeZone = WIB_TIME_ZONE
                }.parse(trimmed)
            }.getOrNull()
        val target = parsedDate ?: return 0

        val refCal = Calendar.getInstance(WIB_TIME_ZONE).apply {
            time = referenceDate
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val targetCal = Calendar.getInstance(WIB_TIME_ZONE).apply {
            time = target
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val diffMs = targetCal.timeInMillis - refCal.timeInMillis
        return (diffMs / 86_400_000L).toInt()
    }

    fun resolveJamaahSchedule(sessionName: String): ActivityTimeRange {
        val lower = sessionName.trim().lowercase(Locale.ROOT)
        return when {
            lower.contains("subuh") -> ActivityTimeRange(3 * 60 + 45, 4 * 60 + 15)
            lower.contains("halaqah") -> ActivityTimeRange(5 * 60 + 30, 6 * 60 + 30)
            lower.contains("ro'an") || lower.contains("roan") || lower.contains("kebersihan") -> ActivityTimeRange(6 * 60 + 30, 7 * 60 + 30)
            lower.contains("dzuhur") || lower.contains("zuhur") -> ActivityTimeRange(12 * 60, 12 * 60 + 30)
            lower.contains("ashar") || lower.contains("asar") -> ActivityTimeRange(15 * 60 + 45, 16 * 60 + 15)
            lower.contains("maghrib") || lower.contains("magrib") -> ActivityTimeRange(17 * 60 + 45, 18 * 60 + 15)
            lower.contains("isya") -> ActivityTimeRange(19 * 60 + 50, 20 * 60 + 20)
            lower.contains("pengajian") || lower.contains("simaan") -> ActivityTimeRange(19 * 60 + 45, 21 * 60)
            lower.contains("kajian") -> ActivityTimeRange(20 * 60 + 30, 21 * 60 + 30)
            lower.contains("malam") || lower.contains("asrama") -> ActivityTimeRange(21 * 60, 22 * 60)
            else -> ActivityTimeRange(6 * 60, 7 * 60)
        }
    }

    fun resolveNightAttendanceSchedule(): ActivityTimeRange =
        ActivityTimeRange(21 * 60, 22 * 60)

    /**
     * Memilih indeks kegiatan terbaik untuk ditampilkan pertama kali sesuai jam WIB saat ini:
     * 1) Kegiatan yang sedang dibuka / dalam masa tenggang absen;
     * 2) Jika belum ada yang aktif, pilih kegiatan terdekat berikutnya atau kegiatan terakhir yang sudah mulai.
     */
    fun findBestInitialIndex(
        schedules: List<ActivityTimeRange>,
        settings: AttendanceWindowSettings,
        userRole: UserRole = UserRole.STUDENT_OFFICER,
        nowMinutes: Int = currentMinutesOfDay()
    ): Int {
        if (schedules.isEmpty()) return 0
        val openIdx = schedules.indexOfFirst { sched ->
            val eval = evaluate(
                activityName = "",
                schedule = sched,
                settings = settings,
                userRole = userRole,
                nowMinutes = nowMinutes,
                dayOffsetFromToday = 0
            )
            eval.phase == AttendanceWindowPhase.OPEN_IN_PROGRESS ||
                eval.phase == AttendanceWindowPhase.OPEN_GRACE_PERIOD
        }
        if (openIdx >= 0) return openIdx

        val upcomingIdx = schedules.indexOfFirst { it.startMinutes >= nowMinutes }
        if (upcomingIdx >= 0) return upcomingIdx

        return schedules.lastIndex
    }

    fun parseTimeRangeOrFallback(
        timeRangeText: String,
        fallback: ActivityTimeRange = ActivityTimeRange(8 * 60, 9 * 60)
    ): ActivityTimeRange {
        val rangeMatch = TIME_RANGE_REGEX.find(timeRangeText)
        if (rangeMatch != null) {
            val startH = rangeMatch.groupValues[1].toIntOrNull()
            val startM = rangeMatch.groupValues[2].toIntOrNull()
            val endH = rangeMatch.groupValues[3].toIntOrNull()
            val endM = rangeMatch.groupValues[4].toIntOrNull()
            if (startH != null && startM != null && endH != null && endM != null &&
                startH in 0..23 && startM in 0..59 && endH in 0..23 && endM in 0..59
            ) {
                val startTotal = startH * 60 + startM
                val rawEndTotal = endH * 60 + endM
                val endTotal = if (rawEndTotal >= startTotal) rawEndTotal else rawEndTotal + 1440
                return ActivityTimeRange(startTotal, endTotal)
            }
        }
        val singleMatch = SINGLE_TIME_REGEX.find(timeRangeText)
        if (singleMatch != null) {
            val startH = singleMatch.groupValues[1].toIntOrNull()
            val startM = singleMatch.groupValues[2].toIntOrNull()
            if (startH != null && startM != null && startH in 0..23 && startM in 0..59) {
                val startTotal = startH * 60 + startM
                return ActivityTimeRange(startTotal, startTotal + 60)
            }
        }
        return fallback
    }

    fun evaluate(
        activityName: String,
        schedule: ActivityTimeRange,
        settings: AttendanceWindowSettings,
        userRole: UserRole = UserRole.STUDENT_OFFICER,
        nowMinutes: Int = currentMinutesOfDay(),
        dayOffsetFromToday: Int = 0
    ): AttendanceWindowEvaluation {
        val durationMin = settings.clampedDurationMinutes
        val durationLabel = formatDurationLabel(durationMin)
        val scheduleLabel = schedule.formatScheduleLabel()
        val deadlineMinutes = schedule.endMinutes + durationMin
        val deadlineLabel = if (deadlineMinutes >= 1440) {
            "${formatMinutesOfDay(deadlineMinutes)} WIB (+1 hr)"
        } else {
            "${formatMinutesOfDay(deadlineMinutes)} WIB"
        }

        if (!settings.isEnabled) {
            return AttendanceWindowEvaluation(
                phase = AttendanceWindowPhase.DISABLED,
                canRecord = true,
                activityScheduleLabel = scheduleLabel,
                deadlineLabel = deadlineLabel,
                durationLabel = durationLabel,
                statusTitle = "Batas Waktu Absen Nonaktif",
                statusMessage = "Pembatasan durasi absen sedang dimatikan di Pengaturan. Jadwal $activityName: $scheduleLabel."
            )
        }

        val isAdminRole = userRole == UserRole.SUPER_ADMIN || userRole == UserRole.ADMIN
        val canOverride = settings.allowAdminOverride && isAdminRole

        if (dayOffsetFromToday < 0) {
            return if (canOverride) {
                AttendanceWindowEvaluation(
                    phase = AttendanceWindowPhase.ADMIN_OVERRIDE,
                    canRecord = true,
                    activityScheduleLabel = scheduleLabel,
                    deadlineLabel = deadlineLabel,
                    durationLabel = durationLabel,
                    statusTitle = "Mode Override Admin (Tanggal Lampau)",
                    statusMessage = "Batas absen $durationLabel telah lewat, namun akses edit Admin diaktifkan di Pengaturan."
                )
            } else {
                AttendanceWindowEvaluation(
                    phase = AttendanceWindowPhase.EXPIRED,
                    canRecord = false,
                    activityScheduleLabel = scheduleLabel,
                    deadlineLabel = deadlineLabel,
                    durationLabel = durationLabel,
                    statusTitle = "Waktu Absen Ditutup",
                    statusMessage = "Tanggal kegiatan sudah terlewat. Absensi hanya dibuka maksimal $durationLabel setelah kegiatan selesai."
                )
            }
        }

        if (dayOffsetFromToday > 0) {
            return if (canOverride) {
                AttendanceWindowEvaluation(
                    phase = AttendanceWindowPhase.ADMIN_OVERRIDE,
                    canRecord = true,
                    activityScheduleLabel = scheduleLabel,
                    deadlineLabel = deadlineLabel,
                    durationLabel = durationLabel,
                    statusTitle = "Mode Override Admin (Jadwal Mendatang)",
                    statusMessage = "Kegiatan dijadwalkan untuk tanggal mendatang ($scheduleLabel). Edit dibuka oleh Override Admin."
                )
            } else {
                AttendanceWindowEvaluation(
                    phase = AttendanceWindowPhase.NOT_STARTED,
                    canRecord = false,
                    activityScheduleLabel = scheduleLabel,
                    deadlineLabel = deadlineLabel,
                    durationLabel = durationLabel,
                    statusTitle = "Kegiatan Belum Dimulai",
                    statusMessage = "Absensi $activityName dibuka pada tanggal kegiatan mulai pukul ${formatMinutesOfDay(schedule.startMinutes)} WIB."
                )
            }
        }

        // Hari ini: periksa apakah sekarang berada pada rentang [startMinutes .. endMinutes + durationMin]
        // Menangani juga jendela yang melewati tengah malam (misal selesai 22:30 + 2 jam = 00:30)
        val effectiveNow = if (deadlineMinutes > 1440 && nowMinutes < (deadlineMinutes - 1440)) {
            nowMinutes + 1440
        } else {
            nowMinutes
        }

        return when {
            effectiveNow < schedule.startMinutes -> {
                val minsUntilStart = schedule.startMinutes - effectiveNow
                if (canOverride) {
                    AttendanceWindowEvaluation(
                        phase = AttendanceWindowPhase.ADMIN_OVERRIDE,
                        canRecord = true,
                        activityScheduleLabel = scheduleLabel,
                        deadlineLabel = deadlineLabel,
                        durationLabel = durationLabel,
                        statusTitle = "Mode Override Admin",
                        statusMessage = "Kegiatan belum dimulai (${formatMinutesOfDay(schedule.startMinutes)} WIB), edit diizinkan via Override Admin.",
                        minutesRemaining = minsUntilStart
                    )
                } else {
                    AttendanceWindowEvaluation(
                        phase = AttendanceWindowPhase.NOT_STARTED,
                        canRecord = false,
                        activityScheduleLabel = scheduleLabel,
                        deadlineLabel = deadlineLabel,
                        durationLabel = durationLabel,
                        statusTitle = "Belum Waktunya Absen",
                        statusMessage = "Dibuka pukul ${formatMinutesOfDay(schedule.startMinutes)} WIB (${formatCountdownLabel(minsUntilStart)} lagi) hingga $deadlineLabel.",
                        minutesRemaining = minsUntilStart
                    )
                }
            }

            effectiveNow <= schedule.endMinutes -> {
                val minsUntilDeadline = (deadlineMinutes - effectiveNow).coerceAtLeast(0)
                AttendanceWindowEvaluation(
                    phase = AttendanceWindowPhase.OPEN_IN_PROGRESS,
                    canRecord = true,
                    activityScheduleLabel = scheduleLabel,
                    deadlineLabel = deadlineLabel,
                    durationLabel = durationLabel,
                    statusTitle = "Absen Dibuka • Kegiatan Berlangsung",
                    statusMessage = "Batas absen hingga $deadlineLabel (maks $durationLabel setelah selesai • sisa ${formatCountdownLabel(minsUntilDeadline)}).",
                    minutesRemaining = minsUntilDeadline
                )
            }

            effectiveNow <= deadlineMinutes -> {
                val minsRemaining = (deadlineMinutes - effectiveNow).coerceAtLeast(0)
                AttendanceWindowEvaluation(
                    phase = AttendanceWindowPhase.OPEN_GRACE_PERIOD,
                    canRecord = true,
                    activityScheduleLabel = scheduleLabel,
                    deadlineLabel = deadlineLabel,
                    durationLabel = durationLabel,
                    statusTitle = "Masa Tenggang Absen • Sisa ${formatCountdownLabel(minsRemaining)}",
                    statusMessage = "Kegiatan selesai pukul ${formatMinutesOfDay(schedule.endMinutes)} WIB. Tutup otomatis pukul $deadlineLabel (batas $durationLabel).",
                    minutesRemaining = minsRemaining
                )
            }

            else -> {
                if (canOverride) {
                    AttendanceWindowEvaluation(
                        phase = AttendanceWindowPhase.ADMIN_OVERRIDE,
                        canRecord = true,
                        activityScheduleLabel = scheduleLabel,
                        deadlineLabel = deadlineLabel,
                        durationLabel = durationLabel,
                        statusTitle = "Mode Override Admin (Lewat Batas)",
                        statusMessage = "Batas absen ($deadlineLabel / maks $durationLabel) telah lewat, namun Override Admin aktif di Pengaturan."
                    )
                } else {
                    AttendanceWindowEvaluation(
                        phase = AttendanceWindowPhase.EXPIRED,
                        canRecord = false,
                        activityScheduleLabel = scheduleLabel,
                        deadlineLabel = deadlineLabel,
                        durationLabel = durationLabel,
                        statusTitle = "Waktu Absen Ditutup",
                        statusMessage = "Melewati batas maksimal $durationLabel setelah kegiatan selesai (tutup pukul $deadlineLabel). Atur durasi di Pengaturan."
                    )
                }
            }
        }
    }
}
