package com.example.data.model

val OFFICIAL_ACADEMIC_CLASSES = listOf(
    "Kelas 1 Ula",
    "Kelas 2 Wustho",
    "Kelas 3 'Ulya",
    "Kelas 4 Al-Jami'ah"
)

// MADIN (MADRASAH DINIYAH) MODELS
data class MadinClass(
    val id: String,
    val name: String, // "Kelas 1 Ula", "Kelas 2 Wustho", "Kelas 3 'Ulya", "Kelas 4 Al-Jami'ah"
    val room: String,
    val totalStudents: Int = 25
)

data class DailyLesson(
    val id: String,
    val academicClass: String, // "Kelas 1 Ula", "Kelas 2 Wustho", "Kelas 3 'Ulya", "Kelas 4 Al-Jami'ah"
    val subjectTitle: String,
    val category: String,
    val teacherName: String,
    val timeSlot: String,
    val room: String = "Ruang Kelas"
)

data class MadinSession(
    val id: String,
    val sessionName: String, // "Waktu 1: Subuh (Shabah)", "Waktu 2: Ashar (Sore)", "Waktu 3: Bakda Maghrib", "Waktu 4: Isya' (Lail)"
    val timeRange: String, // "04:30 - 05:30 WIB", "16:00 - 17:00 WIB", "18:00 - 19:00 WIB", "20:00 - 21:30 WIB"
    val kitabTitle: String,
    val teacherName: String,
    val category: String = "Fiqih & Nahwu"
)

data class MadinDailyScheduleItem(
    val dayName: String, // "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Ahad"
    val session1Kitab: String, // Waktu 1: Subuh (05:30 - 06:30 WIB)
    val session2Kitab: String, // Waktu 2: asar (16:00 - 17:00 WIB)
    val session3Kitab: String = "Sorogan Al-Qur'an", // Waktu 3: Bakda Maghrib (18:00 - 19:00 WIB)
    val session4Kitab: String  // Waktu 4: Isya' (20:00 - 21:30 WIB)
)

data class MadinAttendanceRecord(
    val id: String,
    val studentId: String,
    val studentName: String,
    val className: String,
    val sessionId: String,
    val sessionName: String,
    val timeRange: String,
    val kitabTitle: String,
    val teacherName: String,
    val status: AttendanceStatus = AttendanceStatus.HADIR,
    val date: String,
    val notes: String = ""
)

// POCKET MONEY (UANG SAKU SANTRI) MODELS
enum class PocketMoneyType(val label: String, val code: String) {
    IN("Uang Masuk", "IN"),
    OUT("Uang Keluar", "OUT")
}

enum class PocketMoneyTransactionStatus(val label: String) {
    COMPLETED("Selesai"),
    PENDING_REPAYMENT("Menunggu Pelunasan"),
    REPAID("Hutang Lunas")
}

data class PocketMoneyTransaction(
    val id: String,
    val studentId: String,
    val studentName: String,
    val type: PocketMoneyType,
    val amount: Long,
    val categoryPurpose: String, // e.g. "Top Up DANA Wali", "Jajan Kantin", "Laundry Asrama", "Pembelian Kitab & Alat Tulis", "Berobat", "Pengambilan Tunai"
    val date: String,
    val referenceNo: String,
    val recordedBy: String,
    val notes: String = "",
    val cycleNumber: Int = 1,
    val isArchivedDepleted: Boolean = false,
    val status: String = STATUS_COMPLETED,
    val debtAmount: Long = 0L,
    val repaidAmount: Long = 0L,
    val repaidAt: String = ""
) {
    val remainingDebt: Long
        get() = (debtAmount - repaidAmount).coerceAtLeast(0L)

    companion object {
        const val STATUS_COMPLETED = "COMPLETED"
        const val STATUS_PENDING_REPAYMENT = "PENDING_REPAYMENT"
        const val STATUS_REPAID = "REPAID"
    }
}

data class PocketMoneyWallet(
    val studentId: String,
    val studentName: String,
    val totalIn: Long,
    val totalOut: Long,
    val cycleNumber: Int = 1,
    val archivedTransactionsCount: Int = 0
) {
    val currentBalance: Long get() = (totalIn - totalOut).coerceAtLeast(0L)
}

/**
 * Ketentuan Pesantren:
 * Jika uang saku santri sudah habis (saldo <= 0) kemudian Wali Santri melakukan Top Up uang saku lagi,
 * maka histori transaksi baru TIDAK digabung dengan histori lama yang sudah habis.
 *
 * Fungsi ini mengembalikan hanya transaksi pada periode/siklus uang saku yang sedang aktif saat ini.
 */
private val pocketMoneySortFormatters: ThreadLocal<List<java.text.SimpleDateFormat>> = ThreadLocal.withInitial {
    val locale = java.util.Locale.getDefault()
    listOf(
        "dd MMM yyyy, HH:mm 'WIB'",
        "dd MMM yyyy, HH:mm",
        "yyyy-MM-dd",
        "dd MMM yyyy"
    ).map { pattern -> java.text.SimpleDateFormat(pattern, locale) }
}

fun extractPocketMoneySortKey(tx: PocketMoneyTransaction): Long {
    if (tx.id.startsWith("pmt_init_")) return 0L
    val idParts = tx.id.split("_")
    if (idParts.size >= 2) {
        val millis = idParts[1].toLongOrNull()
        if (millis != null && millis > 1_000_000_000_000L) return millis
    }
    val refParts = tx.referenceNo.split("/")
    for (part in refParts) {
        val millis = part.toLongOrNull()
        if (millis != null && millis > 1_000_000_000_000L) return millis
    }
    val formatters = pocketMoneySortFormatters.get().orEmpty()
    for (formatter in formatters) {
        val parsed = runCatching {
            formatter.parse(tx.date)?.time
        }.getOrNull()
        if (parsed != null) return parsed
    }
    return 1L
}

fun List<PocketMoneyTransaction>.filterActivePocketMoneyCycle(): List<PocketMoneyTransaction> {
    if (isEmpty()) return emptyList()
    val activeIds = mutableSetOf<String>()
    val byStudent = this.groupBy { it.studentId }

    for ((_, studentTxsNewestFirst) in byStudent) {
        val chronological = studentTxsNewestFirst
            .asReversed()
            .sortedWith(
                compareBy<PocketMoneyTransaction> { it.cycleNumber }
                    .thenBy { extractPocketMoneySortKey(it) }
            )
        val currentCycleTxs = mutableListOf<PocketMoneyTransaction>()
        var runningBalance = 0L
        var hasTransactionsInCycle = false

        for (tx in chronological) {
            if (tx.isArchivedDepleted) {
                continue
            }
            if (tx.type == PocketMoneyType.IN && hasTransactionsInCycle && runningBalance == 0L) {
                // Saldo periode sebelumnya sudah habis tepat Rp 0 (tanpa hutang tertunggak), dan ada Top Up baru -> pisahkan histori lama!
                currentCycleTxs.clear()
                runningBalance = tx.amount
                currentCycleTxs.add(tx)
            } else {
                runningBalance = if (tx.type == PocketMoneyType.IN) {
                    runningBalance + tx.amount
                } else {
                    runningBalance - tx.amount
                }
                hasTransactionsInCycle = true
                currentCycleTxs.add(tx)
            }
        }
        currentCycleTxs.forEach { activeIds.add(it.id) }
    }

    return this.filter { it.id in activeIds }
}

/**
 * Mengembalikan daftar transaksi dari periode uang saku sebelumnya yang sudah habis (Rp 0)
 * dan telah dipisahkan karena adanya Top Up baru dari Wali Santri.
 */
fun List<PocketMoneyTransaction>.filterArchivedDepletedCycle(): List<PocketMoneyTransaction> {
    if (isEmpty()) return emptyList()
    val activeIds = this.filterActivePocketMoneyCycle().map { it.id }.toSet()
    return this.filter { it.id !in activeIds }
}

fun List<PocketMoneyTransaction>.getStudentCycleNumber(studentId: String): Int {
    val studentTxs = this.filter { it.studentId == studentId }
    if (studentTxs.isEmpty()) return 1
    val explicitMax = studentTxs.maxOfOrNull { it.cycleNumber } ?: 1
    val archivedCount = studentTxs.filterArchivedDepletedCycle().size
    return if (archivedCount > 0 && explicitMax == 1) 2 else explicitMax
}

fun computeAllStudentPocketMoneyBalances(
    students: List<Student>,
    allTransactions: List<PocketMoneyTransaction>
): Map<String, Long> {
    if (students.isEmpty() && allTransactions.isEmpty()) return emptyMap()
    val studentById = students.associateBy { it.id }
    val activeByStudent = allTransactions.filterActivePocketMoneyCycle().groupBy { it.studentId }
    val result = LinkedHashMap<String, Long>(studentById.size + activeByStudent.size)
    for (st in students) {
        val modelBal = st.pocketMoney.coerceAtLeast(0L)
        val studentTxs = activeByStudent[st.id]
        if (studentTxs.isNullOrEmpty()) {
            result[st.id] = modelBal
        } else {
            var rawIn = 0L
            var outAmt = 0L
            for (tx in studentTxs) {
                if (tx.type == PocketMoneyType.IN) rawIn += tx.amount else outAmt += tx.amount
            }
            val effectiveIn = if (rawIn == 0L && modelBal > 0L) modelBal else rawIn
            result[st.id] = (effectiveIn - outAmt).coerceAtLeast(0L)
        }
    }
    for ((stId, studentTxs) in activeByStudent) {
        if (!result.containsKey(stId)) {
            var rawIn = 0L
            var outAmt = 0L
            for (tx in studentTxs) {
                if (tx.type == PocketMoneyType.IN) rawIn += tx.amount else outAmt += tx.amount
            }
            result[stId] = (rawIn - outAmt).coerceAtLeast(0L)
        }
    }
    return result
}

fun computeEffectiveStudentPocketMoneyBalance(
    student: Student?,
    allTransactions: List<PocketMoneyTransaction>
): Long {
    val modelBal = (student?.pocketMoney ?: 0L).coerceAtLeast(0L)
    if (student == null) return 0L
    val activeTxs = allTransactions
        .filter { it.studentId == student.id }
        .filterActivePocketMoneyCycle()
    if (activeTxs.isEmpty()) return modelBal
    val rawIn = activeTxs.filter { it.type == PocketMoneyType.IN }.sumOf { it.amount }
    val outAmt = activeTxs.filter { it.type == PocketMoneyType.OUT }.sumOf { it.amount }
    val effectiveIn = if (rawIn == 0L && modelBal > 0L) modelBal else rawIn
    return (effectiveIn - outAmt).coerceAtLeast(0L)
}

fun computeEffectiveStudentPendingDebt(
    student: Student,
    allTransactions: List<PocketMoneyTransaction>
): Long {
    val allStTrx = allTransactions.filter { it.studentId == student.id }
    if (allStTrx.isEmpty()) return student.debtAmount.coerceAtLeast(0L)
    return allStTrx
        .filter {
            it.status == PocketMoneyTransaction.STATUS_PENDING_REPAYMENT &&
                it.remainingDebt > 0L
        }
        .sumOf { it.remainingDebt }
}

fun computeEffectiveStudentPendingDebtCount(
    student: Student,
    allTransactions: List<PocketMoneyTransaction>
): Int {
    val allStTrx = allTransactions.filter { it.studentId == student.id }
    if (allStTrx.isEmpty()) return if (student.debtAmount > 0L) 1 else 0
    return allStTrx.count {
        it.status == PocketMoneyTransaction.STATUS_PENDING_REPAYMENT &&
            it.remainingDebt > 0L
    }
}

/**
 * Ringkasan tunggakan khusus Potongan Rutin Terjadwal (Senin Rp 20rb, Jumat Rp 15rb, Mingguan Rp 2rb)
 * untuk ditampilkan sebagai indikator peringatan merah pada profil santri bagi Bendahara.
 */
data class ScheduledDeductionDebtSummary(
    val totalAmount: Long = 0L,
    val pendingCount: Int = 0,
    val schemeLabels: List<String> = emptyList(),
    val pendingTransactions: List<PocketMoneyTransaction> = emptyList()
) {
    val hasDebt: Boolean get() = totalAmount > 0L && pendingCount > 0
}

fun PocketMoneyTransaction.isPendingScheduledDeduction(): Boolean =
    status == PocketMoneyTransaction.STATUS_PENDING_REPAYMENT &&
        remainingDebt > 0L &&
        spendingCategory() == PocketMoneySpendingCategory.POTONGAN_TERJADWAL

fun resolveScheduledSchemeShortLabel(tx: PocketMoneyTransaction): String {
    val combined = "${tx.categoryPurpose} ${tx.referenceNo} ${tx.notes}".lowercase()
    return when {
        combined.contains("senin") -> "Potongan Senin"
        combined.contains("jumat") -> "Potongan Jumat"
        combined.contains("mingguan") || combined.contains("auto2rb") || combined.contains("mms-") -> "Potongan Mingguan"
        else -> "Potongan Terjadwal"
    }
}

fun computeStudentScheduledDeductionDebtMap(
    transactions: List<PocketMoneyTransaction>
): Map<String, ScheduledDeductionDebtSummary> {
    if (transactions.isEmpty()) return emptyMap()
    val grouped = LinkedHashMap<String, MutableList<PocketMoneyTransaction>>()
    for (tx in transactions) {
        if (tx.isPendingScheduledDeduction()) {
            grouped.getOrPut(tx.studentId) { mutableListOf() }.add(tx)
        }
    }
    if (grouped.isEmpty()) return emptyMap()
    val result = HashMap<String, ScheduledDeductionDebtSummary>(grouped.size)
    for ((studentId, list) in grouped) {
        val total = list.sumOf { it.remainingDebt }
        val labels = list.map { resolveScheduledSchemeShortLabel(it) }.distinct()
        result[studentId] = ScheduledDeductionDebtSummary(
            totalAmount = total,
            pendingCount = list.size,
            schemeLabels = labels,
            pendingTransactions = list
        )
    }
    return result
}

fun computeStudentScheduledDeductionDebt(
    studentId: String,
    transactions: List<PocketMoneyTransaction>
): ScheduledDeductionDebtSummary {
    if (transactions.isEmpty()) return ScheduledDeductionDebtSummary()
    val pending = transactions.filter { it.studentId == studentId && it.isPendingScheduledDeduction() }
    if (pending.isEmpty()) return ScheduledDeductionDebtSummary()
    return ScheduledDeductionDebtSummary(
        totalAmount = pending.sumOf { it.remainingDebt },
        pendingCount = pending.size,
        schemeLabels = pending.map { resolveScheduledSchemeShortLabel(it) }.distinct(),
        pendingTransactions = pending
    )
}

fun PocketMoneyTransaction.toTransaksiKeuangan(): TransaksiKeuangan = TransaksiKeuangan(
    id = id,
    studentId = studentId,
    studentName = studentName,
    amount = amount,
    type = type.code,
    description = categoryPurpose,
    timestamp = 0L, // Need a way to convert string date to timestamp if needed
    recordedBy = recordedBy,
    referenceNo = referenceNo
)

/**
 * Mengembalikan true jika hari ini adalah hari Kamis (jadwal jatah uang saku Kamis malam Jumat).
 */
fun isKamisMalamJumatScheduleDay(
    now: java.util.Calendar = java.util.Calendar.getInstance()
): Boolean {
    return now.get(java.util.Calendar.DAY_OF_WEEK) == java.util.Calendar.THURSDAY
}

/**
 * Mengembalikan true jika hari ini adalah hari Minggu (jadwal jatah uang saku Minggu malam Senin).
 */
fun isMingguMalamSeninScheduleDay(
    now: java.util.Calendar = java.util.Calendar.getInstance()
): Boolean {
    return now.get(java.util.Calendar.DAY_OF_WEEK) == java.util.Calendar.SUNDAY
}

enum class FinanceMonitoringCategory(val label: String, val shortLabel: String) {
    ALL("Semua", "Semua"),
    UANG_SAKU("Uang Saku", "Uang Saku"),
    POTONGAN_RUTIN("Potongan Rutin", "Potongan Rutin"),
    PEMASUKAN_LAINNYA("Pemasukan Lainnya", "Pemasukan Lain")
}

data class FinanceMonitoringBreakdown(
    val uangSakuIn: Long = 0L,
    val uangSakuOut: Long = 0L,
    val uangSakuCount: Int = 0,
    val potonganRutinTotal: Long = 0L,
    val potonganRutinCount: Int = 0,
    val otherIncomePocketTxTotal: Long = 0L,
    val otherIncomePocketTxCount: Int = 0,
    val otherIncomeInvoicePaidTotal: Long = 0L,
    val otherIncomeInvoicePaidCount: Int = 0
) {
    val uangSakuNet: Long
        get() = (uangSakuIn - uangSakuOut).coerceAtLeast(0L)

    val pemasukanLainnyaTotal: Long
        get() = otherIncomePocketTxTotal + otherIncomeInvoicePaidTotal

    val pemasukanLainnyaCount: Int
        get() = otherIncomePocketTxCount + otherIncomeInvoicePaidCount
}

private val KAS_WORD_REGEX = Regex("\\bkas\\b", RegexOption.IGNORE_CASE)

fun classifyFinanceEntry(
    isIncoming: Boolean,
    categoryPurpose: String,
    referenceNo: String = "",
    notes: String = ""
): FinanceMonitoringCategory {
    val purposeLower = categoryPurpose.trim().lowercase()
    val refLower = referenceNo.trim().lowercase()
    val notesLower = notes.trim().lowercase()

    val isRoutineDeduction = refLower.startsWith("auto2rb/") ||
        refLower.startsWith("auto/w2k/") ||
        refLower.startsWith("rev-auto2rb/") ||
        purposeLower.contains("potong otomatis mingguan") ||
        purposeLower.contains("potong saldo mingguan") ||
        purposeLower.contains("potong rutin") ||
        purposeLower.contains("2rb mingguan") ||
        purposeLower.contains("malam jumat") ||
        purposeLower.contains("malam senin") ||
        purposeLower.contains("pengambilan serentak") ||
        purposeLower.contains("jatah malam") ||
        purposeLower.contains("batal tandai") ||
        purposeLower.contains("batal potong") ||
        purposeLower.contains("auto-debit") ||
        purposeLower.contains("potong saldo") ||
        (!isIncoming && (
            purposeLower == "potong" ||
                purposeLower.startsWith("potong ") ||
                purposeLower.contains("potongan")
            )) ||
        notesLower.contains("potong saldo otomatis") ||
        notesLower.contains("potongan otomatis mingguan")

    if (isRoutineDeduction) {
        return FinanceMonitoringCategory.POTONGAN_RUTIN
    }

    val combinedText = "$purposeLower $notesLower"
    val isExplicitPocketMoney = purposeLower.contains("uang saku") ||
        purposeLower.contains("top up") ||
        purposeLower.contains("saldo awal uang saku") ||
        purposeLower.contains("pengambilan uang saku")

    val isOtherIncome = if (isExplicitPocketMoney) {
        false
    } else {
        combinedText.contains("uang sekolah") ||
            combinedText.contains("uang pondok") ||
            combinedText.contains("uang kas") ||
            combinedText.contains("kas pondok") ||
            combinedText.contains("kas kamar") ||
            combinedText.contains("syahriyah") ||
            combinedText.contains("syahriah") ||
            combinedText.contains("spp") ||
            combinedText.contains("uang makan") ||
            combinedText.contains("infaq") ||
            combinedText.contains("infak") ||
            combinedText.contains("zakat") ||
            combinedText.contains("sedekah") ||
            combinedText.contains("shodaqoh") ||
            combinedText.contains("wakaf") ||
            combinedText.contains("donasi") ||
            combinedText.contains("pendaftaran") ||
            combinedText.contains("registrasi") ||
            combinedText.contains("daftar ulang") ||
            combinedText.contains("uang ujian") ||
            combinedText.contains("wisuda") ||
            combinedText.contains("seragam") ||
            combinedText.contains("pemasukan lain") ||
            combinedText.contains("lain-lain") ||
            combinedText.contains("pelunasan tagihan") ||
            (isIncoming && KAS_WORD_REGEX.containsMatchIn(purposeLower))
    }

    if (isOtherIncome) {
        return FinanceMonitoringCategory.PEMASUKAN_LAINNYA
    }

    return FinanceMonitoringCategory.UANG_SAKU
}

fun PocketMoneyTransaction.financeCategory(): FinanceMonitoringCategory =
    classifyFinanceEntry(
        isIncoming = type == PocketMoneyType.IN,
        categoryPurpose = categoryPurpose,
        referenceNo = referenceNo,
        notes = notes
    )

fun PocketMoneyAuditLog.financeCategory(): FinanceMonitoringCategory =
    classifyFinanceEntry(
        isIncoming = transactionType == PocketMoneyType.IN,
        categoryPurpose = categoryPurpose,
        referenceNo = referenceNo,
        notes = notes
    )

fun Invoice.financeCategory(): FinanceMonitoringCategory {
    val combined = "$title $category $description".lowercase()
    return when {
        combined.contains("top up") || combined.contains("uang saku") ->
            FinanceMonitoringCategory.UANG_SAKU
        combined.contains("potong") || combined.contains("auto-debit") ->
            FinanceMonitoringCategory.POTONGAN_RUTIN
        else -> FinanceMonitoringCategory.PEMASUKAN_LAINNYA
    }
}

fun Receipt.financeCategory(): FinanceMonitoringCategory {
    val titleLower = paymentTitle.lowercase()
    val methodLower = paymentMethod.lowercase()
    return when {
        invoiceNumber.startsWith("TOPUP-", ignoreCase = true) ||
            titleLower.contains("top up") ||
            titleLower.contains("uang saku") -> FinanceMonitoringCategory.UANG_SAKU
        methodLower.contains("saldo tabungan") ||
            titleLower.contains("potong") ||
            titleLower.contains("auto-debit") -> FinanceMonitoringCategory.POTONGAN_RUTIN
        else -> FinanceMonitoringCategory.PEMASUKAN_LAINNYA
    }
}

fun PaymentProofSubmission.financeCategory(): FinanceMonitoringCategory {
    val titleLower = invoiceTitle.lowercase()
    return when {
        proofPurposeType.equals("TOPUP_SALDO", ignoreCase = true) ||
            titleLower.contains("top up") ||
            titleLower.contains("uang saku") -> FinanceMonitoringCategory.UANG_SAKU
        paymentMethod.contains("Saldo Tabungan", ignoreCase = true) ||
            titleLower.contains("potong") ||
            titleLower.contains("auto-debit") -> FinanceMonitoringCategory.POTONGAN_RUTIN
        else -> FinanceMonitoringCategory.PEMASUKAN_LAINNYA
    }
}

fun calculateFinanceMonitoringBreakdown(
    transactions: List<PocketMoneyTransaction>,
    invoices: List<Invoice>,
    students: List<Student> = emptyList()
): FinanceMonitoringBreakdown {
    val activeTxs = transactions.filterActivePocketMoneyCycle()

    var uangSakuIn = 0L
    var uangSakuOut = 0L
    var uangSakuCount = 0

    var potonganOut = 0L
    var potonganInReversal = 0L
    var potonganCount = 0

    var otherIncomeTxTotal = 0L
    var otherIncomeTxCount = 0

    activeTxs.forEach { tx ->
        when (tx.financeCategory()) {
            FinanceMonitoringCategory.UANG_SAKU,
            FinanceMonitoringCategory.ALL -> {
                if (tx.type == PocketMoneyType.IN) {
                    uangSakuIn += tx.amount
                } else {
                    uangSakuOut += tx.amount
                }
                uangSakuCount++
            }
            FinanceMonitoringCategory.POTONGAN_RUTIN -> {
                if (tx.type == PocketMoneyType.OUT) {
                    potonganOut += tx.amount
                } else {
                    potonganInReversal += tx.amount
                }
                potonganCount++
            }
            FinanceMonitoringCategory.PEMASUKAN_LAINNYA -> {
                if (tx.type == PocketMoneyType.IN) {
                    otherIncomeTxTotal += tx.amount
                }
                otherIncomeTxCount++
            }
        }
    }

    val unseededPocketMoney = students.sumOf { st ->
        val hasActiveIn = activeTxs.any { it.studentId == st.id && it.type == PocketMoneyType.IN }
        if (!hasActiveIn && st.pocketMoney > 0L) st.pocketMoney else 0L
    }
    uangSakuIn += unseededPocketMoney

    val paidInvoices = invoices.filter { inv ->
        val collected = if (inv.status == InvoiceStatus.LUNAS) {
            inv.paidAmount.takeIf { it > 0L } ?: inv.amount
        } else {
            inv.paidAmount.coerceAtLeast(0L)
        }
        collected > 0L && inv.financeCategory() == FinanceMonitoringCategory.PEMASUKAN_LAINNYA
    }
    val paidInvoiceTotal = paidInvoices.sumOf { inv ->
        if (inv.status == InvoiceStatus.LUNAS) {
            inv.paidAmount.takeIf { it > 0L } ?: inv.amount
        } else {
            inv.paidAmount.coerceAtLeast(0L)
        }
    }

    return FinanceMonitoringBreakdown(
        uangSakuIn = uangSakuIn,
        uangSakuOut = uangSakuOut,
        uangSakuCount = uangSakuCount,
        potonganRutinTotal = (potonganOut - potonganInReversal).coerceAtLeast(0L),
        potonganRutinCount = potonganCount,
        otherIncomePocketTxTotal = otherIncomeTxTotal,
        otherIncomePocketTxCount = otherIncomeTxCount,
        otherIncomeInvoicePaidTotal = paidInvoiceTotal,
        otherIncomeInvoicePaidCount = paidInvoices.size
    )
}


