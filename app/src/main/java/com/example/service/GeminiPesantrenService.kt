package com.example.service

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import javax.net.ssl.SSLException

private const val TAG = "GeminiPesantrenService"
private const val GEMINI_PRIMARY_MODEL = "gemini-3.8-flash"
private const val GEMINI_REQUEST_TIMEOUT_MS = 60_000L

sealed interface GeminiAiUiState {
    data object Idle : GeminiAiUiState
    data object Loading : GeminiAiUiState
    data class Streaming(val partialText: String) : GeminiAiUiState
    data class Success(val responseText: String) : GeminiAiUiState
    data class Error(val errorMessage: String) : GeminiAiUiState
}

enum class AiDashboardAnalysisType(val title: String) {
    EXECUTIVE_BRIEFING("Briefing Eksekutif"),
    FINANCE_ANOMALY("Audit Keuangan & Tunggakan"),
    TAHFIDZ_FORECAST("Prediksi & Pace Tahfidz"),
    ATTENDANCE_COUNSELING("Anomali Presensi & Disiplin"),
    CUSTOM_QA("Tanya Asisten AI")
}

data class PesantrenAiSnapshot(
    val userRoleTitle: String,
    val userName: String,
    val totalStudents: Int,
    val putraCount: Int,
    val putriCount: Int,
    val totalInvoices: Int,
    val unpaidInvoicesCount: Int,
    val totalPaidAmount: Long,
    val totalUnpaidAmount: Long,
    val overdueInvoicesCount: Int,
    val pocketMoneyNetBalance: Long,
    val recentTransactionsCount: Int,
    val totalHafalanRecords: Int,
    val approvedHafalanCount: Int,
    val averageCurrentJuz: Double,
    val attendanceRecordsCount: Int,
    val absentOrAlphaCount: Int,
    val activeHealthCasesCount: Int,
    val disciplineViolationPointsTotal: Int,
    val liveMudikFleetsCount: Int
)

class GeminiPesantrenService {

    companion object {
        val instance: GeminiPesantrenService by lazy { GeminiPesantrenService() }
    }

    // Inisialisasi model Gemini 3.8 Flash secara lazy agar tidak dievaluasi sebelum App Check dan Firebase siap
    private val generativeModel by lazy {
        Firebase.ai.generativeModel(GEMINI_PRIMARY_MODEL)
    }

    private val predictiveInsightSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "headlineStatus" to Schema.enumeration(
                    values = listOf("Kondisi Stabil", "Perlu Antisipasi", "Risiko Tinggi", "Data Awal Terbatas"),
                    description = "Status keseluruhan tren kehadiran dan kecukupan belanja santri"
                ),
                "executiveSummary" to Schema.string(
                    description = "Ringkasan eksekutif 2-3 kalimat mengenai prediksi gabungan kehadiran dan kebutuhan belanja santri ke depan"
                ),
                "projectedAttendanceRateNextWeek" to Schema.double(
                    description = "Proyeksi persentase tingkat kehadiran 7 hari ke depan (0.0 sampai 100.0)"
                ),
                "attendanceTrendDirection" to Schema.enumeration(
                    values = listOf("Meningkat", "Stabil", "Menurun", "Belum Ada Data"),
                    description = "Arah tren kehadiran dibanding histori terkini"
                ),
                "attendancePeakRiskWindow" to Schema.string(
                    description = "Sesi, kelas, atau pola hari yang paling rawan ketidakhadiran/keterlambatan"
                ),
                "attendancePredictionDetail" to Schema.string(
                    description = "Penjelasan analisis prediktif tren kehadiran santri berdasarkan histori absensi Jamaah, Madin, Sekolah, dan arsip mingguan"
                ),
                "projectedWeeklySpendingTotal" to Schema.integer(
                    description = "Estimasi total kebutuhan belanja/pengeluaran uang saku santri dalam Rupiah untuk 7 hari ke depan"
                ),
                "projectedMonthlySpendingTotal" to Schema.integer(
                    description = "Estimasi total kebutuhan belanja/pengeluaran uang saku santri dalam Rupiah untuk 30 hari ke depan"
                ),
                "recommendedWeeklyAllowancePerStudent" to Schema.integer(
                    description = "Rekomendasi uang saku mingguan per santri dalam Rupiah berdasarkan histori pemakaian nyata"
                ),
                "topPredictedSpendingNeed" to Schema.string(
                    description = "Kategori kebutuhan belanja santri paling dominan ke depan, misalnya Kantin & Konsumsi atau Laundry & Kebersihan"
                ),
                "spendingPredictionDetail" to Schema.string(
                    description = "Analisis prediktif kebutuhan belanja santri, kesiapan saldo tabungan/RFID, risiko saldo menipis, dan rekomendasi top-up wali/bendahara"
                ),
                "priorityRecommendations" to Schema.array(
                    items = Schema.string(),
                    description = "Daftar 3 sampai 4 langkah tindak lanjut konkret yang bisa langsung dikerjakan pengurus atau wali santri"
                )
            )
        )
    }

    private val predictiveInsightModel by lazy {
        Firebase.ai.generativeModel(
            modelName = GEMINI_PRIMARY_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = predictiveInsightSchema
            }
        )
    }

    /**
     * Menganalisis keluhan kesehatan santri untuk perawat UKS
     * dan memberikan rekomendasi pertolongan pertama pesantren.
     */
    suspend fun analyzeHealthSymptoms(
        studentName: String,
        className: String,
        complaint: String,
        temperature: Double,
        diagnosis: String
    ): Result<String> {
        val prompt = """
            Anda adalah asisten medis cerdas untuk UKS Pondok Pesantren Al-Mustaqim.
            Berikan analisis klinis ringkas, pertolongan pertama ramah asrama, anjuran obat dasar tanpa resep keras,
            serta kriteria tanda bahaya kapan santri harus segera dirujuk ke Rumah Sakit/Puskesmas.

            Data Santri:
            - Nama: $studentName
            - Kelas: $className
            - Keluhan: $complaint
            - Suhu Tubuh: $temperature °C
            - Dugaan Awal Perawat: $diagnosis

            Format Jawaban:
            1. Evaluasi Tingkat Urgensi (Ringan / Sedang / Bahaya)
            2. Tindakan Pertama & Perawatan di Ruang UKS
            3. Rekomendasi Makanan/Minuman Pemulihan di Pesantren
            4. Tanda Bahaya (Kapan Harus Rujuk RS)
        """.trimIndent()

        return executeModelQuery(prompt)
    }

    /**
     * Memberikan rekomendasi pembinaan konseling kedisiplinan santri
     * yang mendidik, penuh kasih sayang, dan beradab islami.
     */
    suspend fun adviseDisciplineCounseling(
        studentName: String,
        currentPoints: Int,
        recentViolation: String
    ): Result<String> {
        val prompt = """
            Anda adalah konsultan bimbingan konseling dan ketertiban Pondok Pesantren Salafiyah Modern Al-Mustaqim.
            Berikan rekomendasi pembinaan akhlak santri yang mendidik, proporsional, dan sesuai syariat Islam.

            Data Santri:
            - Nama Santri: $studentName
            - Akumulasi Poin Pelanggaran: $currentPoints / 100 poin
            - Pelanggaran Terakhir: $recentViolation

            Berikan saran konkret:
            1. Pendekatan Komunikasi (Heart-to-Heart / Tabayyun)
            2. Bentuk Takzir Edukatif (contoh: membaca juz Qur'an, hafalan mufradat, piket musholla)
            3. Cara Mengomunikasikannya ke Wali Santri Secara Bijak
        """.trimIndent()

        return executeModelQuery(prompt)
    }

    /**
     * Membuat ringkasan laporan absensi dan perkembangan santri untuk dikirim ke WhatsApp wali santri.
     */
    suspend fun generateAttendanceSummaryForGuardian(
        studentName: String,
        attendancePercent: Double,
        sickCount: Int,
        permitCount: Int,
        alphaCount: Int
    ): Result<String> {
        val prompt = """
            Buatkan pesan ringkasan laporan presensi bulanan yang hangat, santun, dan menenangkan untuk orang tua santri dari pengurus Pesantren Al-Mustaqim.

            Data Kehadiran:
            - Nama Santri: $studentName
            - Persentase Kehadiran: ${String.format(Locale.US, "%.1f", attendancePercent)}%
            - Sakit: $sickCount hari
            - Izin: $permitCount hari
            - Alpa: $alphaCount hari

            Format pesan siap kirim WhatsApp lengkap dengan salam islami dan apresiasi.
        """.trimIndent()

        return executeModelQuery(prompt)
    }

    /**
     * Menganalisis tren absensi harian untuk memberikan wawasan (insights)
     * kepada pengurus asrama.
     */
    suspend fun generateAttendanceInsights(
        dailyRecords: List<String>
    ): Result<String> {
        val prompt = """
            Anda adalah asisten cerdas pengurus Pondok Pesantren Al-Mustaqim.
            Menganalisis tren kehadiran santri harian dari data presensi di bawah ini.
            Berikan wawasan singkat, tren, atau anomali yang perlu ditindaklanjuti oleh pengurus.

            Data Presensi:
            ${dailyRecords.take(80).joinToString(separator = "\n")}

            Berikan ringkasan dalam format:
            1. Ringkasan Tren (Hadir/Tidak Hadir)
            2. Anomali yang Ditemukan (Jika ada kelas dengan tingkat ketidakhadiran tinggi)
            3. Saran Tindakan Cepat (Apa yang harus dilakukan pengurus)
        """.trimIndent()

        return executeModelQuery(prompt)
    }

    /**
     * Streaming Briefing Eksekutif AI Dashboard berdasarkan data aktual real-time dari SIMP Al-Mustaqim.
     */
    fun generateExecutiveDashboardBriefingStream(snapshot: PesantrenAiSnapshot): Flow<String> {
        val prompt = """
            Anda adalah Penasihat Strategis & AI Chief Operating Assistant untuk aplikasi SIMP Al-Mustaqim (NISWA).
            Susun Briefing Eksekutif harian yang tajam, berbasis angka nyata di bawah ini, dan disesuaikan untuk peran: ${snapshot.userRoleTitle} (${snapshot.userName}).

            ${formatSnapshotContext(snapshot)}

            Aturan Output:
            - Jangan mengarang angka di luar data di atas. Jika ada modul bernilai 0, nyatakan secara objektif bahwa belum ada catatan aktif.
            - Gunakan bahasa Indonesia yang santun, lugas, dan profesional.
            - Struktur:
              1. Skor Kesehatan Operasional Pondok (Ringkas 1 paragraf + level Aman/Perlu Perhatian/Kritis)
              2. 3 Prioritas Tindakan Hari Ini untuk ${snapshot.userRoleTitle}
              3. Sorotan Akademik Tahfidz & Keuangan Syahriah
        """.trimIndent()

        return streamModelQuery(prompt)
    }

    /**
     * Audit Keuangan, Arus Kas & Deteksi Risiko Tunggakan menggunakan AI.
     */
    fun analyzeFinancialAnomaliesStream(snapshot: PesantrenAiSnapshot): Flow<String> {
        val collectionRate = if (snapshot.totalPaidAmount + snapshot.totalUnpaidAmount > 0L) {
            (snapshot.totalPaidAmount.toDouble() / (snapshot.totalPaidAmount + snapshot.totalUnpaidAmount) * 100.0)
        } else 100.0

        val prompt = """
            Anda adalah Analis Keuangan & Bendahara AI Pondok Pesantren Al-Mustaqim.
            Evaluasi kesehatan keuangan dari metrik nyata berikut:
            - Total Tagihan Aktif/Terdata: ${snapshot.totalInvoices} tagihan
            - Tagihan Belum Lunas: ${snapshot.unpaidInvoicesCount} tagihan (${snapshot.overdueInvoicesCount} mendekati/lewat jatuh tempo)
            - Pemasukan Terkumpul: Rp ${snapshot.totalPaidAmount}
            - Total Piutang / Tunggakan: Rp ${snapshot.totalUnpaidAmount}
            - Tingkat Kolektibilitas: ${String.format(Locale.US, "%.1f", collectionRate)}%
            - Saldo Bersih Uang Saku / Tabungan Santri: Rp ${snapshot.pocketMoneyNetBalance}
            - Jumlah Mutasi Uang Saku Tercatat: ${snapshot.recentTransactionsCount} transaksi

            Berikan analisis terstruktur:
            1. Evaluasi Arus Kas & Tingkat Kolektibilitas
            2. Risiko Tunggakan & Rekomendasi Penagihan Halus (WhatsApp / Auto-Debit Tabungan / Payment Gateway QRIS)
            3. Saran Optimasi Transaksi Non-Tunai Santri
        """.trimIndent()

        return streamModelQuery(prompt)
    }

    /**
     * Proyeksi & Prediksi Capaian Kurikulum Tahfidz 30 Juz berdasarkan data setoran aktual.
     */
    fun forecastTahfidzProgressStream(
        snapshot: PesantrenAiSnapshot,
        topTahfidzSummaries: List<String>
    ): Flow<String> {
        val approvalRate = if (snapshot.totalHafalanRecords > 0) {
            (snapshot.approvedHafalanCount.toDouble() / snapshot.totalHafalanRecords * 100.0)
        } else 0.0

        val prompt = """
            Anda adalah Koordinator Tahfidzul Qur'an AI MTsT / Pondok Pesantren Al-Mustaqim.
            Analisis progres hafalan dengan acuan standar kurikulum resmi pondok:
            - Pace Santriwan: 0.5 halaman/hari
            - Pace Santriwati: 0.75 halaman/hari
            - Urutan Juz Kurikulum: Tahun 1 (Juz 30 & 29), Tahun 2 (Juz 1 & 2), Tahun 3 (Juz 3, 4, 5)
            - Rubrik Mutu: Kelancaran 40%, Makhraj 30%, Tajwid 30%.

            Metrik Real-Time:
            - Total Santri: ${snapshot.totalStudents} (${snapshot.putraCount} Santriwan, ${snapshot.putriCount} Santriwati)
            - Total Setoran Tercatat: ${snapshot.totalHafalanRecords}
            - Setoran Lulus/Disetujui: ${snapshot.approvedHafalanCount} (${String.format(Locale.US, "%.1f", approvalRate)}%)
            - Rata-rata Juz Santri Saat Ini: ${String.format(Locale.US, "%.1f", snapshot.averageCurrentJuz)} Juz

            Sampel Progres Santri:
            ${topTahfidzSummaries.take(15).joinToString("\n").ifBlank { "- Belum ada data rincian setoran santri." }}

            Sajikan:
            1. Proyeksi Pencapaian Target Kurikulum Tahunan
            2. Identifikasi Santri / Kelompok yang Butuh Pendampingan Muraja'ah
            3. Strategi Akselerasi Halaqah Minggu Ini
        """.trimIndent()

        return streamModelQuery(prompt)
    }

    /**
     * Asisten AI Tanya-Jawab Interaktif di Dashboard yang selalu berbasis data aktual pondok.
     */
    fun askPesantrenAssistantStream(
        question: String,
        snapshot: PesantrenAiSnapshot
    ): Flow<String> {
        val prompt = """
            Anda adalah NISWA AI Assistant untuk manajemen Pondok Pesantren Al-Mustaqim.
            Jawab pertanyaan pengguna berikut secara akurat berdasarkan data aktual pondok saat ini.
            Jangan pernah mengarang data yang tidak tercantum; jika informasi detail belum tersedia, sampaikan secara jujur dan sarankan modul terkait di aplikasi.

            Pengguna Aktif: ${snapshot.userName} (${snapshot.userRoleTitle})
            ${formatSnapshotContext(snapshot)}

            Pertanyaan Pengguna:
            "$question"
        """.trimIndent()

        return streamModelQuery(prompt)
    }

    /**
     * Menghasilkan AI Insight terstruktur (JSON Schema) untuk memprediksi tren kehadiran
     * dan kebutuhan belanja santri di masa depan berdasarkan data historis aktual.
     */
    suspend fun generatePredictiveInsight(
        summary: HistoricalAttendanceAndFinanceSummary,
        focus: PredictiveInsightFocus,
        userName: String,
        userRoleTitle: String,
        generatedAtLabel: String
    ): Result<PredictiveAiInsight> {
        val dailyTrendBlock = if (summary.dailyTrendPoints.isNotEmpty()) {
            summary.dailyTrendPoints.joinToString("\n") { pt ->
                "- ${pt.dateLabel}: ${pt.presentCount}/${pt.totalRecords} hadir (${String.format(Locale.US, "%.1f", pt.attendanceRatePercent)}%), ${pt.absentOrLateCount} sakit/izin/telat/alpa"
            }
        } else {
            "- Belum ada rekaman tren harian presensi."
        }

        val sessionRiskBlock = if (summary.highAbsenceSessionsOrClasses.isNotEmpty()) {
            summary.highAbsenceSessionsOrClasses.joinToString("\n") { "- $it" }
        } else {
            "- Belum ditemukan sesi/kelas dengan anomali ketidakhadiran."
        }

        val archiveBlock = if (summary.weeklyArchivesSummary.isNotEmpty()) {
            summary.weeklyArchivesSummary.joinToString("\n") { "- $it" }
        } else {
            "- Belum ada arsip evaluasi presensi mingguan."
        }

        val spendingCatBlock = if (summary.spendingByCategory.isNotEmpty()) {
            summary.spendingByCategory.joinToString("\n") { cat ->
                "- ${cat.categoryLabel}: Rp ${cat.totalAmount} (${cat.transactionCount} transaksi, ${String.format(Locale.US, "%.1f", cat.sharePercent)}%)"
            }
        } else {
            "- Belum ada transaksi pengeluaran uang saku tercatat."
        }

        val prompt = """
            Anda adalah Analis Data Prediktif (AI Insight Engine) untuk Pondok Pesantren Al-Mustaqim (aplikasi SIMP NISWA).
            Tugas Anda adalah memprediksi tren kehadiran dan kebutuhan belanja santri di masa depan secara objektif berdasarkan DATA HISTORIS AKTUAL di bawah ini.

            Fokus Permintaan Pengguna: ${focus.label} (${focus.subtitle})
            Peran Pengguna: $userName ($userRoleTitle)
            Cakupan Data: ${summary.scopeLabel} (${summary.studentCount} santri terdata)

            === DATA HISTORIS PRESENSI (JAMAAH, MADIN, SEKOLAH & ARSIP MINGGUAN) ===
            - Total Rekaman Presensi: ${summary.totalAttendanceRecords} catatan
            - Rincian Status: Hadir=${summary.presentCount}, Sakit=${summary.sickCount}, Izin=${summary.permitCount}, Terlambat=${summary.lateCount}, Alpa=${summary.alphaCount}
            - Tingkat Kehadiran Historis: ${String.format(Locale.US, "%.1f", summary.overallAttendanceRatePercent)}%
            Tren Per Tanggal:
            $dailyTrendBlock
            Sesi/Kelas Rawan Ketidakhadiran:
            $sessionRiskBlock
            Arsip Mingguan:
            $archiveBlock

            === DATA HISTORIS KEUANGAN & BELANJA SANTRI ===
            - Total Top-Up Uang Saku (IN): Rp ${summary.totalTopUpIn}
            - Total Belanja / Pengeluaran Santri (OUT): Rp ${summary.totalSpendingOut} (${summary.spendingTransactionCount} transaksi di ${summary.distinctSpendingDays} hari aktif)
            - Saldo Aktif Dompet/RFID Tersisa: Rp ${summary.netPocketMoneyBalance}
            - Rata-rata Pengeluaran Harian Agregat: Rp ${summary.averageDailyOutflow}/hari
            - Proyeksi Statistik Baseline: Rp ${summary.projectedWeeklyNeedPerStudent}/santri/minggu | Rp ${summary.projectedMonthlyNeedTotal}/bulan total
            - Santri dengan Saldo < Rp 25.000: ${summary.lowBalanceStudentCount} santri
            - Total Tunggakan Hutang Belanja / Talangan: Rp ${summary.pendingDebtTotal}
            - Tagihan Syahriah Belum Lunas: ${summary.unpaidInvoicesCount} tagihan (Rp ${summary.unpaidInvoicesAmount})
            - Pengeluaran Kas Operasional Pondok Tercatat: Rp ${summary.operationalExpenseTotal}
            Rincian Belanja per Kategori:
            $spendingCatBlock

            ATURAN WAJIB:
            1. Gunakan bahasa Indonesia yang jelas, santun, dan operasional pesantren.
            2. Jangan mengarang data fiktif. Jika rekaman presensi atau belanja masih 0, nyatakan secara jujur sebagai data awal terbatas ("Data Awal Terbatas" / "Belum Ada Data") dan berikan estimasi konservatif serta saran pencatatan rutin.
            3. Angka proyeksi mingguan, bulanan, dan rekomendasi per santri harus masuk akal dan konsisten dengan histori pengeluaran di atas (dalam Rupiah bulat).
            4. Berikan 3-4 rekomendasi tindakan nyata yang langsung relevan untuk $userRoleTitle.
        """.trimIndent()

        return try {
            val response = withTimeout(GEMINI_REQUEST_TIMEOUT_MS) {
                predictiveInsightModel.generateContent(prompt)
            }
            val jsonString = response.text
                ?: return Result.failure(IllegalStateException("Layanan AI mengembalikan respons kosong. Silakan coba lagi."))
            val parsed = HistoricalInsightAggregator.parsePredictiveInsightJson(
                jsonString = jsonString,
                summary = summary,
                focus = focus,
                generatedAtLabel = generatedAtLabel
            )
            Result.success(parsed)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Predictive insight generation timed out after 60s", e)
            Result.failure(Exception(classifyAiErrorMessage(e)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Predictive insight generation failed", e)
            Result.failure(Exception(classifyAiErrorMessage(e)))
        }
    }

    private fun formatSnapshotContext(s: PesantrenAiSnapshot): String = """
        Ringkasan Data Real-Time SIMP Al-Mustaqim:
        - Total Santri Aktif: ${s.totalStudents} orang (${s.putraCount} Putra, ${s.putriCount} Putri)
        - Keuangan Tagihan: ${s.totalInvoices} tagihan | ${s.unpaidInvoicesCount} belum lunas (${s.overdueInvoicesCount} mendesak/jatuh tempo)
        - Kas Syahriah Terkumpul: Rp ${s.totalPaidAmount} | Tunggakan: Rp ${s.totalUnpaidAmount}
        - Saldo Tabungan/Uang Saku Santri: Rp ${s.pocketMoneyNetBalance} (${s.recentTransactionsCount} mutasi)
        - Tahfidz Al-Qur'an: ${s.totalHafalanRecords} setoran (${s.approvedHafalanCount} disetujui), rata-rata capaian ${String.format(Locale.US, "%.1f", s.averageCurrentJuz)} Juz
        - Presensi Tercatat: ${s.attendanceRecordsCount} rekaman (${s.absentOrAlphaCount} ketidakhadiran/izin/sakit/alpa)
        - UKS / Kesehatan: ${s.activeHealthCasesCount} catatan pemeriksaan
        - Kedisiplinan: Total ${s.disciplineViolationPointsTotal} poin pelanggaran tercatat
        - Armada Mudik GPS Live Aktif: ${s.liveMudikFleetsCount} bus sedang menyiarkan lokasi
    """.trimIndent()

    internal fun classifyAiErrorMessage(error: Throwable): String {
        val root = generateSequence(error) { it.cause }.lastOrNull() ?: error
        val rawMsg = (error.message ?: root.message ?: "").lowercase(Locale.ROOT)
        return when {
            error is TimeoutCancellationException ||
                root is TimeoutCancellationException ||
                root is SocketTimeoutException ||
                rawMsg.contains("timeout") ->
                "Waktu tunggu layanan AI habis. Pastikan koneksi internet stabil lalu coba kembali."
            root is UnknownHostException ||
                root is ConnectException ||
                rawMsg.contains("unable to resolve host") ||
                rawMsg.contains("no address associated") ||
                rawMsg.contains("network is unreachable") ->
                "Tidak ada koneksi internet. Layanan AI membutuhkan jaringan aktif — fitur data lokal tetap dapat digunakan offline."
            root is SSLException ->
                "Koneksi aman HTTPS/SSL ke layanan AI gagal diverifikasi. Periksa tanggal/waktu perangkat atau jaringan Anda."
            root is IOException ->
                "Koneksi ke layanan AI terputus. Silakan periksa jaringan internet Anda lalu coba lagi."
            rawMsg.contains("quota") || rawMsg.contains("429") || rawMsg.contains("resource_exhausted") ->
                "Layanan AI sedang sibuk (batas kuota tercapai sementara). Silakan coba beberapa saat lagi."
            rawMsg.contains("app check") || rawMsg.contains("403") || rawMsg.contains("unauthenticated") || rawMsg.contains("permission") ->
                "Verifikasi keamanan layanan AI (App Check) belum tersedia. Pastikan aplikasi dijalankan dengan koneksi internet aktif."
            else ->
                "Analisis AI belum dapat diselesaikan saat ini. Periksa koneksi internet Anda dan coba lagi."
        }
    }

    private fun streamModelQuery(prompt: String): Flow<String> = flow {
        val builder = StringBuilder()
        withTimeout(GEMINI_REQUEST_TIMEOUT_MS) {
            generativeModel.generateContentStream(prompt).collect { chunk ->
                val piece = chunk.text
                if (!piece.isNullOrEmpty()) {
                    builder.append(piece)
                    emit(builder.toString())
                }
            }
        }
        if (builder.isEmpty()) {
            throw IllegalStateException("Layanan AI mengembalikan respons kosong. Silakan coba lagi.")
        }
    }.catch { throwable ->
        if (throwable is TimeoutCancellationException) {
            Log.e(TAG, "Gemini streaming timed out after 60s", throwable)
            throw Exception(classifyAiErrorMessage(throwable), throwable)
        }
        if (throwable is CancellationException) throw throwable
        Log.e(TAG, "Gemini streaming generation failed", throwable)
        throw Exception(classifyAiErrorMessage(throwable), throwable)
    }

    private suspend fun executeModelQuery(prompt: String): Result<String> {
        return try {
            val response = withTimeout(GEMINI_REQUEST_TIMEOUT_MS) {
                generativeModel.generateContent(prompt)
            }
            val text = response.text
            if (!text.isNullOrBlank()) {
                Result.success(text)
            } else {
                Result.failure(Exception("Layanan AI mengembalikan respons kosong. Silakan coba lagi."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini generation timed out after 60s", e)
            Result.failure(Exception(classifyAiErrorMessage(e)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini API generation failed", e)
            Result.failure(Exception(classifyAiErrorMessage(e)))
        }
    }
}
