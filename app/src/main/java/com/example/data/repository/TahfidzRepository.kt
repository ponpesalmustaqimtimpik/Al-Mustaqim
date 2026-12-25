package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.data.local.AppDatabase
import com.example.data.local.dao.TahfidzDao
import com.example.data.local.entity.DiskusiPrivatEntity
import com.example.data.local.entity.SantriTahfidzEntity
import com.example.data.local.entity.SetoranHarianEntity
import com.example.data.local.entity.TahfidzCurriculumConstants
import com.example.data.local.entity.UstadzEntity
import com.example.data.local.entity.WaliEntity
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Model proyeksi kelulusan hafalan berdasarkan kurikulum resmi MTsT Al-Mustaqim.
 */
data class ProjectedGraduationInfo(
    val santriId: String,
    val totalHalamanSelesai: Double,
    val totalHalamanTarget: Double,
    val sisaHalaman: Double,
    val paceHarian: Double,
    val estimasiHariTersisa: Int,
    val persentaseProgres: Double,
    val juzSedangDitempuh: Int,
    val daftarJuzKurikulum: List<Int>
)

/**
 * Repository Utama Modul Tahfidz Tracker MTsT Al-Mustaqim.
 * Mengimplementasikan:
 * 1. Offline-First Atomic Sync Flow (Room -> Firestore -> mark isSynced = true).
 * 2. Validasi kredensial dinamis tanpa master PIN / backdoor (SHA-256 + Salt).
 * 3. Logika kurikulum:
 *    - Santriwan 0.5 halaman/hari, Santriwati 0.75 halaman/hari.
 *    - Rubrik: Kelancaran 40%, Makhraj 30%, Tajwid 30%.
 *    - Urutan Juz: Thn 1 (30 & 29), Thn 2 (1 & 2), Thn 3 (3, 4, 5).
 */
class TahfidzRepository(
    private val tahfidzDao: TahfidzDao,
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // =========================================================================
    // 1. REAKTIF FLOWS
    // =========================================================================

    val allSantri: Flow<List<SantriTahfidzEntity>> = tahfidzDao.getAllSantriFlow()
    val allActiveUstadz: Flow<List<UstadzEntity>> = tahfidzDao.getAllActiveUstadzFlow()
    val allSetoran: Flow<List<SetoranHarianEntity>> = tahfidzDao.getAllSetoranFlow()
    val unsyncedSetoranCount: Flow<Int> = tahfidzDao.observeUnsyncedSetoranCount()

    fun getSetoranForSantri(santriId: String): Flow<List<SetoranHarianEntity>> =
        tahfidzDao.getSetoranBySantriFlow(santriId)

    fun getDiskusiForSantri(santriId: String): Flow<List<DiskusiPrivatEntity>> =
        tahfidzDao.getDiskusiBySantriFlow(santriId)

    // =========================================================================
    // 2. ATOMIC SYNC FLOW UNTUK SETORAN HARIAN
    // =========================================================================

    /**
     * Alur Atomic Sync Setoran Harian:
     * 1. Tulis ke Room Database lokal terlebih dahulu (isSynced = false) -> Responsif seketika.
     * 2. Hitung akumulasi progres hafalan santri dan update ke tbl_santri.
     * 3. Kirim ke Firebase Firestore secara asynchronous.
     * 4. Update isSynced = true di Room setelah Firestore mengonfirmasi callback sukses.
     */
    suspend fun saveSetoranWithAtomicSync(setoran: SetoranHarianEntity): Result<SetoranHarianEntity> =
        withContext(Dispatchers.IO) {
            try {
                // Pastikan UUID tidak kosong
                val recordId = if (setoran.id.isBlank()) UUID.randomUUID().toString() else setoran.id

                // Hitung nilai akhir sesuai rubrik resmi (Kelancaran 40%, Makhraj 30%, Tajwid 30%)
                val finalScore = TahfidzCurriculumConstants.calculateFinalScore(
                    kelancaran = setoran.skorKelancaran,
                    makhraj = setoran.skorMakhraj,
                    tajwid = setoran.skorTajwid
                )
                val status = TahfidzCurriculumConstants.determineGraduationStatus(finalScore)

                val preparedSetoran = setoran.copy(
                    id = recordId,
                    nilaiAkhir = finalScore,
                    statusKelulusan = status,
                    isSynced = false,
                    updatedAt = System.currentTimeMillis()
                )

                // LANGKAH 1: Tulis ke Room lokal
                tahfidzDao.upsertSetoran(preparedSetoran)
                Log.d(TAG, "Saved setoran locally with ID $recordId")

                // Update total halaman santri jika LULUS
                val totalHalaman = tahfidzDao.getTotalHalamanLulusBySantri(preparedSetoran.santriId)
                tahfidzDao.updateSantriProgress(
                    id = preparedSetoran.santriId,
                    totalHalaman = totalHalaman,
                    isSynced = false,
                    updatedAt = System.currentTimeMillis()
                )

                // LANGKAH 2 & 3: Sinkronisasi Asynchronous ke Firestore
                repositoryScope.launch {
                    syncSetoranRecordToFirestore(preparedSetoran)
                }

                Result.success(preparedSetoran)
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to save setoran atomically", t)
                Result.failure(t)
            }
        }

    /**
     * Mendorong 1 data setoran ke Firestore dan memperbarui status isSynced.
     */
    private suspend fun syncSetoranRecordToFirestore(record: SetoranHarianEntity) {
        try {
            val firestoreData = hashMapOf(
                "id" to record.id,
                "santri_id" to record.santriId,
                "ustadz_id" to record.ustadzId,
                "tanggal" to record.tanggal,
                "juz" to record.juz,
                "halaman" to record.halaman,
                "surah_nama" to record.surahNama,
                "ayat_mulai" to record.ayatMulai,
                "ayat_selesai" to record.ayatSelesai,
                "skor_kelancaran" to record.skorKelancaran,
                "skor_makhraj" to record.skorMakhraj,
                "skor_tajwid" to record.skorTajwid,
                "nilai_akhir" to record.nilaiAkhir,
                "status_kelulusan" to record.statusKelulusan,
                "catatan" to record.catatan,
                "updated_at" to record.updatedAt,
                "created_at" to record.createdAt
            )

            firestore.collection("tbl_setoran_harian")
                .document(record.id)
                .set(firestoreData, SetOptions.merge())
                .await()

            // Update status lokal menjadi tersinkron
            val now = System.currentTimeMillis()
            tahfidzDao.markSetoranSynced(record.id, now)
            Log.d(TAG, "Successfully synced setoran ${record.id} to Firestore")
        } catch (e: Exception) {
            Log.w(TAG, "Firestore sync pending for setoran ${record.id}: ${e.message}")
        }
    }

    /**
     * Mendorong seluruh transaksi lokal yang belum tersinkron (isSynced == false) ke Firestore.
     */
    suspend fun syncAllUnsyncedRecords() = withContext(Dispatchers.IO) {
        val unsyncedList = tahfidzDao.getUnsyncedSetoran()
        Log.d(TAG, "Syncing ${unsyncedList.size} unsynced setoran records...")
        for (record in unsyncedList) {
            syncSetoranRecordToFirestore(record)
        }

        // Sinkronisasi Santri
        val unsyncedSantri = tahfidzDao.getUnsyncedSantri()
        for (santri in unsyncedSantri) {
            runCatching {
                val data = hashMapOf(
                    "id" to santri.id,
                    "nis" to santri.nis,
                    "nama" to santri.nama,
                    "gender" to santri.gender,
                    "kelas" to santri.kelas,
                    "halaqah" to santri.halaqah,
                    "target_juz" to santri.targetJuz,
                    "total_halaman" to santri.totalHalaman,
                    "tahun_kurikulum" to santri.tahunKurikulum,
                    "pace_harian" to santri.paceHarian,
                    "updated_at" to santri.updatedAt
                )
                firestore.collection("tbl_santri").document(santri.id).set(data, SetOptions.merge()).await()
                tahfidzDao.markSantriSynced(santri.id)
            }
        }
    }

    // =========================================================================
    // 3. ATOMIC SYNC UNTUK DISKUSI PRIVAT
    // =========================================================================

    suspend fun sendDiskusiWithAtomicSync(diskusi: DiskusiPrivatEntity): Result<DiskusiPrivatEntity> =
        withContext(Dispatchers.IO) {
            try {
                val id = if (diskusi.id.isBlank()) UUID.randomUUID().toString() else diskusi.id
                val prepared = diskusi.copy(id = id, isSynced = false, updatedAt = System.currentTimeMillis())
                tahfidzDao.upsertDiskusi(prepared)

                repositoryScope.launch {
                    try {
                        val map = hashMapOf(
                            "id" to prepared.id,
                            "santri_id" to prepared.santriId,
                            "ustadz_id" to prepared.ustadzId,
                            "pengirim_role" to prepared.pengirimRole,
                            "pengirim_nama" to prepared.pengirimNama,
                            "pesan" to prepared.pesan,
                            "updated_at" to prepared.updatedAt,
                            "created_at" to prepared.createdAt
                        )
                        firestore.collection("tbl_diskusi_privat").document(prepared.id).set(map, SetOptions.merge()).await()
                        tahfidzDao.markDiskusiSynced(prepared.id)
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed syncing diskusi ${prepared.id}: ${e.message}")
                    }
                }

                Result.success(prepared)
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }

    // =========================================================================
    // 4. VALIDASI KREDENSIAL TANPA MASTER PIN / BACKDOOR
    // =========================================================================

    /**
     * Setelah verifikasi PIN berhasil, bila hash tersimpan masih legacy SHA-256, hitung ulang
     * sebagai PBKDF2 (salt yang sama) dan tandai entitas belum-sync agar hash baru ikut
     * tersinkron ke cloud. Best-effort: kegagalan upgrade tidak menggagalkan login yang sudah
     * terverifikasi; verifikasi berikutnya akan mencoba lagi.
     */
    private suspend fun upgradeLegacyPinIfNeeded(
        salt: String,
        storedPinHash: String,
        plainPin: String,
        updatePin: suspend (newHash: String) -> Unit,
        markUnsynced: suspend () -> Unit
    ) {
        val upgradedHash = TahfidzCurriculumConstants.upgradedPinHashIfLegacy(plainPin, salt, storedPinHash)
            ?: return
        runCatching {
            updatePin(upgradedHash)
            markUnsynced()
        }
    }

    /**
     * Memvalidasi PIN Ustadz secara dinamis.
     * Tidak ada backdoor hardcoded seperti "135790".
     */
    suspend fun verifyUstadzCredential(
        usernameOrNip: String,
        pinInput: String
    ): Result<UstadzEntity> = withContext(Dispatchers.IO) {
        val cleanIdentifier = usernameOrNip.trim()
        val ustadz = tahfidzDao.getUstadzByUsername(cleanIdentifier)
            ?: tahfidzDao.getUstadzByNip(cleanIdentifier)

        if (ustadz == null) {
            return@withContext Result.failure(IllegalArgumentException("Akun Ustadz '$cleanIdentifier' tidak ditemukan."))
        }

        if (!ustadz.isActive) {
            return@withContext Result.failure(IllegalStateException("Akun Ustadz sedang tidak aktif."))
        }

        // Verifikasi PIN masukan dengan perbandingan waktu konstan (PBKDF2-HMAC-SHA256 / legacy salted SHA-256)
        if (TahfidzCurriculumConstants.verifyPinWithSalt(pinInput.trim(), ustadz.salt, ustadz.pin)) {
            upgradeLegacyPinIfNeeded(
                salt = ustadz.salt,
                storedPinHash = ustadz.pin,
                plainPin = pinInput.trim(),
                updatePin = { newHash -> tahfidzDao.updateUstadzPin(ustadz.id, newHash, ustadz.salt) },
                markUnsynced = { tahfidzDao.markUstadzUnsynced(ustadz.id) }
            )
            Result.success(ustadz)
        } else {
            Result.failure(IllegalArgumentException("PIN Ustadz salah. Silakan coba kembali."))
        }
    }

    /**
     * Memvalidasi PIN Wali Santri secara dinamis.
     */
    suspend fun verifyWaliCredential(
        identifier: String,
        pinInput: String
    ): Result<Pair<WaliEntity, SantriTahfidzEntity>> = withContext(Dispatchers.IO) {
        val clean = identifier.trim()
        val wali = tahfidzDao.getWaliByNoHp(clean)
            ?: tahfidzDao.getSantriByNis(clean)?.let { santri -> tahfidzDao.getWaliBySantriId(santri.id) }

        if (wali == null) {
            return@withContext Result.failure(IllegalArgumentException("Data Wali Santri tidak ditemukan."))
        }

        if (!TahfidzCurriculumConstants.verifyPinWithSalt(pinInput.trim(), wali.salt, wali.pin)) {
            return@withContext Result.failure(IllegalArgumentException("PIN Wali Santri salah."))
        }
        upgradeLegacyPinIfNeeded(
            salt = wali.salt,
            storedPinHash = wali.pin,
            plainPin = pinInput.trim(),
            updatePin = { newHash -> tahfidzDao.updateWaliPin(wali.id, newHash, wali.salt) },
            markUnsynced = { tahfidzDao.markWaliUnsynced(wali.id) }
        )

        val santri = tahfidzDao.getSantriById(wali.santriId)
            ?: return@withContext Result.failure(IllegalStateException("Data Santri yang terhubung tidak ditemukan."))

        Result.success(Pair(wali, santri))
    }

    /**
     * Memvalidasi PIN Santri secara dinamis.
     */
    suspend fun verifySantriCredential(
        nis: String,
        pinInput: String
    ): Result<SantriTahfidzEntity> = withContext(Dispatchers.IO) {
        val cleanNis = nis.trim()
        val santri = tahfidzDao.getSantriByNis(cleanNis)
            ?: return@withContext Result.failure(IllegalArgumentException("Santri dengan NIS '$cleanNis' tidak ditemukan."))

        if (TahfidzCurriculumConstants.verifyPinWithSalt(pinInput.trim(), santri.salt, santri.pin)) {
            upgradeLegacyPinIfNeeded(
                salt = santri.salt,
                storedPinHash = santri.pin,
                plainPin = pinInput.trim(),
                updatePin = { newHash -> tahfidzDao.updateSantriPin(santri.id, newHash, santri.salt) },
                markUnsynced = { tahfidzDao.markSantriUnsynced(santri.id) }
            )
            Result.success(santri)
        } else {
            Result.failure(IllegalArgumentException("PIN Santri salah. Silakan periksa kembali."))
        }
    }

    // =========================================================================
    // 5. LOGIKA KURIKULUM & ESTIMASI KELULUSAN
    // =========================================================================

    /**
     * Menghitung estimasi kelulusan target hafalan:
     * - Santriwan: 0.5 halaman/hari.
     * - Santriwati: 0.75 halaman/hari.
     * - 1 Juz = 20 halaman Mushaf Madinah standar.
     * - Urutan Juz: Thn 1 (30 & 29), Thn 2 (1 & 2), Thn 3 (3, 4, 5).
     */
    fun calculateProjectedGraduation(santri: SantriTahfidzEntity): ProjectedGraduationInfo {
        val totalHalamanTarget = (santri.targetJuz * 20).toDouble()
        val totalHalamanSelesai = santri.totalHalaman.coerceAtLeast(0.0)
        val sisaHalaman = (totalHalamanTarget - totalHalamanSelesai).coerceAtLeast(0.0)

        val pace = if (santri.gender.equals("PUTRI", ignoreCase = true)) {
            TahfidzCurriculumConstants.PACE_SANTRIWATI
        } else {
            TahfidzCurriculumConstants.PACE_SANTRIWAN
        }

        val estimasiHari = if (pace > 0.0) {
            kotlin.math.ceil(sisaHalaman / pace).toInt()
        } else {
            0
        }

        val persentase = if (totalHalamanTarget > 0.0) {
            ((totalHalamanSelesai / totalHalamanTarget) * 100.0).coerceIn(0.0, 100.0)
        } else {
            0.0
        }

        val currentJuzEstimated = ((totalHalamanSelesai / 20.0).toInt() + 1).coerceAtMost(santri.targetJuz)
        val kurikulumJuz = TahfidzCurriculumConstants.targetJuzForYear(santri.tahunKurikulum)

        return ProjectedGraduationInfo(
            santriId = santri.id,
            totalHalamanSelesai = totalHalamanSelesai,
            totalHalamanTarget = totalHalamanTarget,
            sisaHalaman = sisaHalaman,
            paceHarian = pace,
            estimasiHariTersisa = estimasiHari,
            persentaseProgres = (persentase * 10.0).toLong() / 10.0,
            juzSedangDitempuh = currentJuzEstimated,
            daftarJuzKurikulum = kurikulumJuz
        )
    }

    // =========================================================================
    // 6. SEEDING DATA AWAL AMAN (INITIAL MOCK-FREE ACCOUNTS)
    // =========================================================================

    suspend fun seedInitialTahfidzData() = withContext(Dispatchers.IO) {
        if (!BuildConfig.DEBUG) {
            Log.i(TAG, "Skipping sample Tahfidz seeding in release build.")
            return@withContext
        }
        val existingUstadz = tahfidzDao.getUstadzByUsername("widodo")
        if (existingUstadz == null) {
            val ustadzSalt = TahfidzCurriculumConstants.generateSalt()
            val ustadz1 = UstadzEntity(
                id = "ust_001_widodo",
                nip = "198504122010011002",
                nama = "Ust. H. Widodo Al-Hafidz",
                username = "widodo",
                pin = TahfidzCurriculumConstants.hashPinWithSalt("246810", ustadzSalt), // PIN Dinamis aman
                salt = ustadzSalt,
                halaqahBinaan = "Halaqah Ula Al-Mustaqim",
                noHp = "0857-0022-0282",
                isActive = true,
                isSynced = true
            )
            tahfidzDao.upsertUstadz(ustadz1)

            val ustadzSalt2 = TahfidzCurriculumConstants.generateSalt()
            val ustadz2 = UstadzEntity(
                id = "ust_002_nova",
                nip = "199008232015022001",
                nama = "Usth. Nova Zakiyatun Niswa",
                username = "nova",
                pin = TahfidzCurriculumConstants.hashPinWithSalt("123456", ustadzSalt2),
                salt = ustadzSalt2,
                halaqahBinaan = "Halaqah Putri Wustho",
                noHp = "0881-0368-15670",
                isActive = true,
                isSynced = true
            )
            tahfidzDao.upsertUstadz(ustadz2)
        }

        val existingSantri = tahfidzDao.getSantriByNis("2024001")
        if (existingSantri == null) {
            val saltSantri1 = TahfidzCurriculumConstants.generateSalt()
            val santri1 = SantriTahfidzEntity(
                id = "san_001_fatih",
                nis = "2024001",
                nama = "Muhammad Al-Fatih",
                gender = "PUTRA",
                kelas = "Kelas 1 MTsT",
                halaqah = "Halaqah Ula Al-Mustaqim",
                targetJuz = 30,
                totalHalaman = 18.5,
                pin = TahfidzCurriculumConstants.hashPinWithSalt("112233", saltSantri1),
                salt = saltSantri1,
                tahunKurikulum = 1,
                paceHarian = TahfidzCurriculumConstants.PACE_SANTRIWAN,
                isSynced = true
            )
            tahfidzDao.upsertSantri(santri1)

            val saltWali1 = TahfidzCurriculumConstants.generateSalt()
            val wali1 = WaliEntity(
                id = "wal_001_fatih",
                santriId = santri1.id,
                namaWali = "H. Supriyadi",
                noHp = "081234567890",
                pin = TahfidzCurriculumConstants.hashPinWithSalt("556677", saltWali1),
                salt = saltWali1,
                hubungan = "Ayah Kandung",
                isSynced = true
            )
            tahfidzDao.upsertWali(wali1)

            val saltSantri2 = TahfidzCurriculumConstants.generateSalt()
            val santri2 = SantriTahfidzEntity(
                id = "san_002_aisyah",
                nis = "2024002",
                nama = "Aisyah Nur Rohmah",
                gender = "PUTRI",
                kelas = "Kelas 1 MTsT",
                halaqah = "Halaqah Putri Wustho",
                targetJuz = 30,
                totalHalaman = 26.0,
                pin = TahfidzCurriculumConstants.hashPinWithSalt("334455", saltSantri2),
                salt = saltSantri2,
                tahunKurikulum = 1,
                paceHarian = TahfidzCurriculumConstants.PACE_SANTRIWATI,
                isSynced = true
            )
            tahfidzDao.upsertSantri(santri2)

            val saltWali2 = TahfidzCurriculumConstants.generateSalt()
            val wali2 = WaliEntity(
                id = "wal_002_aisyah",
                santriId = santri2.id,
                namaWali = "Hj. Siti Aminah",
                noHp = "081398765432",
                pin = TahfidzCurriculumConstants.hashPinWithSalt("778899", saltWali2),
                salt = saltWali2,
                hubungan = "Ibu Kandung",
                isSynced = true
            )
            tahfidzDao.upsertWali(wali2)
        }
    }

    companion object {
        private const val TAG = "TahfidzRepository"

        @Volatile
        private var INSTANCE: TahfidzRepository? = null

        fun getInstance(context: Context): TahfidzRepository {
            return INSTANCE ?: synchronized(this) {
                val db = AppDatabase.getDatabase(context)
                val instance = TahfidzRepository(db.tahfidzDao())
                INSTANCE = instance
                instance
            }
        }
    }
}
