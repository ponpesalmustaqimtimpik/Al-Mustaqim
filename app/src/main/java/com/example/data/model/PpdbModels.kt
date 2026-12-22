package com.example.data.model

import java.util.UUID

/**
 * Pilihan Program Pendidikan Santri Baru di Pondok Pesantren MTsT Al-Mustaqim.
 */
enum class PpdbProgram(val title: String, val subtitle: String) {
    MTST_TAHFIDZ("MTsT + Tahfidz Intensif", "Target hafalan 30 Juz & kurikulum MTs formal"),
    MTST_REGULER("MTsT Reguler & Salafiyah", "Kurikulum MTsT terpadu dengan kitab kuning salaf"),
    TAHFIDZ_MUKIM("Tahfidz Al-Qur'an Mukim", "Fokus takhasus hafalan Al-Qur'an mukim 24 jam")
}

/**
 * Jalur Penerimaan Santri Baru.
 */
enum class PpdbTrack(val title: String, val badgeLabel: String) {
    REGULER("Jalur Reguler", "Reguler"),
    PRESTASI_TAHFIDZ("Jalur Prestasi Tahfidz (Min. 1-3 Juz)", "Prestasi Tahfidz"),
    PRESTASI_AKADEMIK("Jalur Prestasi Rapor / OSN", "Prestasi Akademik"),
    BEASISWA_YATIM("Jalur Beasiswa Yatim / Dhuafa", "Beasiswa Yatim")
}

/**
 * Gelombang Pendaftaran PPDB.
 */
enum class PpdbWave(val title: String, val period: String) {
    GELOMBANG_1("Gelombang I", "01 Des 2025 - 28 Feb 2026"),
    GELOMBANG_2("Gelombang II", "01 Mar 2026 - 31 Mei 2026")
}

/**
 * Tahapan Status Pendaftaran PPDB.
 */
enum class PpdbStatus(val label: String, val description: String) {
    MENUNGGU_VERIFIKASI("Menunggu Verifikasi", "Berkas sedang diperiksa panitia PPDB"),
    TERVERIFIKASI("Berkas Terverifikasi", "Berkas lengkap & memenuhi syarat administrasi"),
    JADWAL_TES("Jadwal Tes Seleksi", "Undangan tes wawancara & baca Al-Qur'an terbit"),
    LULUS_SELEKSI("Lulus / Diterima", "Selamat! Dinyatakan lulus seleksi santri baru"),
    TIDAK_LULUS("Tidak Lulus", "Belum memenuhi kriteria seleksi penerimaan"),
    DAFTAR_ULANG("Daftar Ulang Selesai", "Telah menyelesaikan administrasi & resmi menjadi santri aktif")
}

/**
 * Jenis Berkas Persyaratan Administrasi PPDB.
 */
enum class PpdbDocumentType(
    val code: String,
    val title: String,
    val isMandatory: Boolean,
    val description: String,
    val acceptedFormat: String
) {
    KARTU_KELUARGA(
        code = "kk",
        title = "Kartu Keluarga (KK)",
        isMandatory = true,
        description = "Scan / foto Kartu Keluarga jelas (asli / legalisir)",
        acceptedFormat = "JPG, PNG, PDF"
    ),
    AKTA_KELAHIRAN(
        code = "akta",
        title = "Akta Kelahiran",
        isMandatory = true,
        description = "Scan / foto Akta Kelahiran calon santri dari Disdukcapil",
        acceptedFormat = "JPG, PNG, PDF"
    ),
    PAS_FOTO(
        code = "foto",
        title = "Pas Foto 3x4 Santri",
        isMandatory = true,
        description = "Foto formal 3x4 santriwan/santriwati (background merah/biru)",
        acceptedFormat = "JPG, PNG"
    ),
    IJAZAH_SKL(
        code = "ijazah",
        title = "Ijazah / SKL / Rapor",
        isMandatory = true,
        description = "Surat Keterangan Lulus (SKL) SD/MI atau legalisir rapor",
        acceptedFormat = "JPG, PNG, PDF"
    ),
    SURAT_SEHAT(
        code = "sehat",
        title = "Surat Keterangan Sehat",
        isMandatory = true,
        description = "Surat keterangan sehat dokter / puskesmas (bebas penyakit menular)",
        acceptedFormat = "JPG, PNG, PDF"
    ),
    SERTIFIKAT_ATAU_SKTM(
        code = "prestasi_sktm",
        title = "Piagam Prestasi / SKTM",
        isMandatory = false,
        description = "Sertifikat tahfidz / piagam kejuaraan / SKTM untuk jalur beasiswa",
        acceptedFormat = "JPG, PNG, PDF"
    );

    companion object {
        fun fromCode(code: String): PpdbDocumentType? = entries.find { it.code.equals(code, ignoreCase = true) }
        val mandatoryTypes: List<PpdbDocumentType> get() = entries.filter { it.isMandatory }
    }
}

/**
 * Data Model Pendaftar Calon Santri Baru (PPDB).
 */
data class PpdbApplicant(
    val id: String = UUID.randomUUID().toString(),
    val registrationNumber: String, // Contoh: PPDB-2026-001
    val fullName: String,
    val nickName: String = "",
    val gender: Gender = Gender.PUTRA,
    val nisn: String = "",
    val nik: String = "",
    val birthPlace: String = "Semarang",
    val birthDate: String = "15 Jan 2013",
    val schoolOrigin: String = "",
    val chosenProgram: PpdbProgram = PpdbProgram.MTST_TAHFIDZ,
    val track: PpdbTrack = PpdbTrack.REGULER,
    val wave: PpdbWave = PpdbWave.GELOMBANG_1,
    val guardianName: String,
    val guardianRelation: String = "Ayah",
    val guardianPhone: String, // Nomor WhatsApp aktif
    val guardianJob: String = "",
    val fullAddress: String = "",
    val medicalHistory: String = "Tidak ada riwayat alergi / penyakit berat",
    val status: PpdbStatus = PpdbStatus.MENUNGGU_VERIFIKASI,
    val testSchedule: String = "",
    val testLocation: String = "Gedung Utama Ponpes Al-Mustaqim Timpik Susukan",
    val scoreQuran: Double = 0.0,
    val scoreIslamicKnowledge: Double = 0.0,
    val scoreInterview: Double = 0.0,
    val examinerNotes: String = "",
    val registrationFeePaid: Boolean = false,
    val downPaymentPaid: Long = 0L,
    val hasKk: Boolean = false,
    val hasAkta: Boolean = false,
    val hasIjazahOrSkl: Boolean = false,
    val hasPhoto: Boolean = false,
    val hasSuratSehat: Boolean = false,
    val kkUri: String = "",
    val aktaUri: String = "",
    val photoUri: String = "",
    val ijazahOrSklUri: String = "",
    val suratSehatUri: String = "",
    val sertifikatOrSktmUri: String = "",
    val isTransferredToActiveStudent: Boolean = false,
    val transferredStudentId: String? = null,
    val registeredAt: String = "",
    val updatedAtEpoch: Long = System.currentTimeMillis()
) {
    val finalSelectionScore: Double
        get() {
            val total = (scoreQuran * 0.40) + (scoreIslamicKnowledge * 0.30) + (scoreInterview * 0.30)
            return (total * 10.0).toLong() / 10.0
        }

    val isSelectionPassed: Boolean
        get() = status == PpdbStatus.LULUS_SELEKSI || status == PpdbStatus.DAFTAR_ULANG

    fun getDocumentUri(type: PpdbDocumentType): String {
        return when (type) {
            PpdbDocumentType.KARTU_KELUARGA -> kkUri
            PpdbDocumentType.AKTA_KELAHIRAN -> aktaUri
            PpdbDocumentType.PAS_FOTO -> photoUri
            PpdbDocumentType.IJAZAH_SKL -> ijazahOrSklUri
            PpdbDocumentType.SURAT_SEHAT -> suratSehatUri
            PpdbDocumentType.SERTIFIKAT_ATAU_SKTM -> sertifikatOrSktmUri
        }
    }

    fun hasDocument(type: PpdbDocumentType): Boolean {
        return getDocumentUri(type).isNotBlank() || when (type) {
            PpdbDocumentType.KARTU_KELUARGA -> hasKk
            PpdbDocumentType.AKTA_KELAHIRAN -> hasAkta
            PpdbDocumentType.PAS_FOTO -> hasPhoto
            PpdbDocumentType.IJAZAH_SKL -> hasIjazahOrSkl
            PpdbDocumentType.SURAT_SEHAT -> hasSuratSehat
            PpdbDocumentType.SERTIFIKAT_ATAU_SKTM -> sertifikatOrSktmUri.isNotBlank()
        }
    }

    val totalMandatoryDocumentsCount: Int
        get() = PpdbDocumentType.mandatoryTypes.size

    val uploadedMandatoryCount: Int
        get() = PpdbDocumentType.mandatoryTypes.count { hasDocument(it) }

    val isAllMandatoryDocumentsUploaded: Boolean
        get() = uploadedMandatoryCount >= totalMandatoryDocumentsCount

    fun withDocument(type: PpdbDocumentType, uriString: String): PpdbApplicant {
        return when (type) {
            PpdbDocumentType.KARTU_KELUARGA -> copy(
                kkUri = uriString,
                hasKk = uriString.isNotBlank() || hasKk,
                updatedAtEpoch = System.currentTimeMillis()
            )
            PpdbDocumentType.AKTA_KELAHIRAN -> copy(
                aktaUri = uriString,
                hasAkta = uriString.isNotBlank() || hasAkta,
                updatedAtEpoch = System.currentTimeMillis()
            )
            PpdbDocumentType.PAS_FOTO -> copy(
                photoUri = uriString,
                hasPhoto = uriString.isNotBlank() || hasPhoto,
                updatedAtEpoch = System.currentTimeMillis()
            )
            PpdbDocumentType.IJAZAH_SKL -> copy(
                ijazahOrSklUri = uriString,
                hasIjazahOrSkl = uriString.isNotBlank() || hasIjazahOrSkl,
                updatedAtEpoch = System.currentTimeMillis()
            )
            PpdbDocumentType.SURAT_SEHAT -> copy(
                suratSehatUri = uriString,
                hasSuratSehat = uriString.isNotBlank() || hasSuratSehat,
                updatedAtEpoch = System.currentTimeMillis()
            )
            PpdbDocumentType.SERTIFIKAT_ATAU_SKTM -> copy(
                sertifikatOrSktmUri = uriString,
                updatedAtEpoch = System.currentTimeMillis()
            )
        }
    }
}

/**
 * Ringkasan Statistik PPDB untuk Dashboard Panitia.
 */
data class PpdbStatisticSummary(
    val totalApplicants: Int = 0,
    val putraCount: Int = 0,
    val putriCount: Int = 0,
    val verifiedCount: Int = 0,
    val testScheduledCount: Int = 0,
    val passedCount: Int = 0,
    val enrolledCount: Int = 0,
    val pendingVerificationCount: Int = 0
)

/**
 * Item Rincian Biaya Pendidikan Masuk Pesantren Al-Mustaqim.
 */
data class PpdbFeeItem(
    val title: String,
    val amountPutra: Long,
    val amountPutri: Long,
    val description: String
)

/**
 * Kategori Kontak PPDB Al-Mustaqim.
 */
enum class PpdbContactCategory(val title: String, val subtitle: String) {
    PENGURUS_PESANTREN("Pengurus & Pengasuh Pesantren", "Pimpinan pondok & pengasuhan santri mukim"),
    PANITIA_PPDB("Panitia Penerimaan Santri Baru", "Pendaftaran, berkas, jadwal tes & seleksi"),
    LAYANAN_EMAIL("Layanan Email & Surat Resmi", "Surat digital, SKTM & administrasi dokumen"),
    KANTOR_SEKRETARIAT("Kantor Sekretariat & Alamat", "Kunjungan langsung, survei pondok & formulir fisik")
}

/**
 * Data Model Contact Person / Narahubung PPDB.
 */
data class PpdbContactPerson(
    val name: String,
    val roleOrTitle: String,
    val category: PpdbContactCategory,
    val phone: String = "",
    val email: String = "",
    val description: String = "",
    val isPrimaryForWhatsApp: Boolean = false
)
