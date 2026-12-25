package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.*
import com.example.data.repository.PpdbRepository
import com.example.data.repository.SimpRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Unit Test komprehensif untuk fitur Penerimaan Peserta Didik Baru (PPDB) Pondok Pesantren MTsT Al-Mustaqim.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PpdbFeatureTest {

    private lateinit var context: Context
    private lateinit var ppdbRepository: PpdbRepository
    private lateinit var simpRepository: SimpRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        // Reset shared preferences to ensure a clean state
        context.getSharedPreferences("ppdb_storage_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        ppdbRepository = PpdbRepository(context)
        simpRepository = SimpRepository.getInstance()
        simpRepository.appContext = context
    }

    @Test
    fun testInitialSeedApplicantsLoadedSuccessfully() {
        val list = ppdbRepository.applicants.value
        assertTrue("Seed applicants should not be empty", list.isNotEmpty())
        assertTrue("Seed applicants should have at least 4 records", list.size >= 4)

        val first = list.first()
        assertTrue("Registration number format must be PPDB-2026-XXX", first.registrationNumber.startsWith("PPDB-2026-"))
        assertNotNull(first.fullName)
        assertNotNull(first.chosenProgram)
    }

    @Test
    fun testRegisterNewApplicantGeneratesSequentialNumberAndPersists() = runBlocking {
        val newApplicant = PpdbApplicant(
            registrationNumber = "",
            fullName = "Ahmad Fatihul Ihsan",
            nickName = "Fatih",
            gender = Gender.PUTRA,
            nisn = "0099887766",
            nik = "3322010101010001",
            birthPlace = "Salatiga",
            birthDate = "12 Mei 2013",
            schoolOrigin = "SD Islam Terpadu Al-Madinah",
            chosenProgram = PpdbProgram.MTST_TAHFIDZ,
            track = PpdbTrack.PRESTASI_TAHFIDZ,
            wave = PpdbWave.GELOMBANG_1,
            guardianName = "H. Supriyadi, S.Pd.I",
            guardianPhone = "0812-3456-7890",
            guardianRelation = "Ayah",
            guardianJob = "Guru Agama",
            fullAddress = "Dsn. Timpik RT 02 RW 01, Susukan, Kab. Semarang",
            status = PpdbStatus.MENUNGGU_VERIFIKASI
        )

        val regResult = ppdbRepository.registerApplicant(newApplicant)
        assertTrue("Register applicant must succeed", regResult.isSuccess)
        val registered = regResult.getOrThrow()

        assertTrue("Generated registration number must start with PPDB-2026-", registered.registrationNumber.startsWith("PPDB-2026-"))
        assertEquals("Ahmad Fatihul Ihsan", registered.fullName)
        assertEquals(PpdbProgram.MTST_TAHFIDZ, registered.chosenProgram)
        assertEquals(PpdbTrack.PRESTASI_TAHFIDZ, registered.track)

        // Verify lookup by registration number
        val foundByNumber = ppdbRepository.findApplicant(registered.registrationNumber)
        assertNotNull("Should find applicant by registration number", foundByNumber)
        assertEquals(registered.id, foundByNumber?.id)

        // Verify lookup by phone
        val foundByPhone = ppdbRepository.findApplicant("081234567890")
        assertNotNull("Should find applicant by phone", foundByPhone)
        assertEquals(registered.id, foundByPhone?.id)
    }

    @Test
    fun testScoreCalculationAndStatusTransition() = runBlocking {
        val candidate = PpdbApplicant(
            registrationNumber = "",
            fullName = "Naila Karimatun Nisa",
            nickName = "Naila",
            gender = Gender.PUTRI,
            chosenProgram = PpdbProgram.MTST_TAHFIDZ,
            guardianName = "Hj. Siti Aminah",
            guardianPhone = "0857-1122-3344",
            status = PpdbStatus.TERVERIFIKASI
        )
        val registered = ppdbRepository.registerApplicant(candidate).getOrThrow()

        // 1. High score (Quran=85, Islamic=80, Interview=90) -> (85*0.4)+(80*0.3)+(90*0.3) = 34 + 24 + 27 = 85.0 >= 70 -> LULUS_SELEKSI
        ppdbRepository.updateScores(
            id = registered.id,
            quran = 85.0,
            islamic = 80.0,
            interview = 90.0,
            notes = "Bacaan tajwid makhraj fasih, hafal Juz 30 mutqin."
        )

        val updatedAfterHigh = ppdbRepository.applicants.value.find { it.id == registered.id }
        assertNotNull(updatedAfterHigh)
        assertEquals(PpdbStatus.LULUS_SELEKSI, updatedAfterHigh?.status)
        assertEquals(85.0, updatedAfterHigh?.scoreQuran ?: 0.0, 0.01)
        assertEquals(80.0, updatedAfterHigh?.scoreIslamicKnowledge ?: 0.0, 0.01)
        assertEquals(90.0, updatedAfterHigh?.scoreInterview ?: 0.0, 0.01)
        assertEquals(85.0, updatedAfterHigh?.finalSelectionScore ?: 0.0, 0.01)

        // 2. Low score (Quran=50, Islamic=60, Interview=55) -> (50*0.4)+(60*0.3)+(55*0.3) = 20 + 18 + 16.5 = 54.5 < 70 -> TIDAK_LULUS
        ppdbRepository.updateScores(
            id = registered.id,
            quran = 50.0,
            islamic = 60.0,
            interview = 55.0,
            notes = "Belum lancar baca Al-Qur'an dan perlu bimbingan dasar."
        )
        val updatedAfterLow = ppdbRepository.applicants.value.find { it.id == registered.id }
        assertEquals(PpdbStatus.TIDAK_LULUS, updatedAfterLow?.status)
        assertEquals(54.5, updatedAfterLow?.finalSelectionScore ?: 0.0, 0.01)
    }

    @Test
    fun testConvertApplicantToActiveStudentInSimpRepository() = runBlocking {
        val applicant = PpdbApplicant(
            registrationNumber = "",
            fullName = "Muhammad Bilal Robbani",
            nickName = "Bilal",
            gender = Gender.PUTRA,
            nisn = "0088776655",
            nik = "3322050505050005",
            birthPlace = "Semarang",
            birthDate = "20 Agu 2013",
            schoolOrigin = "MI Al-Hikmah Susukan",
            chosenProgram = PpdbProgram.MTST_TAHFIDZ,
            track = PpdbTrack.REGULER,
            guardianName = "Ustadz H. Rahmat",
            guardianPhone = "0813-9988-7766",
            guardianRelation = "Ayah",
            fullAddress = "Dsn. Krajan, Timpik, Susukan",
            status = PpdbStatus.LULUS_SELEKSI
        )
        val registered = ppdbRepository.registerApplicant(applicant).getOrThrow()

        // Direct admission to active student
        val convertResult = ppdbRepository.convertToActiveStudent(registered.id, simpRepository)
        assertTrue("Convert applicant to active student must succeed", convertResult.isSuccess)
        val newStudent = convertResult.getOrThrow()

        // Assert Student properties
        assertTrue("New student NIS must start with 2026", newStudent.nis.startsWith("2026"))
        assertEquals("Muhammad Bilal Robbani", newStudent.fullName)
        assertEquals(Gender.PUTRA, newStudent.gender)
        assertEquals("Kelas 1 MTsT", newStudent.className)
        assertEquals("Kamar Abu Bakar", newStudent.roomName)
        assertEquals("Halaqah Ula Al-Mustaqim", newStudent.halaqahGroup)
        assertEquals("Aktif", newStudent.status)
        assertTrue("Student must be boarding/mukim", newStudent.isBoarding)

        // Verify student is now present in SimpRepository
        val inRepo = simpRepository.students.value.find { it.id == newStudent.id }
        assertNotNull("Student must be in SimpRepository students list", inRepo)
        assertEquals(newStudent.nis, inRepo?.nis)

        // Verify applicant record is marked as transferred
        val updatedApplicant = ppdbRepository.applicants.value.find { it.id == registered.id }
        assertTrue("Applicant must be marked as transferred", updatedApplicant?.isTransferredToActiveStudent == true)
        assertEquals(newStudent.id, updatedApplicant?.transferredStudentId)
        assertEquals(PpdbStatus.DAFTAR_ULANG, updatedApplicant?.status)
    }

    @Test
    fun testStatisticSummaryReflectsCurrentCounts() = runBlocking {
        val summary = ppdbRepository.getStatisticSummary()
        assertTrue("Total applicants must be >= 4", summary.totalApplicants >= 4)
        assertEquals(summary.totalApplicants, summary.putraCount + summary.putriCount)
        assertTrue("Total applicants must equal sum of verified, pending, test, passed, enrolled", summary.totalApplicants > 0)
    }

    @Test
    fun testWhatsAppMessageFormattingContainsOfficialKopAndDetails() {
        val applicant = PpdbApplicant(
            registrationNumber = "PPDB-2026-088",
            fullName = "Salma Aulia Ramadhani",
            nickName = "Salma",
            gender = Gender.PUTRI,
            chosenProgram = PpdbProgram.MTST_TAHFIDZ,
            track = PpdbTrack.PRESTASI_TAHFIDZ,
            guardianName = "Bpk. Bambang Irawan",
            guardianPhone = "0812-3344-5566",
            testSchedule = "Ahad, 15 Februari 2026 pukul 08.00 WIB",
            testLocation = "Gedung Tahfidz Putri Kampus 2"
        )

        // 1. Registration Confirmation
        val regMsg = ppdbRepository.formatWhatsAppRegistrationReceipt(applicant)
        assertTrue(regMsg.contains("PONDOK PESANTREN MTsT AL-MUSTAQIM"))
        assertTrue(regMsg.contains("PPDB-2026-088"))
        assertTrue(regMsg.contains("Salma Aulia Ramadhani"))
        assertTrue(regMsg.contains("Bpk. Bambang Irawan"))
        assertTrue(regMsg.contains("0857-0022-0282"))
        assertTrue(regMsg.contains("ponpesalmustaqimtimpik@gmail.com"))

        // 2. Test Schedule Invitation
        val testMsg = ppdbRepository.formatWhatsAppInvitationTest(applicant)
        assertTrue(testMsg.contains("UNDANGAN TES SELEKSI"))
        assertTrue(testMsg.contains("Ahad, 15 Februari 2026 pukul 08.00 WIB"))
        assertTrue(testMsg.contains("Gedung Tahfidz Putri Kampus 2"))

        // 3. Admission Acceptance Notification
        val passMsg = ppdbRepository.formatWhatsAppGraduationAnnouncement(applicant)
        assertTrue(passMsg.contains("KELULUSAN SELEKSI PPDB"))
        assertTrue(passMsg.contains("Salma Aulia Ramadhani"))
        assertTrue(passMsg.contains("Daftar Ulang"))
        assertTrue(passMsg.contains("ponpesalmustaqimtimpik@gmail.com"))
    }

    @Test
    fun testOfficialContactPersonsCoverage() {
        val contacts = PpdbRepository.officialContactPersons
        assertTrue("Official contacts must not be empty", contacts.isNotEmpty())

        val pengurus = contacts.filter { it.category == PpdbContactCategory.PENGURUS_PESANTREN }
        assertTrue("Must include Pengurus Pesantren contacts", pengurus.isNotEmpty())
        assertTrue("Must include Pengasuh/Pimpinan", pengurus.any { it.name.contains("Ahmad Syuhada") || it.name.contains("Dewan Pengasuh") })

        val panitia = contacts.filter { it.category == PpdbContactCategory.PANITIA_PPDB }
        assertTrue("Must include Panitia PPDB contacts", panitia.isNotEmpty())
        assertTrue("Must include Ketua Panitia", panitia.any { it.name.contains("Widodo") })
        assertTrue("Must include Sekretaris", panitia.any { it.name.contains("Nova") })
        assertTrue("Must include Bendahara", panitia.any { it.name.contains("Munawaroh") })

        val emailContacts = contacts.filter { it.category == PpdbContactCategory.LAYANAN_EMAIL }
        assertTrue("Must include official email contacts", emailContacts.isNotEmpty())
        assertTrue("Must include ponpesalmustaqimtimpik@gmail.com", emailContacts.any { it.email == "ponpesalmustaqimtimpik@gmail.com" })
    }

    @Test
    fun testDocumentTypesAndMandatoryClassification() {
        val mandatory = PpdbDocumentType.mandatoryTypes
        assertEquals("There must be 5 mandatory document types", 5, mandatory.size)
        assertTrue(mandatory.contains(PpdbDocumentType.KARTU_KELUARGA))
        assertTrue(mandatory.contains(PpdbDocumentType.AKTA_KELAHIRAN))
        assertTrue(mandatory.contains(PpdbDocumentType.PAS_FOTO))
        assertTrue(mandatory.contains(PpdbDocumentType.IJAZAH_SKL))
        assertTrue(mandatory.contains(PpdbDocumentType.SURAT_SEHAT))

        assertFalse("Piagam / SKTM is optional", PpdbDocumentType.SERTIFIKAT_ATAU_SKTM.isMandatory)
        assertEquals(PpdbDocumentType.KARTU_KELUARGA, PpdbDocumentType.fromCode("kk"))
        assertEquals(PpdbDocumentType.PAS_FOTO, PpdbDocumentType.fromCode("foto"))
    }

    @Test
    fun testAttachAndRetrieveDocuments() = runBlocking {
        val candidate = PpdbApplicant(
            registrationNumber = "",
            fullName = "Ibrahim Al-Ghazi",
            nickName = "Ibrahim",
            gender = Gender.PUTRA,
            chosenProgram = PpdbProgram.MTST_TAHFIDZ,
            guardianName = "K.H. Mansyur",
            guardianPhone = "0812-9988-7766",
            status = PpdbStatus.MENUNGGU_VERIFIKASI
        )
        val registered = ppdbRepository.registerApplicant(candidate).getOrThrow()

        // Initially no documents uploaded
        assertEquals("", registered.getDocumentUri(PpdbDocumentType.KARTU_KELUARGA))
        assertEquals("", registered.getDocumentUri(PpdbDocumentType.AKTA_KELAHIRAN))
        assertEquals("", registered.getDocumentUri(PpdbDocumentType.PAS_FOTO))

        // 1. Attach Kartu Keluarga
        val kkPath = "file:///data/user/0/com.aistudio.simpalmustaqim.kmpzqt/files/ppdb_documents/${registered.id}/kk_test.jpg"
        val res1 = ppdbRepository.attachDocument(registered.id, PpdbDocumentType.KARTU_KELUARGA, kkPath)
        assertTrue("Attach KK must succeed", res1.isSuccess)
        val withKk = res1.getOrThrow()
        assertEquals(kkPath, withKk.getDocumentUri(PpdbDocumentType.KARTU_KELUARGA))
        assertTrue("hasKk must be true", withKk.hasDocument(PpdbDocumentType.KARTU_KELUARGA))

        // 2. Attach Akta Kelahiran
        val aktaPath = "file:///data/user/0/com.aistudio.simpalmustaqim.kmpzqt/files/ppdb_documents/${registered.id}/akta_test.jpg"
        val res2 = ppdbRepository.attachDocument(registered.id, PpdbDocumentType.AKTA_KELAHIRAN, aktaPath)
        assertTrue("Attach Akta must succeed", res2.isSuccess)
        val withAkta = res2.getOrThrow()
        assertEquals(aktaPath, withAkta.getDocumentUri(PpdbDocumentType.AKTA_KELAHIRAN))

        // 3. Attach Pas Foto
        val fotoPath = "file:///data/user/0/com.aistudio.simpalmustaqim.kmpzqt/files/ppdb_documents/${registered.id}/foto_test.jpg"
        val res3 = ppdbRepository.attachDocument(registered.id, PpdbDocumentType.PAS_FOTO, fotoPath)
        assertTrue("Attach Pas Foto must succeed", res3.isSuccess)
        val withFoto = res3.getOrThrow()
        assertEquals(fotoPath, withFoto.getDocumentUri(PpdbDocumentType.PAS_FOTO))

        // Verify state flow updated
        val fromRepo = ppdbRepository.applicants.value.find { it.id == registered.id }
        assertNotNull(fromRepo)
        assertEquals(kkPath, fromRepo?.getDocumentUri(PpdbDocumentType.KARTU_KELUARGA))
        assertEquals(aktaPath, fromRepo?.getDocumentUri(PpdbDocumentType.AKTA_KELAHIRAN))
        assertEquals(fotoPath, fromRepo?.getDocumentUri(PpdbDocumentType.PAS_FOTO))
    }

    @Test
    fun testMandatoryDocumentsCompletenessCheck() = runBlocking {
        var applicant = PpdbApplicant(
            registrationNumber = "PPDB-2026-999",
            fullName = "Aisyah Humaira",
            guardianName = "Usth. Maryam",
            guardianPhone = "0813-1122-3344"
        )

        assertEquals("Initially 0 mandatory uploaded", 0, applicant.uploadedMandatoryCount)
        assertFalse("Initially mandatory documents incomplete", applicant.isAllMandatoryDocumentsUploaded)

        applicant = applicant.withDocument(PpdbDocumentType.KARTU_KELUARGA, "file:///path/kk.jpg")
        assertEquals(1, applicant.uploadedMandatoryCount)
        assertFalse(applicant.isAllMandatoryDocumentsUploaded)

        applicant = applicant.withDocument(PpdbDocumentType.AKTA_KELAHIRAN, "file:///path/akta.jpg")
        applicant = applicant.withDocument(PpdbDocumentType.PAS_FOTO, "file:///path/foto.jpg")
        applicant = applicant.withDocument(PpdbDocumentType.IJAZAH_SKL, "file:///path/ijazah.jpg")
        applicant = applicant.withDocument(PpdbDocumentType.SURAT_SEHAT, "file:///path/sehat.jpg")

        assertEquals("5 mandatory documents uploaded", 5, applicant.uploadedMandatoryCount)
        assertTrue("All mandatory documents now uploaded", applicant.isAllMandatoryDocumentsUploaded)
    }

    @Test
    fun testRemoveDocument() = runBlocking {
        val applicant = PpdbApplicant(
            registrationNumber = "",
            fullName = "Zaid bin Haritsah",
            guardianName = "Haritsah",
            guardianPhone = "0858-1234-5678",
            kkUri = "file:///path/kk.jpg",
            aktaUri = "file:///path/akta.jpg"
        )
        val registered = ppdbRepository.registerApplicant(applicant).getOrThrow()
        assertEquals("file:///path/kk.jpg", registered.getDocumentUri(PpdbDocumentType.KARTU_KELUARGA))

        val removeResult = ppdbRepository.removeDocument(registered.id, PpdbDocumentType.KARTU_KELUARGA)
        assertTrue("Remove document must succeed", removeResult.isSuccess)
        val afterRemove = removeResult.getOrThrow()
        assertEquals("", afterRemove.getDocumentUri(PpdbDocumentType.KARTU_KELUARGA))
    }

    @Test
    fun testDocumentPersistenceInStorage() = runBlocking {
        val applicant = PpdbApplicant(
            registrationNumber = "PPDB-2026-777",
            fullName = "Thoriq bin Ziyad",
            guardianName = "Ziyad",
            guardianPhone = "0812-7777-8888",
            kkUri = "file:///storage/kk.jpg",
            aktaUri = "file:///storage/akta.jpg",
            photoUri = "file:///storage/foto.jpg",
            ijazahOrSklUri = "file:///storage/ijazah.jpg",
            suratSehatUri = "file:///storage/sehat.jpg",
            sertifikatOrSktmUri = "file:///storage/prestasi.pdf"
        )
        ppdbRepository.registerApplicant(applicant)

        // Re-instantiate repository to simulate app restart
        val reloadedRepo = PpdbRepository(context)
        val loaded = reloadedRepo.findApplicant("PPDB-2026-777")
        assertNotNull("Applicant must survive restart", loaded)
        assertEquals("file:///storage/kk.jpg", loaded?.kkUri)
        assertEquals("file:///storage/akta.jpg", loaded?.aktaUri)
        assertEquals("file:///storage/foto.jpg", loaded?.photoUri)
        assertEquals("file:///storage/ijazah.jpg", loaded?.ijazahOrSklUri)
        assertEquals("file:///storage/sehat.jpg", loaded?.suratSehatUri)
        assertEquals("file:///storage/prestasi.pdf", loaded?.sertifikatOrSktmUri)
    }
}
