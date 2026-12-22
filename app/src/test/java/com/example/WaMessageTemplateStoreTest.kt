package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.Gender
import com.example.data.model.Invoice
import com.example.data.model.InvoiceStatus
import com.example.data.model.PocketMoneyControlPolicyConfig
import com.example.data.model.ScheduledDeductionScheme
import com.example.data.model.Student
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.SimpRepository
import com.example.service.PocketMoneyNotificationService
import com.example.service.PocketMoneyNotificationType
import com.example.ui.components.CustomWaTemplate
import com.example.ui.components.WaMessageTemplateStore
import com.example.ui.components.WaNotificationCategory
import com.example.ui.components.buildDefaultWaTemplate
import com.example.ui.components.buildPolitePesantrenWhatsAppMessage
import com.example.ui.components.renderWaMessageTemplate
import com.example.util.PhoneValidationStatus
import com.example.util.WhatsAppIntentDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Unit test untuk editor naskah WA & penyimpanan template kustom.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WaMessageTemplateStoreTest {

    private val sampleStudent = Student(
        id = "st_test_1",
        nis = "2026.01.099",
        nisn = "0099112233",
        fullName = "Muhammad Zidan Al-Mubarak",
        nickName = "Zidan",
        gender = Gender.PUTRA,
        birthPlaceDate = "Semarang, 10 Jan 2011",
        address = "Susukan, Semarang",
        className = "Kelas 2 Wustho",
        roomName = "Asrama Al-Falah 2",
        halaqahGroup = "Halaqah B",
        guardianId = "grd_1",
        guardianName = "H. Ahmad Fauzi",
        guardianPhone = "081234567890",
        guardianRelation = "Ayah",
        entryYear = "2026"
    )

    private val sampleInvoice = Invoice(
        id = "inv_1",
        invoiceNumber = "INV-202611-001",
        studentId = sampleStudent.id,
        studentName = sampleStudent.fullName,
        guardianName = sampleStudent.guardianName,
        title = "Syahriyah November 2026",
        category = "Syahriah Bulanan",
        amount = 452_000L,
        paidAmount = 100_000L,
        dueDate = "10 Nov 2026",
        createdAt = "01 Nov 2026",
        status = InvoiceStatus.BELUM_LUNAS
    )

    @Test
    fun all15CategoriesRenderDefaultTemplatesWithoutLeftoverPlaceholders() {
        assertEquals(15, WaNotificationCategory.entries.size)
        WaNotificationCategory.entries.forEach { category ->
            val rendered = buildPolitePesantrenWhatsAppMessage(
                category = category,
                student = sampleStudent,
                walletBalance = 75_000L,
                unpaidInvoice = sampleInvoice,
                topicOrSchedule = "Agenda Test ${category.id}",
                studentUpdate = "",
                additionalNote = ""
            )
            when (category) {
                WaNotificationCategory.POCKET_MONEY_WEEKLY_SCHEDULE -> {
                    assertTrue("Harus berisi nama santri untuk ${category.id}", rendered.contains(sampleStudent.fullName))
                    assertTrue("Harus berisi NIS untuk ${category.id}", rendered.contains(sampleStudent.nis))
                    assertTrue("Harus berisi nama kamar untuk ${category.id}", rendered.contains(sampleStudent.roomName))
                    assertFalse(
                        "Tidak boleh ada placeholder kurung siku tersisa untuk ${category.id}",
                        rendered.contains("[NAMA_SANTRI]") || rendered.contains("[LIMIT_MINGGUAN]") ||
                            rendered.contains("[LIMIT_HARIAN]") || rendered.contains("[STATUS_LIMIT_WALI]") ||
                            rendered.contains("[SISA_SALDO]") || rendered.contains("[TANGGAL_UPDATE]")
                    )
                }
                WaNotificationCategory.MAKLUMAT_IMTIHAN_SANTRI -> {
                    assertTrue("Harus berisi judul Maklumat Resmi", rendered.contains("MAKLUMAT RESMI PONDOK PESANTREN AL-MUSTAQIM TIMPIK"))
                    assertTrue("Harus berisi info Imtihan Semester", rendered.contains("Imtihan Semester Madrasah Diniyah"))
                    assertTrue("Harus berisi Hari / Tanggal", rendered.contains("• *Hari / Tanggal:*"))
                    assertTrue("Harus berisi Waktu Pelaksanaan", rendered.contains("• *Waktu Pelaksanaan:*"))
                    assertTrue("Harus berisi Materi Ujian", rendered.contains("• *Materi Ujian:*"))
                    assertFalse(
                        "Tidak boleh ada placeholder kurung siku tersisa untuk ${category.id}",
                        rendered.contains("[NAMA_SANTRI]") || rendered.contains("[KELAS]") ||
                            rendered.contains("[KAMAR]") || rendered.contains("[JADWAL_IMTIHAN]") ||
                            rendered.contains("[WAKTU_IMTIHAN]") || rendered.contains("[MATERI_UJIAN]")
                    )
                }
                else -> {
                    assertTrue("Harus berisi nama santri untuk ${category.id}", rendered.contains(sampleStudent.fullName))
                    assertTrue("Harus berisi nama wali untuk ${category.id}", rendered.contains(sampleStudent.guardianName))
                }
            }
            assertFalse("Tidak boleh ada token tersisa untuk ${category.id}", rendered.contains("{wali}") || rendered.contains("{santri}") || rendered.contains("{catatan}"))
        }
    }

    @Test
    fun maklumatImtihanSantriTemplateRendersDefaultsAndCustomScheduleOrSubjects() {
        assertEquals("Maklumat Kabar Santri & Info Imtihan", WaNotificationCategory.MAKLUMAT_IMTIHAN_SANTRI.title)

        val defaultRendered = WaMessageTemplateStore.formatMaklumatImtihanWhatsAppMessage(
            student = sampleStudent
        )
        assertTrue(defaultRendered.contains("*MAKLUMAT RESMI PONDOK PESANTREN AL-MUSTAQIM TIMPIK*"))
        assertTrue(defaultRendered.contains("*Evaluasi Pembelajaran / Imtihan Semester Madrasah Diniyah*"))
        assertTrue(defaultRendered.contains("• *Hari / Tanggal:* Senin – Jumat, 7 – 11 Desember 2026"))
        assertTrue(defaultRendered.contains("• *Waktu Pelaksanaan:* Ba'da Ashar & Ba'da Isya' _(Rabu malam Kamis Qoriah)_"))
        assertTrue(defaultRendered.contains("• *Materi Ujian:* Kitab Kuning sesuai tingkatan kelas masing-masing"))
        assertTrue(defaultRendered.contains("*Dewan Pengurus*"))
        assertTrue(defaultRendered.contains("*Pondok Pesantren Al-Mustaqim Timpik*"))
        assertFalse(defaultRendered.contains("["))
        assertFalse(defaultRendered.contains("]"))

        val customRendered = WaMessageTemplateStore.formatMaklumatImtihanWhatsAppMessage(
            student = sampleStudent,
            imtihanSchedule = "Senin – Kamis, 14 – 17 Desember 2026",
            imtihanTime = "Pukul 08.00 – 11.00 WIB",
            imtihanSubjects = "Nahwu Jurumiyah, Fiqih Fathul Qorib, & Tahfidz Juz 30"
        )
        assertTrue(customRendered.contains("• *Hari / Tanggal:* Senin – Kamis, 14 – 17 Desember 2026"))
        assertTrue(customRendered.contains("• *Waktu Pelaksanaan:* Pukul 08.00 – 11.00 WIB"))
        assertTrue(customRendered.contains("• *Materi Ujian:* Nahwu Jurumiyah, Fiqih Fathul Qorib, & Tahfidz Juz 30"))

        val context: Context = ApplicationProvider.getApplicationContext()
        WaMessageTemplateStore.saveImtihanDetails(
            context = context,
            schedule = "Selasa – Sabtu, 20 – 24 Januari 2027",
            time = "Ba'da Maghrib & Ba'da Subuh",
            subjects = "Kitab Kuning Pilihan"
        )
        val persistedRendered = WaMessageTemplateStore.formatMaklumatImtihanWhatsAppMessage(
            student = sampleStudent,
            context = context
        )
        assertTrue(persistedRendered.contains("• *Hari / Tanggal:* Selasa – Sabtu, 20 – 24 Januari 2027"))
        assertTrue(persistedRendered.contains("• *Waktu Pelaksanaan:* Ba'da Maghrib & Ba'da Subuh"))
        assertTrue(persistedRendered.contains("• *Materi Ujian:* Kitab Kuning Pilihan"))
        WaMessageTemplateStore.resetImtihanDetails(context)
    }

    @Test
    fun whatsAppIntentDispatcherNormalizesIndonesianPhonesAndValidatesInvalidOrEmptyInputs() {
        // 08... -> 628...
        assertEquals("6281234567890", WhatsAppIntentDispatcher.normalizePhoneNumber("0812-3456-7890"))
        assertEquals("6281234567890", WhatsAppIntentDispatcher.normalizePhoneNumber("+62 812 3456 7890"))
        assertEquals("6281234567890", WhatsAppIntentDispatcher.normalizePhoneNumber("006281234567890"))
        assertEquals("6281234567890", WhatsAppIntentDispatcher.normalizePhoneNumber("81234567890"))
        assertEquals("", WhatsAppIntentDispatcher.normalizePhoneNumber(""))

        val validResult = WhatsAppIntentDispatcher.validatePhoneNumber("0812-3456-7890")
        assertTrue(validResult.isValid)
        assertEquals(PhoneValidationStatus.VALID, validResult.status)
        assertEquals("6281234567890", validResult.normalizedPhone)

        val emptyResult = WhatsAppIntentDispatcher.validatePhoneNumber("   ")
        assertFalse(emptyResult.isValid)
        assertEquals(PhoneValidationStatus.EMPTY, emptyResult.status)
        assertTrue(emptyResult.warningTitle.isNotBlank())
        assertTrue(emptyResult.warningMessage.isNotBlank())

        val invalidResult = WhatsAppIntentDispatcher.validatePhoneNumber("0812")
        assertFalse(invalidResult.isValid)
        assertEquals(PhoneValidationStatus.INVALID_FORMAT, invalidResult.status)
        assertTrue(invalidResult.warningTitle.isNotBlank())
        assertTrue(invalidResult.warningMessage.contains("0812"))

        val urlWithPhone = WhatsAppIntentDispatcher.buildWhatsAppUrl("0812-3456-7890", "Assalamu'alaikum")
        assertTrue(urlWithPhone.startsWith("https://api.whatsapp.com/send?phone=6281234567890&text="))
    }

    @Test
    fun customUserEditedTemplateReplacesDynamicPlaceholdersPerStudent() {
        val customTemplate = "Assalamu'alaikum Bapak/Ibu {wali}, ananda {santri} ({kelas} - {asrama}) memiliki saldo {saldo} dan tagihan {tagihan}. Info: {topik}{catatan}"
        val rendered = renderWaMessageTemplate(
            template = customTemplate,
            category = WaNotificationCategory.PENGUMUMAN_UMUM,
            student = sampleStudent,
            walletBalance = 50_000L,
            unpaidInvoice = sampleInvoice,
            topicOrSchedule = "Haul Akbar Ahad Depan",
            additionalNote = "Harap hadir pukul 08.00 WIB"
        )

        assertTrue(rendered.contains("H. Ahmad Fauzi"))
        assertTrue(rendered.contains("Muhammad Zidan Al-Mubarak"))
        assertTrue(rendered.contains("Kelas 2 Wustho - Asrama Al-Falah 2"))
        assertTrue(rendered.contains("Haul Akbar Ahad Depan"))
        assertTrue(rendered.contains("Harap hadir pukul 08.00 WIB"))
        assertTrue(rendered.contains("50.000"))
        assertTrue(rendered.contains("352.000"))
    }

    @Test
    fun plainCustomEditedTextWithoutPlaceholdersPreservedVerbatim() {
        val plainText = "Pengumuman mendadak: Besok libur ro'an bersama pukul 07.00 WIB."
        val rendered = renderWaMessageTemplate(
            template = plainText,
            category = WaNotificationCategory.KEGIATAN,
            student = sampleStudent,
            walletBalance = 0L,
            unpaidInvoice = null,
            topicOrSchedule = "Diabaikan"
        )
        assertEquals(plainText, rendered)
    }

    @Test
    fun defaultTemplateIncludesEditableHeaderAndFooter() {
        val tpl = buildDefaultWaTemplate(WaNotificationCategory.PERILAKU_MENYIMPANG)
        assertTrue(tpl.contains("{wali}"))
        assertTrue(tpl.contains("{santri}"))
        assertTrue(tpl.contains("{kabar}"))
        assertTrue(tpl.contains("Ta'zir Mendidik"))
    }

    @Test
    fun namedTemplatesJsonRoundTripPreservesContent() {
        val list = listOf(
            CustomWaTemplate(id = "tpl_1", name = "Undangan Haul", content = "Assalamu'alaikum {wali}", updatedAt = 12345L)
        )
        val json = WaMessageTemplateStore.serializeNamedTemplatesJson(list)
        val parsed = WaMessageTemplateStore.parseNamedTemplatesJson(json)
        assertEquals(1, parsed.size)
        assertEquals("Undangan Haul", parsed.first().name)
        assertEquals("Assalamu'alaikum {wali}", parsed.first().content)
    }

    @Test
    fun storePersistsCategoryAndNamedCustomTemplates() {
        val context: Context = ApplicationProvider.getApplicationContext()

        // 1. Save and reset per-category custom template
        WaMessageTemplateStore.saveCategoryTemplate(
            context,
            WaNotificationCategory.SAMBANGAN,
            "Salam hormat {wali}, jadwal sambangan ananda {santri}: {topik}"
        )
        assertEquals(
            "Salam hormat {wali}, jadwal sambangan ananda {santri}: {topik}",
            WaMessageTemplateStore.getCategoryTemplate(context, WaNotificationCategory.SAMBANGAN)
        )
        assertTrue(WaMessageTemplateStore.getCustomizedCategoryIds(context).contains(WaNotificationCategory.SAMBANGAN.id))

        WaMessageTemplateStore.resetCategoryTemplate(context, WaNotificationCategory.SAMBANGAN)
        assertNull(WaMessageTemplateStore.getCategoryTemplate(context, WaNotificationCategory.SAMBANGAN))
        assertFalse(WaMessageTemplateStore.getCustomizedCategoryIds(context).contains(WaNotificationCategory.SAMBANGAN.id))

        // 2. Save, overwrite by same name, and delete named custom template
        val saved = WaMessageTemplateStore.saveNamedTemplate(context, "Undangan Haflah", "Assalamu'alaikum {wali}")
        assertEquals(1, saved.size)
        assertEquals("Undangan Haflah", saved.first().name)

        val updated = WaMessageTemplateStore.saveNamedTemplate(context, "undangan haflah", "Revisi {wali} & {santri}")
        assertEquals(1, updated.size)
        assertEquals("Revisi {wali} & {santri}", updated.first().content)

        val afterDelete = WaMessageTemplateStore.deleteNamedTemplate(context, updated.first().id)
        assertTrue(afterDelete.isEmpty())
    }

    @Test
    fun pocketMoneyWeeklyScheduleTemplateRendersStandardAndCustomGuardianWeeklyLimitsAccurately() {
        val context: Context = ApplicationProvider.getApplicationContext()
        WaMessageTemplateStore.resetCategoryTemplate(context, WaNotificationCategory.POCKET_MONEY_WEEKLY_SCHEDULE)

        val standardRendered = WaMessageTemplateStore.formatPocketMoneyWeeklyScheduleWhatsAppMessage(
            student = sampleStudent,
            dailyLimit = 15_000L,
            currentBalance = 120_000L,
            officerName = "Ust. Bendahara",
            context = context,
            weeklyLimit = PocketMoneyControlPolicyConfig.DEFAULT_WEEKLY_SPENDING_LIMIT,
            weeklyLimitStatusLabel = PocketMoneyControlPolicyConfig.STANDARD_WEEKLY_LIMIT_STATUS_LABEL,
            updatedAtLabel = "30 Nov 2026"
        )
        assertTrue(standardRendered.contains(sampleStudent.fullName))
        assertTrue(standardRendered.contains(sampleStudent.nis))
        assertTrue(standardRendered.contains(sampleStudent.roomName))
        assertTrue(standardRendered.contains("Malam Senin : *Rp 20.000*"))
        assertTrue(standardRendered.contains("Hari Jumat  : *Rp 15.000*"))
        assertTrue(standardRendered.contains("35.000"))
        assertTrue(standardRendered.contains("15.000"))
        assertTrue(standardRendered.contains("120.000"))
        assertTrue(standardRendered.contains(PocketMoneyControlPolicyConfig.STANDARD_WEEKLY_LIMIT_STATUS_LABEL))
        assertTrue(standardRendered.contains("30 Nov 2026"))
        assertFalse(standardRendered.contains("["))
        assertFalse(standardRendered.contains("]"))

        val customRendered = WaMessageTemplateStore.formatPocketMoneyWeeklyScheduleWhatsAppMessage(
            student = sampleStudent,
            dailyLimit = 10_000L,
            currentBalance = 85_000L,
            officerName = "Ust. Bendahara",
            context = context,
            weeklyLimit = 25_000L,
            weeklyLimitStatusLabel = PocketMoneyControlPolicyConfig.CUSTOM_GUARDIAN_WEEKLY_LIMIT_STATUS_LABEL,
            updatedAtLabel = "30 Nov 2026"
        )
        assertTrue(customRendered.contains("25.000"))
        assertTrue(customRendered.contains("10.000"))
        assertTrue(customRendered.contains("85.000"))
        assertTrue(customRendered.contains(PocketMoneyControlPolicyConfig.CUSTOM_GUARDIAN_WEEKLY_LIMIT_STATUS_LABEL))

        // Persist custom edited template & reset back to default
        val edited = "Info [NAMA_SANTRI] ([KAMAR]): Limit mingguan [LIMIT_MINGGUAN], status [STATUS_LIMIT_WALI], saldo [SISA_SALDO]."
        WaMessageTemplateStore.saveCategoryTemplate(context, WaNotificationCategory.POCKET_MONEY_WEEKLY_SCHEDULE, edited)
        val renderedEdited = WaMessageTemplateStore.formatPocketMoneyWeeklyScheduleWhatsAppMessage(
            student = sampleStudent,
            dailyLimit = 10_000L,
            currentBalance = 85_000L,
            context = context,
            weeklyLimit = 25_000L,
            weeklyLimitStatusLabel = PocketMoneyControlPolicyConfig.CUSTOM_GUARDIAN_WEEKLY_LIMIT_STATUS_LABEL
        )
        assertTrue(renderedEdited.contains("Info Muhammad Zidan Al-Mubarak (Asrama Al-Falah 2):"))
        assertTrue(renderedEdited.contains("25.000"))
        assertTrue(renderedEdited.contains(PocketMoneyControlPolicyConfig.CUSTOM_GUARDIAN_WEEKLY_LIMIT_STATUS_LABEL))
        WaMessageTemplateStore.resetCategoryTemplate(context, WaNotificationCategory.POCKET_MONEY_WEEKLY_SCHEDULE)
        assertNull(WaMessageTemplateStore.getCategoryTemplate(context, WaNotificationCategory.POCKET_MONEY_WEEKLY_SCHEDULE))
    }

    @Test
    fun pocketMoneyNotificationServiceEmitsOnWeeklyLimitAndDisbursementAndEnforcesGuardianIsolation() {
        val context: Context = ApplicationProvider.getApplicationContext()
        PocketMoneyNotificationService.instance.clearForTesting()
        assertEquals(
            "pesantren_data/al_mustaqim/pocket_money_notifications",
            PocketMoneyNotificationService.CLOUD_COLLECTION_PATH
        )

        val otherStudent = sampleStudent.copy(
            id = "st_test_2",
            nis = "2026.01.100",
            fullName = "Ahmad Rayhan",
            guardianId = "grd_2",
            pocketMoney = 100_000L
        )
        val fundedSampleStudent = sampleStudent.copy(pocketMoney = 100_000L)
        val repo = SimpRepository()
        repo.appContext = context.applicationContext
        repo._students.value = listOf(fundedSampleStudent, otherStudent)
        repo.activateAuthenticatedSessionUser(
            UserProfile(
                id = "usr_bendahara",
                email = "bendahara@almustaqim.id",
                name = "Ust. Bendahara",
                phone = "081111111111",
                role = UserRole.TREASURER
            )
        )

        // 1. Update weekly limit khusus permintaan wali untuk sampleStudent -> auto-emit notification
        repo.updateStudentWeeklySpendingLimit(
            studentId = fundedSampleStudent.id,
            weeklyLimit = 25_000L,
            isCustomGuardianLimit = true
        )
        val (savedWeeklyLimit, savedStatusLabel) = repo.getEffectiveWeeklySpendingLimitForStudent(fundedSampleStudent.id)
        assertEquals(25_000L, savedWeeklyLimit)
        assertEquals(PocketMoneyControlPolicyConfig.CUSTOM_GUARDIAN_WEEKLY_LIMIT_STATUS_LABEL, savedStatusLabel)

        // 2. Eksekusi jadwal pencairan rutin Malam Senin Rp 20.000 untuk otherStudent -> auto-emit notification
        val result = repo.executeScheduledDeductionWithPolicy(
            studentId = otherStudent.id,
            scheme = ScheduledDeductionScheme.SENIN_20RB,
            recordedBy = "Ust. Bendahara",
            cycleKey = "TEST-SENIN-2026-W48",
            context = context
        )
        assertFalse(result.skippedAsDuplicate)
        assertEquals(20_000L, result.deductedNow)

        val allEmitted = PocketMoneyNotificationService.instance.notifications.value
        assertTrue(allEmitted.any { it.studentId == fundedSampleStudent.id && it.eventType == PocketMoneyNotificationType.DAILY_LIMIT_UPDATED.code && it.weeklyLimit == 25_000L })
        assertTrue(allEmitted.any { it.studentId == otherStudent.id && it.eventType == PocketMoneyNotificationType.WEEKLY_DISBURSEMENT.code && it.amount == 20_000L })

        // 3. Wali Santri hanya boleh melihat notifikasi anaknya sendiri (isolasi ketat)
        val guardianOfSample = UserProfile(
            id = "usr_wali_1",
            email = "wali1@gmail.com",
            name = "H. Ahmad Fauzi",
            phone = "081234567890",
            role = UserRole.GUARDIAN,
            linkedStudentId = fundedSampleStudent.id
        )
        val visibleForGuardian = PocketMoneyNotificationService.instance.filterForRole(allEmitted, guardianOfSample)
        assertEquals(1, visibleForGuardian.size)
        assertEquals(fundedSampleStudent.id, visibleForGuardian.first().studentId)
        assertFalse(visibleForGuardian.any { it.studentId == otherStudent.id })
    }
}
