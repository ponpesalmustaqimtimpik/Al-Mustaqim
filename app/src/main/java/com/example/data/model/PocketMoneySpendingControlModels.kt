package com.example.data.model

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val ID_LOCALE: Locale = Locale.forLanguageTag("id-ID")
private val ISO_DATE_FMT: ThreadLocal<SimpleDateFormat> = ThreadLocal.withInitial {
    SimpleDateFormat("yyyy-MM-dd", Locale.US)
}
private val DISPLAY_DATE_FMT: ThreadLocal<SimpleDateFormat> = ThreadLocal.withInitial {
    SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
}

/**
 * 6 Kategori Utama Pengeluaran Uang Saku Santri beserta prioritas dan kontrolnya.
 *
 * Urutan Prioritas saat saldo menipis/kurang:
 * - Prioritas 1: Potongan Terjadwal Wajib (Mingguan Rp 2.000, Senin Rp 20.000, Jumat Rp 15.000)
 * - Prioritas 2: Kebutuhan Mendesak / Kesehatan & Perlengkapan Dasar / Pendidikan / Kegiatan Pondok
 * - Prioritas 3: Konsumsi & Jajan Harian (paling awal dibatasi atau ditahan saat saldo kritis)
 */
enum class PocketMoneySpendingCategory(
    val code: String,
    val label: String,
    val shortLabel: String,
    val priority: Int,
    val priorityLabel: String,
    val nature: String,
    val controlGuidance: String,
    val presetItems: List<String>,
    val subjectToDailyLimit: Boolean,
    val blockedWhenZeroOrDebt: Boolean,
    val canBypassDailyLimitWithUksNote: Boolean
) {
    KONSUMSI_JAJAN(
        code = "KONSUMSI",
        label = "Konsumsi & Jajan Harian",
        shortLabel = "Konsumsi",
        priority = 3,
        priorityLabel = "Prioritas 3 • Harian",
        nature = "Rutin harian",
        controlGuidance = "Batas belanja harian dinamis (Rp 10rb–15rb normal, Rp 5rb saat menipis) & terkunci saat saldo Rp 0 / ada tunggakan",
        presetItems = listOf(
            "Jajan / Snack Kantin",
            "Makan di Luar Jadwal Pondok",
            "Minuman / Air Mineral Galon & Botol",
            "Kebutuhan Harian Kantin"
        ),
        subjectToDailyLimit = true,
        blockedWhenZeroOrDebt = true,
        canBypassDailyLimitWithUksNote = false
    ),
    POTONGAN_TERJADWAL(
        code = "POTONGAN_RUTIN",
        label = "Potongan Terjadwal (Rutin)",
        shortLabel = "Potongan Rutin",
        priority = 1,
        priorityLabel = "Prioritas 1 • Wajib",
        nature = "Terjadwal (Otomatis / Manual)",
        controlGuidance = "Auto-deduction + manual trigger terkunci anti-ganda (Mingguan Rp 2rb, Senin Rp 20rb, Jumat Rp 15rb)",
        presetItems = listOf(
            "Potongan Mingguan Rp 2.000",
            "Potongan Senin Rp 20.000",
            "Potongan Jumat Rp 15.000"
        ),
        subjectToDailyLimit = false,
        blockedWhenZeroOrDebt = false,
        canBypassDailyLimitWithUksNote = false
    ),
    PERLENGKAPAN_PRIBADI(
        code = "PERLENGKAPAN_MANDI",
        label = "Perlengkapan Mandi & Pribadi",
        shortLabel = "Perlengkapan Mandi",
        priority = 2,
        priorityLabel = "Prioritas 2 • Pokok",
        nature = "Berkala (2–4 minggu sekali)",
        controlGuidance = "Diizinkan di koperasi / toko resmi pondok dengan notifikasi ke wali santri",
        presetItems = listOf(
            "Sabun, Sampo & Pasta Gigi",
            "Deterjen / Sabun Cuci",
            "Sandal / Perlengkapan Jahit",
            "Personal Care / Potong Rambut",
            "Laundry / Cuci"
        ),
        subjectToDailyLimit = false,
        blockedWhenZeroOrDebt = false,
        canBypassDailyLimitWithUksNote = false
    ),
    PENDIDIKAN_ATK(
        code = "PENDIDIKAN_ATK",
        label = "Pendidikan & ATK",
        shortLabel = "Pendidikan & ATK",
        priority = 2,
        priorityLabel = "Prioritas 2 • KBM",
        nature = "Berkala / menjelang KBM",
        controlGuidance = "Alokasi khusus belajar atau dengan persetujuan wali kamar / guru",
        presetItems = listOf(
            "Buku Tulis & Pulpen",
            "Kitab / Modul Tambahan",
            "Fotokopi Tugas & Papan Ujian",
            "Perlengkapan Sekolah"
        ),
        subjectToDailyLimit = false,
        blockedWhenZeroOrDebt = false,
        canBypassDailyLimitWithUksNote = false
    ),
    KESEHATAN_KEBERSIHAN(
        code = "KESEHATAN",
        label = "Kesehatan & Kebersihan",
        shortLabel = "Kesehatan",
        priority = 2,
        priorityLabel = "Prioritas 2 • Mendesak",
        nature = "Insidental / berkala",
        controlGuidance = "Prioritas tinggi; boleh melampaui batas jajan harian jika ada catatan UKS / musyrif",
        presetItems = listOf(
            "Obat Ringan / UKS",
            "Minyak Kayu Putih & Plester",
            "Vitamin & Kesehatan",
            "Tisu & Kebersihan Kamar"
        ),
        subjectToDailyLimit = false,
        blockedWhenZeroOrDebt = false,
        canBypassDailyLimitWithUksNote = true
    ),
    KEGIATAN_SOSIAL(
        code = "KEGIATAN_SOSIAL",
        label = "Kegiatan & Sosial Pondok",
        shortLabel = "Kegiatan & Sosial",
        priority = 2,
        priorityLabel = "Prioritas 2 • Pondok",
        nature = "Insidental / terjadwal",
        controlGuidance = "Tercatat jelas jenis kegiatannya agar transparan bagi wali santri",
        presetItems = listOf(
            "Kas Kelas / Kamar",
            "SPP Sekolah",
            "Biaya Lomba / Ekstrakurikuler",
            "Kegiatan Sosial Pondok"
        ),
        subjectToDailyLimit = false,
        blockedWhenZeroOrDebt = false,
        canBypassDailyLimitWithUksNote = false
    );

    companion object {
        fun fromCode(code: String?): PocketMoneySpendingCategory? {
            if (code.isNullOrBlank()) return null
            return entries.firstOrNull { it.code.equals(code, ignoreCase = true) || it.name.equals(code, ignoreCase = true) }
        }
    }
}

/**
 * Skema Potongan Rutin Terjadwal Wajib (Prioritas 1).
 * Urutan saat jadwal tumpang tindih: nominal terbesar diproses lebih dulu (Senin Rp 20rb -> Jumat Rp 15rb -> Mingguan Rp 2rb).
 */
enum class ScheduledDeductionScheme(
    val code: String,
    val label: String,
    val defaultAmount: Long,
    val scheduleDayLabel: String,
    val executionOrder: Int
) {
    SENIN_20RB(
        code = "SENIN20K",
        label = "Potongan Senin",
        defaultAmount = 20_000L,
        scheduleDayLabel = "Hari Senin (Malam Senin)",
        executionOrder = 1
    ),
    JUMAT_15RB(
        code = "JUMAT15K",
        label = "Potongan Jumat",
        defaultAmount = 15_000L,
        scheduleDayLabel = "Hari Jumat (Malam Jumat)",
        executionOrder = 2
    ),
    MINGGUAN_2RB(
        code = "MINGGUAN2K",
        label = "Potongan Mingguan",
        defaultAmount = 2_000L,
        scheduleDayLabel = "Mingguan (Ahad / Malam Senin)",
        executionOrder = 3
    );

    fun resolveCycleKey(now: Calendar = Calendar.getInstance()): String {
        val fmt = ISO_DATE_FMT.get() ?: SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = now.clone() as Calendar
        val targetDay = when (this) {
            SENIN_20RB -> Calendar.MONDAY
            JUMAT_15RB -> Calendar.FRIDAY
            MINGGUAN_2RB -> Calendar.SUNDAY
        }
        val diff = (cal.get(Calendar.DAY_OF_WEEK) - targetDay + 7) % 7
        cal.add(Calendar.DAY_OF_YEAR, -diff)
        val prefix = when (this) {
            SENIN_20RB -> "SCH-SENIN"
            JUMAT_15RB -> "SCH-JUMAT"
            MINGGUAN_2RB -> "MMS"
        }
        return "$prefix-${fmt.format(cal.time)}"
    }
}

/**
 * 3 Pilihan Kebijakan Penanganan Saat Saldo Kurang Ketika Jadwal Potong Tiba.
 */
enum class ShortageHandlingPolicy(
    val modeCode: String,
    val label: String,
    val shortLabel: String,
    val description: String,
    val isRecommended: Boolean = false
) {
    PENDING_DEDUCTION(
        modeCode = "A",
        label = "Mode A — Antrean Tagihan (Pending Deduction)",
        shortLabel = "Antrean Tagihan (Mode A)",
        description = "Saldo tersedia tidak dipaksa minus; potongan dicatat sebagai Tunggakan Tertunda (PENDING) dan otomatis lunas saat top-up masuk & terverifikasi.",
        isRecommended = true
    ),
    PARTIAL_SWEEP(
        modeCode = "B",
        label = "Mode B — Potong Parsial (Partial Sweep)",
        shortLabel = "Potong Parsial (Mode B)",
        description = "Saldo yang tersedia langsung diambil sebagian (saldo jadi Rp 0), sedangkan sisa kekurangannya dicatat sebagai tagihan tertunda terhubung yang lunas otomatis saat top-up berikutnya."
    ),
    CONTROLLED_OVERDRAFT(
        modeCode = "C",
        label = "Mode C — Saldo Minus Terbatas (Controlled Overdraft)",
        shortLabel = "Minus Terbatas (Mode C)",
        description = "Saldo boleh minus/hutang sampai batas ketat (mis. maks -Rp 20.000) dan otomatis tertutup saat top-up masuk; kelebihan di atas batas otomatis masuk antrean tertunda."
    )
}

/**
 * Konfigurasi Pengaturan Kontrol Pengeluaran & Spending Guardrails Uang Saku Santri.
 */
data class PocketMoneyControlPolicyConfig(
    val shortagePolicy: ShortageHandlingPolicy = ShortageHandlingPolicy.PENDING_DEDUCTION,
    val normalDailyLimit: Long = 15_000L,
    val mediumBalanceDailyLimit: Long = 10_000L,
    val lowBalanceDailyLimit: Long = 5_000L,
    val normalBalanceThreshold: Long = 50_000L,
    val safetyBufferAmount: Long = 25_000L,
    val maxControlledOverdraft: Long = 20_000L,
    val blockFreeSpendingOnZeroOrDebt: Boolean = true,
    val weeklyDeductionAmount: Long = 2_000L,
    val mondayDeductionAmount: Long = 20_000L,
    val fridayDeductionAmount: Long = 15_000L,
    val weeklySpendingLimit: Long = DEFAULT_WEEKLY_SPENDING_LIMIT,
    val isCustomGuardianWeeklyLimit: Boolean = false,
    val limitSetByRole: String = "",
    val limitSetByName: String = "",
    val limitUpdatedAt: String = ""
) {
    fun amountForScheme(scheme: ScheduledDeductionScheme): Long = when (scheme) {
        ScheduledDeductionScheme.MINGGUAN_2RB -> weeklyDeductionAmount
        ScheduledDeductionScheme.SENIN_20RB -> mondayDeductionAmount
        ScheduledDeductionScheme.JUMAT_15RB -> fridayDeductionAmount
    }

    fun isUsingCustomGuardianWeeklyLimit(): Boolean =
        isCustomGuardianWeeklyLimit || weeklySpendingLimit != DEFAULT_WEEKLY_SPENDING_LIMIT

    fun resolvedSetterRoleLabel(): String = normalizeSetterRoleLabel(
        rawRole = limitSetByRole,
        isCustomGuardian = isUsingCustomGuardianWeeklyLimit()
    )

    fun hasExplicitLimitSetter(): Boolean =
        limitSetByRole.isNotBlank() || isUsingCustomGuardianWeeklyLimit()

    fun resolvedSetterDisplayLine(): String {
        val roleLabel = resolvedSetterRoleLabel()
        if (roleLabel == ROLE_LABEL_DEFAULT) {
            return STANDARD_WEEKLY_LIMIT_STATUS_LABEL
        }
        val cleanName = limitSetByName.trim()
        val cleanTime = limitUpdatedAt.trim()
        return buildString {
            append("Ditetapkan ")
            append(roleLabel)
            if (cleanName.isNotBlank()) {
                append(" (")
                append(cleanName)
                append(")")
            }
            if (cleanTime.isNotBlank()) {
                append(" • ")
                append(cleanTime)
            }
        }
    }

    fun resolvedWeeklyLimitStatusLabel(): String {
        val roleLabel = resolvedSetterRoleLabel()
        return when {
            roleLabel == ROLE_LABEL_GUARDIAN -> CUSTOM_GUARDIAN_WEEKLY_LIMIT_STATUS_LABEL
            roleLabel != ROLE_LABEL_DEFAULT -> "Ditetapkan oleh $roleLabel"
            isUsingCustomGuardianWeeklyLimit() -> CUSTOM_GUARDIAN_WEEKLY_LIMIT_STATUS_LABEL
            else -> STANDARD_WEEKLY_LIMIT_STATUS_LABEL
        }
    }

    companion object {
        const val DEFAULT_WEEKLY_SPENDING_LIMIT: Long = 35_000L
        const val STANDARD_WEEKLY_LIMIT_STATUS_LABEL: String = "Standar Pondok (Rp 35.000/minggu)"
        const val CUSTOM_GUARDIAN_WEEKLY_LIMIT_STATUS_LABEL: String = "Pembatasan Khusus Permintaan Wali"
        const val ROLE_LABEL_GUARDIAN: String = "Wali Santri"
        const val ROLE_LABEL_PENGURUS: String = "Pengurus"
        const val ROLE_LABEL_TREASURER: String = "Bendahara"
        const val ROLE_LABEL_SUPER_ADMIN: String = "Super Admin"
        const val ROLE_LABEL_ADMIN: String = "Admin Pesantren"
        const val ROLE_LABEL_DEFAULT: String = "Standar Pesantren"
        val WEEKLY_LIMIT_PRESETS: List<Long> = listOf(25_000L, 30_000L, 35_000L)

        fun normalizeSetterRoleLabel(
            rawRole: String? = null,
            roleEnum: UserRole? = null,
            isCustomGuardian: Boolean = false
        ): String {
            if (roleEnum != null) {
                return when (roleEnum) {
                    UserRole.GUARDIAN -> ROLE_LABEL_GUARDIAN
                    UserRole.STUDENT_OFFICER -> ROLE_LABEL_PENGURUS
                    UserRole.TREASURER -> ROLE_LABEL_TREASURER
                    UserRole.SUPER_ADMIN -> ROLE_LABEL_SUPER_ADMIN
                    UserRole.ADMIN -> ROLE_LABEL_ADMIN
                    UserRole.DIRECTOR -> "Pengasuh"
                    else -> if (isCustomGuardian) ROLE_LABEL_GUARDIAN else ROLE_LABEL_DEFAULT
                }
            }
            val normalized = rawRole?.trim().orEmpty().lowercase(Locale.ROOT)
            return when {
                normalized.isBlank() -> if (isCustomGuardian) ROLE_LABEL_GUARDIAN else ROLE_LABEL_DEFAULT
                normalized.contains("wali") || normalized == "guardian" -> ROLE_LABEL_GUARDIAN
                normalized.contains("pengurus") || normalized == "student_officer" -> ROLE_LABEL_PENGURUS
                normalized.contains("bendahara") || normalized == "treasurer" -> ROLE_LABEL_TREASURER
                normalized.contains("super") || normalized == "super_admin" -> ROLE_LABEL_SUPER_ADMIN
                normalized.contains("admin") -> ROLE_LABEL_ADMIN
                normalized.contains("pengasuh") || normalized == "director" -> "Pengasuh"
                normalized.contains("standar") -> ROLE_LABEL_DEFAULT
                else -> rawRole?.trim().orEmpty()
            }
        }
    }
}

enum class GuardrailStatusLevel(val label: String) {
    SAFE("Aman"),
    SAFETY_BUFFER("Ambang Aman"),
    LOCKED_CRITICAL("Terkunci / Kritis")
}

/**
 * Hasil evaluasi Spending Guardrail untuk transaksi pengeluaran uang saku santri.
 */
data class SpendingGuardrailEvaluation(
    val isAllowed: Boolean,
    val statusLevel: GuardrailStatusLevel,
    val effectiveDailyLimit: Long,
    val spentTodayFree: Long,
    val remainingDailyLimit: Long,
    val currentBalance: Long,
    val pendingDebt: Long,
    val mandatorySafetyBuffer: Long,
    val freeSpendableBalance: Long,
    val blockReason: String? = null,
    val warningMessage: String? = null,
    val isUksOverrideApplied: Boolean = false
)

/**
 * Hasil eksekusi potongan rutin terjadwal dengan kebijakan Mode A / B / C & anti-ganda.
 */
data class ScheduledDeductionExecutionResult(
    val scheme: ScheduledDeductionScheme,
    val cycleKey: String,
    val policyUsed: ShortageHandlingPolicy,
    val deductedNow: Long,
    val queuedPendingDebt: Long,
    val skippedAsDuplicate: Boolean = false,
    val createdTransactions: List<PocketMoneyTransaction> = emptyList(),
    val summaryMessage: String
)

/**
 * Klasifikasi otomatis transaksi pengeluaran ke salah satu dari 6 kategori resmi.
 */
fun classifySpendingCategory(
    purpose: String,
    referenceNo: String = "",
    notes: String = ""
): PocketMoneySpendingCategory {
    val combined = "$purpose $referenceNo $notes".lowercase()

    // Prioritas 1: Potongan Terjadwal Wajib
    if (
        combined.contains("[potongan rutin]") ||
        combined.contains("potongan terjadwal") ||
        combined.contains("potongan mingguan") ||
        combined.contains("potong otomatis mingguan") ||
        combined.contains("potong saldo mingguan") ||
        combined.contains("auto2rb/") ||
        combined.contains("sch-senin") ||
        combined.contains("sch-jumat") ||
        combined.contains("jatah malam") ||
        combined.contains("potongan senin") ||
        combined.contains("potongan jumat") ||
        combined.contains("pengambilan serentak") ||
        combined.contains("potong rutin")
    ) {
        return PocketMoneySpendingCategory.POTONGAN_TERJADWAL
    }

    // Prioritas 2: Kesehatan & Kebersihan
    if (
        combined.contains("[kesehatan]") ||
        combined.contains("kesehatan") ||
        combined.contains("obat") ||
        combined.contains("uks") ||
        combined.contains("berobat") ||
        combined.contains("klinik") ||
        combined.contains("vitamin") ||
        combined.contains("plester") ||
        combined.contains("kayu putih") ||
        combined.contains("tisu") ||
        combined.contains("kebersihan")
    ) {
        return PocketMoneySpendingCategory.KESEHATAN_KEBERSIHAN
    }

    // Prioritas 2: Pendidikan & ATK
    if (
        combined.contains("[pendidikan & atk]") ||
        combined.contains("pendidikan") ||
        combined.contains("atk") ||
        combined.contains("kitab") ||
        combined.contains("buku") ||
        combined.contains("pulpen") ||
        combined.contains("fotokopi") ||
        combined.contains("papan ujian") ||
        combined.contains("modul") ||
        combined.contains("sekolah")
    ) {
        return PocketMoneySpendingCategory.PENDIDIKAN_ATK
    }

    // Prioritas 2: Perlengkapan Mandi & Pribadi
    if (
        combined.contains("[perlengkapan mandi]") ||
        combined.contains("perlengkapan mandi") ||
        combined.contains("sabun") ||
        combined.contains("sampo") ||
        combined.contains("pasta gigi") ||
        combined.contains("deterjen") ||
        combined.contains("sandal") ||
        combined.contains("jahit") ||
        combined.contains("personal care") ||
        combined.contains("potong rambut") ||
        combined.contains("laundry") ||
        combined.contains("cuci")
    ) {
        return PocketMoneySpendingCategory.PERLENGKAPAN_PRIBADI
    }

    // Prioritas 2: Kegiatan & Sosial Pondok
    if (
        combined.contains("[kegiatan & sosial]") ||
        combined.contains("kegiatan") ||
        combined.contains("sosial") ||
        combined.contains("kas kelas") ||
        combined.contains("kas kamar") ||
        combined.contains("infak") ||
        combined.contains("infaq") ||
        combined.contains("sedekah") ||
        combined.contains("lomba") ||
        combined.contains("ekstrakurikuler") ||
        combined.contains("ekskul")
    ) {
        return PocketMoneySpendingCategory.KEGIATAN_SOSIAL
    }

    // Default Prioritas 3: Konsumsi & Jajan Harian
    return PocketMoneySpendingCategory.KONSUMSI_JAJAN
}

fun PocketMoneyTransaction.spendingCategory(): PocketMoneySpendingCategory =
    classifySpendingCategory(categoryPurpose, referenceNo, notes)

/**
 * Menghitung total pengeluaran kategori Konsumsi & Jajan Harian santri pada hari ini.
 */
fun computeTodayFreeSpending(
    studentId: String,
    transactions: List<PocketMoneyTransaction>,
    now: Date = Date()
): Long {
    val todayPrefix = (DISPLAY_DATE_FMT.get() ?: SimpleDateFormat("dd MMM yyyy", Locale.getDefault())).format(now)
    val todayIso = (ISO_DATE_FMT.get() ?: SimpleDateFormat("yyyy-MM-dd", Locale.US)).format(now)
    var sum = 0L
    for (tx in transactions) {
        if (tx.studentId == studentId &&
            tx.type == PocketMoneyType.OUT &&
            !tx.isArchivedDepleted &&
            tx.amount > 0L &&
            (tx.date.startsWith(todayPrefix, ignoreCase = true) || tx.date.startsWith(todayIso)) &&
            tx.spendingCategory() == PocketMoneySpendingCategory.KONSUMSI_JAJAN
        ) {
            sum += tx.amount
        }
    }
    return sum
}

/**
 * Menghitung total pengeluaran kategori Konsumsi & Jajan Harian hari ini untuk seluruh santri
 * dalam satu iterasi O(M) agar daftar kartu santri di UI langsung melakukan lookup O(1).
 */
fun computeTodayFreeSpendingByStudent(
    transactions: List<PocketMoneyTransaction>,
    now: Date = Date()
): Map<String, Long> {
    if (transactions.isEmpty()) return emptyMap()
    val todayPrefix = (DISPLAY_DATE_FMT.get() ?: SimpleDateFormat("dd MMM yyyy", Locale.getDefault())).format(now)
    val todayIso = (ISO_DATE_FMT.get() ?: SimpleDateFormat("yyyy-MM-dd", Locale.US)).format(now)
    val result = HashMap<String, Long>()
    for (tx in transactions) {
        if (tx.type == PocketMoneyType.OUT &&
            !tx.isArchivedDepleted &&
            tx.amount > 0L &&
            (tx.date.startsWith(todayPrefix, ignoreCase = true) || tx.date.startsWith(todayIso)) &&
            tx.spendingCategory() == PocketMoneySpendingCategory.KONSUMSI_JAJAN
        ) {
            result[tx.studentId] = (result[tx.studentId] ?: 0L) + tx.amount
        }
    }
    return result
}

private fun currentWeekDatePrefixes(now: Date = Date()): Set<String> {
    val cal = Calendar.getInstance().apply {
        time = now
        firstDayOfWeek = Calendar.MONDAY
        val dayOfWeek = get(Calendar.DAY_OF_WEEK)
        val diffFromMonday = (dayOfWeek - Calendar.MONDAY + 7) % 7
        add(Calendar.DAY_OF_YEAR, -diffFromMonday)
    }
    val displayFmt = DISPLAY_DATE_FMT.get() ?: SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
    val displayIdFmt = SimpleDateFormat("dd MMM yyyy", ID_LOCALE)
    val isoFmt = ISO_DATE_FMT.get() ?: SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val prefixes = HashSet<String>(21)
    repeat(7) {
        val d = cal.time
        prefixes.add(displayFmt.format(d).lowercase(Locale.ROOT))
        prefixes.add(displayIdFmt.format(d).lowercase(Locale.ROOT))
        prefixes.add(isoFmt.format(d).lowercase(Locale.ROOT))
        cal.add(Calendar.DAY_OF_YEAR, 1)
    }
    return prefixes
}

private fun isDateInPrefixes(dateText: String, prefixes: Set<String>): Boolean {
    if (dateText.isBlank()) return false
    val lower = dateText.trim().lowercase(Locale.ROOT)
    return prefixes.any { prefix -> lower.startsWith(prefix) }
}

/**
 * Menghitung total pengeluaran uang saku santri selama minggu berjalan (Senin s.d. Ahad).
 */
fun computeThisWeekOutgoingSpending(
    studentId: String,
    transactions: List<PocketMoneyTransaction>,
    now: Date = Date()
): Long {
    if (transactions.isEmpty()) return 0L
    val weekPrefixes = currentWeekDatePrefixes(now)
    var sum = 0L
    for (tx in transactions) {
        if (tx.studentId == studentId &&
            tx.type == PocketMoneyType.OUT &&
            !tx.isArchivedDepleted &&
            tx.amount > 0L &&
            isDateInPrefixes(tx.date, weekPrefixes)
        ) {
            sum += tx.amount
        }
    }
    return sum
}

/**
 * Menghitung total pengeluaran uang saku minggu berjalan (Senin s.d. Ahad) untuk seluruh santri
 * dalam satu iterasi O(M) agar daftar kartu dompet santri melakukan lookup O(1).
 */
fun computeThisWeekOutgoingSpendingByStudent(
    transactions: List<PocketMoneyTransaction>,
    now: Date = Date()
): Map<String, Long> {
    if (transactions.isEmpty()) return emptyMap()
    val weekPrefixes = currentWeekDatePrefixes(now)
    val result = HashMap<String, Long>()
    for (tx in transactions) {
        if (tx.type == PocketMoneyType.OUT &&
            !tx.isArchivedDepleted &&
            tx.amount > 0L &&
            isDateInPrefixes(tx.date, weekPrefixes)
        ) {
            result[tx.studentId] = (result[tx.studentId] ?: 0L) + tx.amount
        }
    }
    return result
}

/**
 * Menghitung batas belanja harian dinamis berdasarkan posisi saldo santri saat ini.
 */
fun computeDynamicDailyLimit(
    currentBalance: Long,
    config: PocketMoneyControlPolicyConfig,
    customCardDailyLimit: Long? = null
): Long {
    val baseNormal = customCardDailyLimit?.takeIf { it > 0L }?.let { minOf(it, config.normalDailyLimit) }
        ?: config.normalDailyLimit
    return when {
        currentBalance <= config.safetyBufferAmount -> minOf(baseNormal, config.lowBalanceDailyLimit)
        currentBalance <= config.normalBalanceThreshold -> minOf(baseNormal, config.mediumBalanceDailyLimit)
        else -> baseNormal
    }.coerceAtLeast(0L)
}

/**
 * Mengevaluasi Spending Guardrail lengkap sebelum transaksi pengeluaran diproses:
 * 1. Memisahkan pos potongan wajib (safety buffer) dari saldo bebas jajan.
 * 2. Menerapkan batas belanja harian dinamis (normal >50rb -> 15rb/hr; menipis <=25rb -> 5rb/hr).
 * 3. Mengunci belanja jajan harian saat saldo Rp 0 atau masih memiliki tunggakan potongan terjadwal.
 * 4. Mengizinkan kategori Kesehatan & Kebersihan melampaui batas harian jika disertai catatan UKS/musyrif.
 */
fun evaluatePocketMoneySpendingGuardrail(
    currentBalance: Long,
    pendingDebt: Long,
    spentTodayFree: Long,
    requestedAmount: Long,
    category: PocketMoneySpendingCategory,
    hasUksOrMusyrifApprovalNote: Boolean = false,
    config: PocketMoneyControlPolicyConfig = PocketMoneyControlPolicyConfig(),
    customCardDailyLimit: Long? = null
): SpendingGuardrailEvaluation {
    val safeBalance = currentBalance.coerceAtLeast(0L)
    val safeDebt = pendingDebt.coerceAtLeast(0L)
    val effectiveDaily = computeDynamicDailyLimit(safeBalance, config, customCardDailyLimit)
    val remainingDaily = (effectiveDaily - spentTodayFree).coerceAtLeast(0L)
    val freeSpendable = (safeBalance - config.safetyBufferAmount).coerceAtLeast(0L)

    val statusLevel = when {
        safeBalance <= 0L || safeDebt > 0L -> GuardrailStatusLevel.LOCKED_CRITICAL
        safeBalance <= config.safetyBufferAmount -> GuardrailStatusLevel.SAFETY_BUFFER
        else -> GuardrailStatusLevel.SAFE
    }

    // Prioritas 1 — Potongan Terjadwal Wajib: selalu diproses sesuai kebijakan Mode A / B / C
    if (category == PocketMoneySpendingCategory.POTONGAN_TERJADWAL) {
        val warning = if (safeBalance < requestedAmount) {
            "Saldo kurang untuk potongan rutin; akan diproses sesuai ${config.shortagePolicy.shortLabel}."
        } else null
        return SpendingGuardrailEvaluation(
            isAllowed = true,
            statusLevel = statusLevel,
            effectiveDailyLimit = effectiveDaily,
            spentTodayFree = spentTodayFree,
            remainingDailyLimit = remainingDaily,
            currentBalance = safeBalance,
            pendingDebt = safeDebt,
            mandatorySafetyBuffer = config.safetyBufferAmount,
            freeSpendableBalance = freeSpendable,
            warningMessage = warning
        )
    }

    // Prioritas 2 — Kesehatan & Kebersihan: boleh melampaui batas harian jika ada catatan UKS/musyrif
    if (category == PocketMoneySpendingCategory.KESEHATAN_KEBERSIHAN) {
        val exceedsDaily = spentTodayFree + requestedAmount > effectiveDaily
        if (exceedsDaily && hasUksOrMusyrifApprovalNote) {
            return SpendingGuardrailEvaluation(
                isAllowed = true,
                statusLevel = statusLevel,
                effectiveDailyLimit = effectiveDaily,
                spentTodayFree = spentTodayFree,
                remainingDailyLimit = remainingDaily,
                currentBalance = safeBalance,
                pendingDebt = safeDebt,
                mandatorySafetyBuffer = config.safetyBufferAmount,
                freeSpendableBalance = freeSpendable,
                warningMessage = "Prioritas Kesehatan (Catatan UKS/Musyrif): diizinkan melampaui batas jajan harian.",
                isUksOverrideApplied = true
            )
        }
        val warning = if (safeBalance < requestedAmount) {
            "Saldo kurang untuk kebutuhan kesehatan mendesak; selisih dicatat transparan sebagai tunggakan."
        } else null
        return SpendingGuardrailEvaluation(
            isAllowed = true,
            statusLevel = statusLevel,
            effectiveDailyLimit = effectiveDaily,
            spentTodayFree = spentTodayFree,
            remainingDailyLimit = remainingDaily,
            currentBalance = safeBalance,
            pendingDebt = safeDebt,
            mandatorySafetyBuffer = config.safetyBufferAmount,
            freeSpendableBalance = freeSpendable,
            warningMessage = warning
        )
    }

    // Prioritas 3 — Konsumsi & Jajan Harian: paling ketat dikontrol
    if (category == PocketMoneySpendingCategory.KONSUMSI_JAJAN) {
        if (config.blockFreeSpendingOnZeroOrDebt && (safeBalance <= 0L || safeDebt > 0L)) {
            val reason = if (safeDebt > 0L) {
                "Belanja jajan terkunci: masih ada tunggakan potongan terjadwal sebesar Rp %,d. Menunggu top-up terverifikasi.".format(ID_LOCALE, safeDebt)
            } else {
                "Belanja jajan terkunci: saldo uang saku Rp 0. Menunggu top-up terverifikasi."
            }
            return SpendingGuardrailEvaluation(
                isAllowed = false,
                statusLevel = GuardrailStatusLevel.LOCKED_CRITICAL,
                effectiveDailyLimit = effectiveDaily,
                spentTodayFree = spentTodayFree,
                remainingDailyLimit = remainingDaily,
                currentBalance = safeBalance,
                pendingDebt = safeDebt,
                mandatorySafetyBuffer = config.safetyBufferAmount,
                freeSpendableBalance = freeSpendable,
                blockReason = reason
            )
        }

        if (requestedAmount > remainingDaily) {
            val tierDesc = if (safeBalance <= config.safetyBufferAmount) "saldo menipis" else "normal"
            val reason = "Melebihi batas jajan harian dinamis ($tierDesc: Rp %,d/hari, sisa hari ini Rp %,d)."
                .format(ID_LOCALE, effectiveDaily, remainingDaily)
            return SpendingGuardrailEvaluation(
                isAllowed = false,
                statusLevel = statusLevel,
                effectiveDailyLimit = effectiveDaily,
                spentTodayFree = spentTodayFree,
                remainingDailyLimit = remainingDaily,
                currentBalance = safeBalance,
                pendingDebt = safeDebt,
                mandatorySafetyBuffer = config.safetyBufferAmount,
                freeSpendableBalance = freeSpendable,
                blockReason = reason
            )
        }

        if (requestedAmount > safeBalance) {
            return SpendingGuardrailEvaluation(
                isAllowed = false,
                statusLevel = statusLevel,
                effectiveDailyLimit = effectiveDaily,
                spentTodayFree = spentTodayFree,
                remainingDailyLimit = remainingDaily,
                currentBalance = safeBalance,
                pendingDebt = safeDebt,
                mandatorySafetyBuffer = config.safetyBufferAmount,
                freeSpendableBalance = freeSpendable,
                blockReason = "Saldo tidak mencukupi untuk jajan harian (Saldo: Rp %,d).".format(ID_LOCALE, safeBalance)
            )
        }

        val postBal = safeBalance - requestedAmount
        val bufferWarning = if (postBal < config.safetyBufferAmount) {
            "Peringatan Ambang Aman: sisa saldo (Rp %,d) di bawah Safety Buffer (Rp %,d) untuk potongan rutin Senin/Jumat/Mingguan."
                .format(ID_LOCALE, postBal, config.safetyBufferAmount)
        } else null

        return SpendingGuardrailEvaluation(
            isAllowed = true,
            statusLevel = statusLevel,
            effectiveDailyLimit = effectiveDaily,
            spentTodayFree = spentTodayFree,
            remainingDailyLimit = remainingDaily,
            currentBalance = safeBalance,
            pendingDebt = safeDebt,
            mandatorySafetyBuffer = config.safetyBufferAmount,
            freeSpendableBalance = freeSpendable,
            warningMessage = bufferWarning
        )
    }

    // Prioritas 2 lainnya (Perlengkapan Mandi & Pribadi, Pendidikan & ATK, Kegiatan & Sosial)
    val postBal = safeBalance - requestedAmount
    val warning = when {
        safeDebt > 0L -> "Catatan: santri masih memiliki tunggakan potongan rutin Rp %,d.".format(ID_LOCALE, safeDebt)
        postBal < 0L -> "Saldo tidak mencukupi; kekurangan akan dicatat transparan sebagai tunggakan."
        postBal < config.safetyBufferAmount -> "Sisa saldo di bawah Safety Buffer (Rp %,d) untuk potongan rutin.".format(ID_LOCALE, config.safetyBufferAmount)
        else -> null
    }
    return SpendingGuardrailEvaluation(
        isAllowed = true,
        statusLevel = statusLevel,
        effectiveDailyLimit = effectiveDaily,
        spentTodayFree = spentTodayFree,
        remainingDailyLimit = remainingDaily,
        currentBalance = safeBalance,
        pendingDebt = safeDebt,
        mandatorySafetyBuffer = config.safetyBufferAmount,
        freeSpendableBalance = freeSpendable,
        warningMessage = warning
    )
}

/**
 * Rekapitulasi total pengeluaran aktif santri per 6 kategori resmi agar mudah dibaca wali & bendahara.
 */
fun calculateSpendingCategoryBreakdown(
    transactions: List<PocketMoneyTransaction>
): Map<PocketMoneySpendingCategory, Long> {
    val activeOut = transactions
        .filterActivePocketMoneyCycle()
        .filter { it.type == PocketMoneyType.OUT }
    return PocketMoneySpendingCategory.entries.associateWith { cat ->
        activeOut
            .filter { it.spendingCategory() == cat }
            .sumOf { if (it.amount > 0L) it.amount else it.debtAmount }
    }
}
