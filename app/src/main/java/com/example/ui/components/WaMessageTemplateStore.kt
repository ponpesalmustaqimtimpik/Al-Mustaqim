package com.example.ui.components

import android.content.Context
import androidx.core.content.edit
import com.example.R
import com.example.data.model.Invoice
import com.example.data.model.Student
import com.example.data.repository.SimpRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class CustomWaTemplate(
    val id: String,
    val name: String,
    val content: String,
    val updatedAt: Long = System.currentTimeMillis()
)

data class WaTemplatePlaceholder(
    val token: String,
    val label: String
)

val WA_TEMPLATE_PLACEHOLDERS: List<WaTemplatePlaceholder> = listOf(
    WaTemplatePlaceholder("{wali}", "Nama Wali"),
    WaTemplatePlaceholder("{santri}", "Nama Santri"),
    WaTemplatePlaceholder("{kelas}", "Kelas"),
    WaTemplatePlaceholder("{asrama}", "Asrama"),
    WaTemplatePlaceholder("{kabar}", "Kabar Ananda"),
    WaTemplatePlaceholder("{topik}", "Agenda/Topik"),
    WaTemplatePlaceholder("{catatan}", "Catatan Khusus"),
    WaTemplatePlaceholder("{saldo}", "Saldo Saku"),
    WaTemplatePlaceholder("{tagihan}", "Nominal Tagihan"),
    WaTemplatePlaceholder("{rincian_tagihan}", "Rincian Tagihan"),
    WaTemplatePlaceholder("[NAMA_SANTRI]", "Nama Santri []"),
    WaTemplatePlaceholder("[KELAS]", "Kelas Santri"),
    WaTemplatePlaceholder("[NIS]", "NIS Santri"),
    WaTemplatePlaceholder("[KAMAR]", "Kamar / Asrama"),
    WaTemplatePlaceholder("[JADWAL_IMTIHAN]", "Tanggal Imtihan"),
    WaTemplatePlaceholder("[WAKTU_IMTIHAN]", "Waktu Imtihan"),
    WaTemplatePlaceholder("[MATERI_UJIAN]", "Materi Ujian"),
    WaTemplatePlaceholder("[LIMIT_MINGGUAN]", "Limit Jajan Mingguan"),
    WaTemplatePlaceholder("[LIMIT_HARIAN]", "Limit Jajan Harian"),
    WaTemplatePlaceholder("[STATUS_LIMIT_WALI]", "Status Limit Wali"),
    WaTemplatePlaceholder("[SISA_SALDO]", "Sisa Saldo"),
    WaTemplatePlaceholder("[TANGGAL_UPDATE]", "Tanggal Update"),
    WaTemplatePlaceholder("[PENGURUS]", "Nama Pengurus")
)

/**
 * Menghasilkan naskah template bawaan yang berparameter untuk salah satu kategori pemberitahuan WA.
 * Pengguna dapat mengedit langsung seluruh kalimat di dalamnya (termasuk salam pembuka,
 * isi, dan penutup) sambil tetap mempertahankan variabel dinamis seperti {wali}, {santri},
 * maupun [NAMA_SANTRI], [KELAS], [KAMAR], [JADWAL_IMTIHAN], [WAKTU_IMTIHAN], [MATERI_UJIAN], [LIMIT_HARIAN], [SISA_SALDO].
 */
fun buildDefaultWaTemplate(category: WaNotificationCategory): String {
    if (category == WaNotificationCategory.POCKET_MONEY_WEEKLY_SCHEDULE) {
        return WaMessageTemplateStore.DEFAULT_POCKET_MONEY_WEEKLY_SCHEDULE_WA_TEMPLATE
    }
    if (category == WaNotificationCategory.MAKLUMAT_IMTIHAN_SANTRI) {
        return WaMessageTemplateStore.DEFAULT_MAKLUMAT_IMTIHAN_SANTRI_WA_TEMPLATE
    }
    val header = buildString {
        appendLine("*MAKLUMAT RESMI PONDOK PESANTREN AL-MUSTAQIM TIMPIK*")
        appendLine("────────────────────────")
        appendLine("_Assalamu’alaikum Warahmatullahi Wabarakatuh._")
        appendLine()
        appendLine("Alhamdulillahi Rabbil ‘Alamin, segala puji bagi Allah SWT. Teriring doa tulus dari lingkungan pesantren, semoga Bapak/Ibu *{wali}* beserta segenap keluarga senantiasa berada dalam naungan rahmat-Nya, dikaruniai kesehatan, kelapangan rezeki, serta keberkahan dalam setiap langkah. Aamiin.")
        appendLine()
        appendLine("Dengan penuh rasa takzim, kami sampaikan kabar terkini mengenai putra/putri Bapak/Ibu:")
        appendLine("• *Nama Santri:* {santri}")
        appendLine("• *Kelas / Asrama:* {kelas} ({asrama})")
        appendLine("• *Kabar Ananda:* {kabar}")
    }

    val body = when (category) {
        WaNotificationCategory.PENGUMUMAN_UMUM -> buildString {
            appendLine("Selanjutnya, perkenankan kami pengurus Pondok Pesantren Al-Mustaqim mengaturkan *Maklumat Resmi* sebagai berikut:")
            appendLine()
            appendLine("• *Pokok Maklumat:* {topik}{catatan}")
            appendLine()
            appendLine("Besar harapan kami atas dukungan serta keikhlasan doa restu Bapak/Ibu, agar seluruh ikhtiar pendidikan di pesantren senantiasa berjalan lancar dan membuahkan ilmu yang manfaat lagi barokah.")
        }

        WaNotificationCategory.SAMBANGAN -> buildString {
            appendLine("Selanjutnya, dengan penuh hormat kami mengaturkan informasi terkait *Jadwal Silaturahmi & Sambangan Wali Santri*:")
            appendLine()
            appendLine("• *Waktu Pelaksanaan:* {topik}")
            appendLine("• *Tempat Pertemuan:* Serambi Masjid Ar-Rohman Pondok Pesantren Al-Mustaqim")
            appendLine("• *Tata Krama Kunjungan:* Dimohon berkenan mengenakan busana muslim/muslimah yang santun, turut menjaga keasrian lingkungan pesantren, serta tidak membawa barang yang bertentangan dengan tata tertib asrama.{catatan}")
            appendLine()
            appendLine("Kehadiran dan jalinan silaturahmi Bapak/Ibu niscaya menjadi pelipur rindu sekaligus penguat semangat bagi ananda dalam menuntut ilmu.")
        }

        WaNotificationCategory.UANG_SAKU -> buildString {
            appendLine("Tanpa mengurangi rasa hormat, izinkan kami menyampaikan laporan amanah *Tabungan & Uang Saku Santri*:")
            appendLine()
            appendLine("• *Keadaan Saldo:* {status_saldo}")
            appendLine("• *Ketentuan Penyaluran:* Pengambilan uang saku dilaksanakan secara serentak setiap *Malam Jumat (Rp 20.000)* dan *Malam Senin (Rp 15.000)*.")
            appendLine("• *Ketentuan Pencatatan:* Apabila saldo sebelumnya telah habis dan Bapak/Ibu berkenan melakukan pengisian kembali, sistem administrasi akan membukukannya pada lembaran periode baru secara terpisah.{catatan}")
            appendLine()
            appendLine("Apabila Bapak/Ibu hendak menitipkan tambahan uang saku bagi ananda, penyetoran dapat ditunaikan melalui layanan DANA atau transfer ke rekening Bendahara Pondok.")
        }

        WaNotificationCategory.SYAHRIYAH -> buildString {
            appendLine("Dengan segala kerendahan hati dan tanpa mengurangi rasa takzim, perkenankan kami menyampaikan pengingat santun mengenai *Kewajiban Syahriyah Bulanan* ananda:")
            appendLine()
            appendLine("• *Rincian Syahriyah:* {rincian_tagihan}")
            appendLine("• *Nominal Tagihan:* *{tagihan}*")
            appendLine("• *Periode / Ketentuan:* {topik}")
            appendLine("• *Rekening Resmi Bendahara:* Bank BRI *6042-01-032699-53-0* a.n. *Diyah Mitakur Raifah* (atau melalui QRIS DANA Pesantren).{catatan}")
            appendLine()
            appendLine("Sekiranya Bapak/Ibu telah menunaikan amanah syahriyah tersebut, mohon maklumat ini berkenan diabaikan atau kiranya dapat mengirimkan tanda bukti transfer kepada Bendahara. Semoga setiap harta yang dinafkahkan tercatat sebagai amal jariyah yang berlipat ganda.")
        }

        WaNotificationCategory.KEGIATAN -> buildString {
            appendLine("Selanjutnya, kami mengaturkan maklumat sekaligus permohonan doa restu sehubungan dengan penyelenggaraan *Kegiatan Pondok Pesantren*:")
            appendLine()
            appendLine("• *Agenda Kegiatan:* {topik}")
            appendLine("• *Lokasi:* Kompleks Pondok Pesantren Al-Mustaqim Timpik")
            appendLine("• *Keterangan:* Segenap santri dijadwalkan mengikuti seluruh rangkaian acara dengan penuh kekhidmatan.{catatan}")
            appendLine()
            appendLine("Kami memohon keikhlasan doa Bapak/Ibu dari kediaman, agar seluruh rangkaian acara senantiasa mendapat ridha Allah SWT dan melimpahkan keberkahan bagi keluarga besar pesantren.")
        }

        WaNotificationCategory.LIBURAN -> buildString {
            appendLine("Sehubungan dengan purnanya masa pembelajaran pada periode ini, kami sampaikan maklumat resmi terkait *Perpulangan & Masa Libur Santri*:")
            appendLine()
            appendLine("• *Jadwal Perpulangan:* {topik}")
            appendLine("• *Amanah Pengasuhan:* Selama ananda berada di tengah keluarga, kami memohon bimbingan Bapak/Ibu agar ananda tetap istiqamah menjaga shalat fardhu berjamaah, muroja'ah Al-Qur'an, serta keluhuran adab keseharian.")
            appendLine("• *Ketentuan Kembali:* Dimohon kesediaan Bapak/Ibu untuk mengantarkan kembali ananda ke pondok tepat pada waktu yang telah ditetapkan demi kelancaran kegiatan belajar mengajar.{catatan}")
        }

        WaNotificationCategory.UJIAN -> buildString {
            appendLine("Dengan penuh rasa takzim, kami mengabarkan bahwa ananda insyaAllah dalam waktu dekat akan menempuh *Evaluasi Pembelajaran / Imtihan Semester Madrasah Diniyah* dengan rincian sebagai berikut:")
            appendLine()
            appendLine("• *Hari / Tanggal:* {topik}")
            appendLine("• *Waktu Pelaksanaan:* [WAKTU_IMTIHAN]")
            appendLine("• *Materi Ujian:* [MATERI_UJIAN]{catatan}")
            appendLine()
            appendLine("Kami sangat mengharapkan keikhlasan doa restu Bapak/Ibu agar putra-putri kita dikaruniai ketenangan batin, kecerdasan akal, kemudahan dalam menjawab ujian, serta ilmu yang membawa kemaslahatan dunia dan akhirat.")
        }

        WaNotificationCategory.TAHFIDZ_PROGRES -> buildString {
            appendLine("Alhamdulillah, dengan penuh rasa syukur kami mengaturkan *Kabar Bahagia Perkembangan Tahfidz & Mengaji* ananda:")
            appendLine()
            appendLine("• *Catatan Capaian:* {topik}")
            appendLine("• *Adab & Ketekunan:* Ananda menunjukkan kesungguhan hati, ketakziman kepada para ustadz/ustadzah, serta keistiqamahan dalam mengikuti halaqah.{catatan}")
            appendLine()
            appendLine("Mohon senantiasa iringi langkah ananda dengan doa restu agar hafalan serta pemahaman ilmunya terjaga kokoh dan menjadi mahkota kemuliaan bagi kedua orang tua kelak.")
        }

        WaNotificationCategory.KESEHATAN_UKS -> buildString {
            appendLine("Melalui pesan ini, kami menyampaikan laporan mengenai kondisi kesehatan ananda dengan tenang dan penuh tanggung jawab:")
            appendLine()
            appendLine("• *Keterangan Kondisi:* {topik}")
            appendLine("• *Ikhtiar Perawatan:* Pengurus Poskestren telah mengupayakan waktu istirahat yang memadai, obat-obatan pendamping, serta pemantauan asupan nutrisi secara berkala.{catatan}")
            appendLine()
            appendLine("Kiranya Bapak/Ibu tidak perlu merasa cemas berlebihan, insyaAllah kami senantiasa menjaga dan mendampingi ananda dengan sebaik-baiknya. Mohon doa kesembuhan agar ananda segera diangkat penyakitnya dan pulih kembali.")
        }

        WaNotificationCategory.APRESIASI_PRESTASI -> buildString {
            appendLine("Alhamdulillah, dengan rasa bangga dan syukur kami sampaikan *Apresiasi & Penghargaan Pesantren* atas capaian terpuji dari ananda:")
            appendLine()
            appendLine("• *Bentuk Penghargaan:* {topik}")
            appendLine("• *Pesan Pengasuh:* Semoga keteladanan akhlak dan semangat belajar ananda senantiasa terjaga serta menjadi inspirasi kebaikan bagi rekan-rekan santri lainnya.{catatan}")
            appendLine()
            appendLine("Kami mengaturkan terima kasih atas dukungan lahir batin serta munajat doa Bapak/Ibu yang tak pernah putus bagi keberhasilan pendidikan ananda.")
        }

        WaNotificationCategory.PEMBINAAN_ADAB -> buildString {
            appendLine("Sebagai wujud tanggung jawab dan sinergi pengasuhan bersama dalam mendidik putra/putri kita, perkenankan kami menyampaikan informasi *Pembinaan Adab & Kedisiplinan*:")
            appendLine()
            appendLine("• *Pokok Pembinaan:* {topik}")
            appendLine("• *Pendekatan Pesantren:* Dewan pengurus telah memberikan bimbingan dan nasihat secara santun, arif, serta penuh kasih sayang agar ananda semakin tertib di masa mendatang.{catatan}")
            appendLine()
            appendLine("Kami memohon kesediaan Bapak/Ibu untuk turut membersamai melalui tutur nasihat yang lembut serta doa saat berkomunikasi, agar hati ananda kian lapang dalam menerima bimbingan.")
        }

        WaNotificationCategory.PERILAKU_MENYIMPANG -> buildString {
            appendLine("Dengan penuh kebijaksanaan dan tanpa mengurangi rasa takzim, kami memandang perlu menyampaikan amanah informasi terkait *Evaluasi Perilaku & Ketertiban* ananda di lingkungan pesantren:")
            appendLine()
            appendLine("• *Catatan Perilaku:* {topik}")
            appendLine("• *Langkah Pendidikan (Ta'zir Mendidik):* Dewan Pengurus dan Bagian Keamanan telah melakukan tabayyun (klarifikasi) secara kekeluargaan, memberikan nasihat mendalam, serta menerapkan pembinaan yang mendidik demi menjaga marwah dan kebaikan ananda sendiri.{catatan}")
            appendLine()
            appendLine("Kami menyadari bahwa setiap anak tengah berada dalam fase pencarian jati diri. Oleh karena itu, kami sangat memohon kerja sama, ketenangan hati, serta dukungan Bapak/Ibu agar bersama-sama mengarahkan ananda kembali ke jalan yang lurus tanpa mematahkan semangat belajarnya.")
        }

        WaNotificationCategory.IZIN_PULANG -> buildString {
            appendLine("Melalui maklumat ini, kami mengonfirmasi penerbitan *Izin Kepulangan Resmi* bagi ananda:")
            appendLine()
            appendLine("• *Keterangan Izin:* {topik}")
            appendLine("• *Pesan Amanah:* Selama berada di luar lingkungan pesantren, dimohon pengawasan Bapak/Ibu agar ananda senantiasa menjaga marwah dan adab seorang santri, serta kembali ke pondok tepat pada batas waktu yang diizinkan.{catatan}")
        }

        WaNotificationCategory.POCKET_MONEY_WEEKLY_SCHEDULE ->
            WaMessageTemplateStore.DEFAULT_POCKET_MONEY_WEEKLY_SCHEDULE_WA_TEMPLATE

        WaNotificationCategory.MAKLUMAT_IMTIHAN_SANTRI ->
            WaMessageTemplateStore.DEFAULT_MAKLUMAT_IMTIHAN_SANTRI_WA_TEMPLATE
    }

    val footer = buildString {
        appendLine()
        appendLine("Demikian maklumat ini kami haturkan. Atas segala perhatian, kepercayaan, serta sinergi Bapak/Ibu dalam mendidik generasi Qur'ani, kami mengucapkan _Jazakumullahu Khairan Katsiran_.")
        appendLine()
        appendLine("_Wassalamu’alaikum Warahmatullahi Wabarakatuh._")
        appendLine("────────────────────────")
        append("*Sekretariat & Dewan Pengurus*\n*Pondok Pesantren Al-Mustaqim Timpik*")
    }

    return "$header\n$body\n$footer"
}

/**
 * Merender template pesan kustom maupun bawaan menjadi pesan final terpersonalisasi
 * untuk setiap santri dan wali santri.
 */
fun renderWaMessageTemplate(
    template: String,
    category: WaNotificationCategory,
    student: Student,
    walletBalance: Long,
    unpaidInvoice: Invoice?,
    topicOrSchedule: String,
    studentUpdate: String = "",
    additionalNote: String = "",
    dailyLimit: Long = student.dailyCanteenSpendingLimit.takeIf { it > 0L } ?: 15_000L,
    officerName: String = "Pengurus Keuangan Santri",
    weeklyLimit: Long = com.example.data.model.PocketMoneyControlPolicyConfig.DEFAULT_WEEKLY_SPENDING_LIMIT,
    weeklyLimitStatusLabel: String? = null,
    updatedAtLabel: String? = null,
    imtihanSchedule: String? = null,
    imtihanSubjects: String? = null,
    imtihanTime: String? = null
): String {
    val guardian = student.guardianName.ifBlank { "Bapak/Ibu Wali Santri" }
    val name = student.fullName
    val nis = student.nis.ifBlank { "-" }
    val className = student.className.ifBlank { "Madrasah Diniyah" }
    val dorm = student.roomName.ifBlank { "Asrama Pesantren" }
    val extraLine = if (additionalNote.isNotBlank()) "\n• *Catatan Khusus:* $additionalNote" else ""

    val kabarAnanda = studentUpdate.ifBlank {
        when (category) {
            WaNotificationCategory.KESEHATAN_UKS -> "Ananda tengah dalam pendampingan dan perawatan intensif pengurus Poskestren di asrama."
            WaNotificationCategory.IZIN_PULANG -> "Ananda dalam keadaan baik serta telah menyelesaikan prosedur perizinan kepulangan dengan tertib."
            WaNotificationCategory.PERILAKU_MENYIMPANG -> "Secara fisik ananda dalam keadaan sehat, namun saat ini sedang dalam proses pembinaan dan pendampingan khusus oleh Dewan Pengurus."
            else -> "Alhamdulillah, ananda dalam keadaan sehat wal afiat, tenang, serta istiqamah mengikuti kegiatan mengaji dan shalat berjamaah."
        }
    }

    val formattedBalance = SimpRepository.formatRupiah(walletBalance)
    val formattedDailyLimit = SimpRepository.formatRupiah(dailyLimit)
    val formattedWeeklyLimit = SimpRepository.formatRupiah(weeklyLimit)
    val resolvedWeeklyStatus = weeklyLimitStatusLabel?.takeIf { it.isNotBlank() } ?: if (
        weeklyLimit == com.example.data.model.PocketMoneyControlPolicyConfig.DEFAULT_WEEKLY_SPENDING_LIMIT
    ) {
        com.example.data.model.PocketMoneyControlPolicyConfig.STANDARD_WEEKLY_LIMIT_STATUS_LABEL
    } else {
        com.example.data.model.PocketMoneyControlPolicyConfig.CUSTOM_GUARDIAN_WEEKLY_LIMIT_STATUS_LABEL
    }
    val resolvedDateUpdate = updatedAtLabel?.takeIf { it.isNotBlank() }
        ?: "${com.example.util.AttendanceTimeWindowHelper.formatDateShort()}, ${com.example.util.AttendanceTimeWindowHelper.formatCurrentWibTime()}"
    val cleanOfficer = officerName.ifBlank { "Pengurus Keuangan Santri" }
    val statusSaldo = when {
        walletBalance <= 0L -> "Saldo tabungan uang saku ananda tercatat telah *Habis (Rp 0)*"
        walletBalance <= 20_000L -> "Saldo tabungan uang saku ananda mulai menipis (*$formattedBalance*)"
        else -> "Sisa saldo tabungan uang saku aktif ananda tercatat sebesar *$formattedBalance*"
    }

    val nominalText = unpaidInvoice?.let { SimpRepository.formatRupiah(it.remainingBalance) } ?: "Rp 452.000"
    val titleText = unpaidInvoice?.title ?: "Syahriyah Bulanan (Uang Makan Rp 350.000, Infaq Madrasah Rp 100.000, Kas Asrama Rp 2.000)"

    val resolvedImtihanSchedule = imtihanSchedule?.trim()?.takeIf { it.isNotBlank() }
        ?: if (category == WaNotificationCategory.MAKLUMAT_IMTIHAN_SANTRI && topicOrSchedule.isNotBlank()) {
            topicOrSchedule.trim()
        } else {
            WaMessageTemplateStore.DEFAULT_IMTIHAN_SCHEDULE
        }
    val resolvedImtihanTime = imtihanTime?.trim()?.takeIf { it.isNotBlank() }
        ?: WaMessageTemplateStore.DEFAULT_IMTIHAN_TIME
    val resolvedImtihanSubjects = imtihanSubjects?.trim()?.takeIf { it.isNotBlank() }
        ?: WaMessageTemplateStore.DEFAULT_IMTIHAN_SUBJECTS

    return template
        .replace("{wali}", guardian)
        .replace("{santri}", name)
        .replace("{kelas}", className)
        .replace("{asrama}", dorm)
        .replace("{kabar}", kabarAnanda)
        .replace("{topik}", topicOrSchedule)
        .replace("{catatan}", extraLine)
        .replace("{saldo}", formattedBalance)
        .replace("{status_saldo}", statusSaldo)
        .replace("{tagihan}", nominalText)
        .replace("{rincian_tagihan}", titleText)
        .replace("[NAMA_SANTRI]", name)
        .replace("[KELAS]", className)
        .replace("[NIS]", nis)
        .replace("[KAMAR]", dorm)
        .replace("[JADWAL_IMTIHAN]", resolvedImtihanSchedule)
        .replace("[WAKTU_IMTIHAN]", resolvedImtihanTime)
        .replace("[MATERI_UJIAN]", resolvedImtihanSubjects)
        .replace("[LIMIT_MINGGUAN]", formattedWeeklyLimit)
        .replace("[LIMIT_HARIAN]", formattedDailyLimit)
        .replace("[STATUS_LIMIT_WALI]", resolvedWeeklyStatus)
        .replace("[SISA_SALDO]", formattedBalance)
        .replace("[TANGGAL_UPDATE]", resolvedDateUpdate)
        .replace("[PENGURUS]", cleanOfficer)
}

/**
 * Penyimpanan lokal persisten untuk template pesan WA kustom per kategori
 * maupun template bernama ("Template Saya") yang dibuat langsung dari dalam aplikasi.
 */
object WaMessageTemplateStore {
    private const val PREFS_NAME = "simp_wa_custom_templates_prefs"
    private const val KEY_CATEGORY_PREFIX = "cat_template_"
    private const val KEY_NAMED_TEMPLATES_JSON = "named_templates_json"
    private const val KEY_UPDATED_AT = "wa_templates_updated_at"
    private const val KEY_PENDING_CLOUD_SYNC = "wa_templates_pending_cloud_sync"
    private const val KEY_STUDENT_ATTENDANCE_TEMPLATE = "student_attendance_wa_template"
    private const val KEY_IMTIHAN_SCHEDULE = "imtihan_custom_schedule"
    private const val KEY_IMTIHAN_TIME = "imtihan_custom_time"
    private const val KEY_IMTIHAN_SUBJECTS = "imtihan_custom_subjects"

    const val CLOUD_COLLECTION = "wa_message_templates"
    const val CLOUD_DOCUMENT_ID = "global_config"
    const val CLOUD_SHARED_ROOT = "pesantren_data"
    const val CLOUD_SHARED_INSTITUTION_DOC = "al_mustaqim"
    const val CLOUD_SHARED_COLLECTION_PATH = "pesantren_data/al_mustaqim/wa_message_templates"
    const val DEFAULT_STUDENT_ATTENDANCE_WA_TEMPLATE =
        "Assalamu'alaikum Wr. Wb. Menginformasikan kehadiran ananda [Nama Santri] (NIS: [NIS]) pada kegiatan [Nama Sesi] tanggal [Tanggal] pukul [Jam]: Status *[STATUS]*. Pengurus: [Nama Pencatat]."
    const val DEFAULT_DISCIPLINE_COACHING_WA_TEMPLATE =
        "Assalamu'alaikum Wr. Wb. Menginformasikan catatan pembinaan & kedisiplinan ananda *[Nama Santri]* (NIS: [NIS]).\n" +
            "• Kegiatan: [Nama Kegiatan] ([Kategori])\n" +
            "• Waktu & Lokasi: [Waktu Kejadian] di [Lokasi]\n" +
            "• Kronologi: [Kronologi]\n" +
            "• Takzir Edukatif: *[Takzir]*\n" +
            "• Status Pembinaan: *[Status Pembinaan]*\n" +
            "• Pengurus Pencatat: [Nama Pencatat]\n" +
            "Mohon doa serta dukungan Bapak/Ibu Wali Santri agar ananda semakin tertib dan istiqamah. Jazakumullahu Khairan."
    const val DEFAULT_DISCIPLINE_ACTIVITY_RECAP_WA_TEMPLATE =
        "Assalamu'alaikum Wr. Wb.\n" +
            "Bapak/Ibu Wali Santri dari ananda *[Nama Santri]* (NIS: [NIS]),\n\n" +
            "Menginformasikan ringkasan ketidakhadiran (Alfa/Ghoib) & tanggungan takziran ananda di Pondok Pesantren Al-Mustaqim:\n\n" +
            "*[REKAP_RINGKAS]*\n\n" +
            "Rincian per Kegiatan:\n" +
            "[RINCIAN_KEGIATAN]\n" +
            "[STATUS_PEMBINAAN_BARIS]" +
            "• Pengurus Pembina: [Nama Pencatat]\n\n" +
            "Mohon doa serta nasihat Bapak/Ibu Wali Santri agar ananda semakin disiplin dan istiqamah mengikuti kegiatan pesantren. Jazakumullahu Khairan Katsiran.\n" +
            "Wassalamu'alaikum Wr. Wb.\n" +
            "_Pengurus Keamanan & Pembinaan — Pondok Pesantren Al-Mustaqim_"
    const val DEFAULT_POCKET_MONEY_WEEKLY_SCHEDULE_WA_TEMPLATE =
        "Assalamu'alaikum Wr. Wb.\n" +
            "Bapak/Ibu Wali Santri dari ananda *[NAMA_SANTRI]* (NIS: [NIS], Kamar: [KAMAR]),\n\n" +
            "Menginformasikan rincian kebijakan dan batas pengelolaan uang saku Pondok Pesantren Al-Mustaqim guna melatih kedisiplinan, kesederhanaan, dan kemandirian santri:\n\n" +
            "1. *Jadwal Pencairan Jatah Rutin Mingguan:*\n" +
            "   • Malam Senin : *Rp 20.000*\n" +
            "   • Hari Jumat  : *Rp 15.000*\n" +
            "   *(Total jatah rutin standar: *Rp 35.000 / minggu*)*\n\n" +
            "2. *Ketentuan Pembatasan Jajan Ananda:*\n" +
            "   • Batas Maksimal Jajan Mingguan : *[LIMIT_MINGGUAN]* per minggu\n" +
            "   • Batas Maksimal Jajan Harian   : *[LIMIT_HARIAN]* per hari\n" +
            "   • Status Limit Khusus Wali      : *[STATUS_LIMIT_WALI]*\n\n" +
            "3. *Informasi Saldo Saat Ini:*\n" +
            "   • Sisa Saldo Tabungan Uang Saku : *[SISA_SALDO]*\n" +
            "   • Tanggal Pembaruan             : *[TANGGAL_UPDATE]*\n\n" +
            "4. *Ketentuan Penting bagi Wali Santri:*\n" +
            "   • Mohon agar seluruh titipan uang saku disalurkan melalui pengurus/transfer rekening resmi pesantren untuk dicatat ke dalam saldo ananda.\n" +
            "   • Demi ketertiban bersama, Wali Santri *tidak diperkenankan* memberikan uang tunai secara langsung kepada ananda di luar sistem pengurus (termasuk saat sambangan/kunjungan).\n" +
            "   • Apabila Bapak/Ibu menghendaki penyesuaian batas jajan mingguan khusus untuk ananda (lebih hemat atau sesuai kebutuhan tertentu), silakan mengonfirmasi kepada Pengurus Keuangan.\n\n" +
            "Atas perhatian dan kerja sama Bapak/Ibu dalam mendidik putra/putri kita, kami sampaikan Jazakumullahu Khairan Katsiran.\n" +
            "Wassalamu'alaikum Wr. Wb.\n" +
            "_Pengurus Keuangan Santri — Pondok Pesantren Al-Mustaqim_"
    const val DEFAULT_IMTIHAN_SCHEDULE = "Senin – Jumat, 7 – 11 Desember 2026"
    const val DEFAULT_IMTIHAN_TIME = "Ba'da Ashar & Ba'da Isya' _(Rabu malam Kamis Qoriah)_"
    const val DEFAULT_IMTIHAN_SUBJECTS = "Kitab Kuning sesuai tingkatan kelas masing-masing"
    const val DEFAULT_MAKLUMAT_IMTIHAN_SANTRI_WA_TEMPLATE =
        "*MAKLUMAT RESMI PONDOK PESANTREN AL-MUSTAQIM TIMPIK*\n" +
            "────────────────────────\n" +
            "_Assalamu’alaikum Warahmatullahi Wabarakatuh._\n\n" +
            "Alhamdulillahi Rabbil ‘Alamin, segala puji bagi Allah SWT. Teriring doa tulus dari lingkungan pesantren, semoga Bapak/Ibu Wali Santri beserta segenap keluarga senantiasa berada dalam naungan rahmat-Nya, dikaruniai kesehatan, kelapangan rezeki, serta keberkahan dalam setiap langkah. Aamiin.\n\n" +
            "Dengan penuh rasa takzim, kami mengabarkan bahwa seluruh santri Pondok Pesantren Al-Mustaqim Timpik insyaAllah dalam waktu dekat akan menempuh *Evaluasi Pembelajaran / Imtihan Semester Madrasah Diniyah* dengan rincian sebagai berikut:\n\n" +
            "• *Hari / Tanggal:* [JADWAL_IMTIHAN]\n" +
            "• *Waktu Pelaksanaan:* [WAKTU_IMTIHAN]\n" +
            "• *Materi Ujian:* [MATERI_UJIAN]\n\n" +
            "Alhamdulillah, kondisi para santri secara umum sehat wal afiat serta aktif mengikuti persiapan musyawarah dan muthola'ah pelajaran. Kami sangat mengharapkan keikhlasan doa restu Bapak/Ibu agar putra-putri kita dikaruniai ketenangan batin, kecerdasan akal, kemudahan dalam menjawab ujian, serta ilmu yang membawa kemaslahatan dunia dan akhirat.\n\n" +
            "Demikian maklumat ini kami haturkan. Atas segala perhatian, kepercayaan, serta sinergi Bapak/Ibu dalam mendidik generasi Qur'ani, kami mengucapkan _Jazakumullahu Khairan Katsiran_.\n\n" +
            "_Wassalamu’alaikum Warahmatullahi Wabarakatuh._\n" +
            "────────────────────────\n" +
            "*Dewan Pengurus*\n" +
            "*Pondok Pesantren Al-Mustaqim Timpik*"

    private val _templatesVersion = MutableStateFlow(0L)
    val templatesVersion: StateFlow<Long> = _templatesVersion.asStateFlow()

    private val _pendingCloudSyncCount = MutableStateFlow(0)
    val pendingCloudSyncCount: StateFlow<Int> = _pendingCloudSyncCount.asStateFlow()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getStudentAttendanceWaTemplate(context: Context?): String {
        if (context == null) return DEFAULT_STUDENT_ATTENDANCE_WA_TEMPLATE
        return prefs(context).getString(KEY_STUDENT_ATTENDANCE_TEMPLATE, null)
            ?.takeIf { it.isNotBlank() }
            ?: DEFAULT_STUDENT_ATTENDANCE_WA_TEMPLATE
    }

    fun saveStudentAttendanceWaTemplate(context: Context?, template: String) {
        if (context == null) return
        val clean = template.trim()
        prefs(context).edit {
            if (clean.isEmpty()) remove(KEY_STUDENT_ATTENDANCE_TEMPLATE)
            else putString(KEY_STUDENT_ATTENDANCE_TEMPLATE, clean)
        }
        _templatesVersion.value = _templatesVersion.value + 1L
    }

    fun resetStudentAttendanceWaTemplate(context: Context?) {
        if (context == null) return
        prefs(context).edit { remove(KEY_STUDENT_ATTENDANCE_TEMPLATE) }
        _templatesVersion.value = _templatesVersion.value + 1L
    }

    fun formatStudentAttendanceWhatsAppMessage(
        studentName: String,
        nis: String,
        sessionName: String,
        statusLabel: String,
        date: String,
        time: String,
        recordedBy: String,
        context: Context? = null
    ): String {
        val template = getStudentAttendanceWaTemplate(context)
        val cleanName = studentName.ifBlank { "Santri" }
        val cleanNis = nis.ifBlank { "-" }
        val cleanSession = sessionName.ifBlank { "Kegiatan Pesantren" }
        val cleanDate = date.ifBlank { "-" }
        val cleanTime = time.ifBlank { "-" }
        val cleanStatus = statusLabel.ifBlank { "Hadir" }
        val cleanRecorder = recordedBy.ifBlank { "Pengurus Pesantren" }

        return template
            .replace("[Nama Santri]", cleanName)
            .replace("{santri}", cleanName)
            .replace("[NIS]", cleanNis)
            .replace("{nis}", cleanNis)
            .replace("[Nama Sesi]", cleanSession)
            .replace("{sesi}", cleanSession)
            .replace("[Tanggal]", cleanDate)
            .replace("{tanggal}", cleanDate)
            .replace("[Jam]", cleanTime)
            .replace("{jam}", cleanTime)
            .replace("[STATUS]", cleanStatus)
            .replace("{status}", cleanStatus)
            .replace("[Nama Pencatat]", cleanRecorder)
            .replace("{pencatat}", cleanRecorder)
    }

    fun formatDisciplineCoachingWhatsAppMessage(
        studentName: String,
        nis: String,
        activityName: String,
        activityCategory: String,
        incidentTime: String,
        location: String,
        chronologyNote: String,
        sanctionDescription: String,
        sanctionStatusLabel: String,
        recordedBy: String,
        verifiedBy: String = "",
        completedAt: String = ""
    ): String {
        val base = DEFAULT_DISCIPLINE_COACHING_WA_TEMPLATE
            .replace("[Nama Santri]", studentName.ifBlank { "Santri" })
            .replace("[NIS]", nis.ifBlank { "-" })
            .replace("[Nama Kegiatan]", activityName.ifBlank { "Tata Tertib Pesantren" })
            .replace("[Kategori]", activityCategory.ifBlank { "Tata Tertib Umum" })
            .replace("[Waktu Kejadian]", incidentTime.ifBlank { "-" })
            .replace("[Lokasi]", location.ifBlank { "Lingkungan Pesantren" })
            .replace("[Kronologi]", chronologyNote.ifBlank { "Tercatat tidak mengikuti kegiatan sesuai jadwal." })
            .replace("[Takzir]", sanctionDescription.ifBlank { "Pembinaan & nasihat adab" })
            .replace("[Status Pembinaan]", sanctionStatusLabel.ifBlank { "Belum Dijalani" })
            .replace("[Nama Pencatat]", recordedBy.ifBlank { "Pengurus Keamanan" })
        return if (verifiedBy.isNotBlank() && completedAt.isNotBlank()) {
            "$base\n• Verifikasi Selesai: $verifiedBy ($completedAt)"
        } else {
            base
        }
    }

    /**
     * Format pesan WhatsApp ringkasan jumlah ketidakhadiran takzir per kegiatan untuk Wali Santri.
     * Contoh ringkas: "Rekap Ketidakhadiran Takzir: Jamaah Salat Subuh (3x), Madrasah Diniyah (Madin) (2x), Absen Malam Asrama (4x)"
     */
    fun formatDisciplineActivityRecapWhatsAppMessage(
        studentName: String,
        nis: String,
        recap: com.example.data.model.StudentDisciplineActivityRecap,
        recordedBy: String = "Pengurus Keamanan",
        activeOnly: Boolean = true
    ): String {
        val compactSummary = com.example.data.model.DisciplineActivityRecapAggregator
            .formatCompactRecapSummary(recap, activeOnly = activeOnly)
        val bulletLines = com.example.data.model.DisciplineActivityRecapAggregator
            .formatBulletLines(recap, activeOnly = activeOnly)
        val statusLine = buildString {
            append("• Sisa Tanggungan Aktif: *${recap.totalActiveCount}x*")
            if (recap.totalCompletedCount > 0) {
                append(" (Selesai Pembinaan: ${recap.totalCompletedCount}x)")
            }
            append("\n")
        }
        return DEFAULT_DISCIPLINE_ACTIVITY_RECAP_WA_TEMPLATE
            .replace("[Nama Santri]", studentName.ifBlank { recap.studentName.ifBlank { "Santri" } })
            .replace("[NIS]", nis.ifBlank { "-" })
            .replace("[REKAP_RINGKAS]", compactSummary)
            .replace("[RINCIAN_KEGIATAN]", bulletLines)
            .replace("[STATUS_PEMBINAAN_BARIS]", statusLine)
            .replace("[Nama Pencatat]", recordedBy.ifBlank { "Pengurus Keamanan" })
    }

    fun formatPocketMoneyWeeklyScheduleWhatsAppMessage(
        student: Student,
        dailyLimit: Long,
        currentBalance: Long,
        officerName: String = "Pengurus Keuangan Santri",
        context: Context? = null,
        weeklyLimit: Long = com.example.data.model.PocketMoneyControlPolicyConfig.DEFAULT_WEEKLY_SPENDING_LIMIT,
        weeklyLimitStatusLabel: String? = null,
        updatedAtLabel: String? = null
    ): String {
        val template = resolveEffectiveTemplate(context, WaNotificationCategory.POCKET_MONEY_WEEKLY_SCHEDULE)
        return renderWaMessageTemplate(
            template = template,
            category = WaNotificationCategory.POCKET_MONEY_WEEKLY_SCHEDULE,
            student = student,
            walletBalance = currentBalance,
            unpaidInvoice = null,
            topicOrSchedule = WaNotificationCategory.POCKET_MONEY_WEEKLY_SCHEDULE.defaultScheduleOrTopic,
            dailyLimit = dailyLimit,
            officerName = officerName,
            weeklyLimit = weeklyLimit,
            weeklyLimitStatusLabel = weeklyLimitStatusLabel,
            updatedAtLabel = updatedAtLabel
        )
    }

    fun getImtihanSchedule(context: Context?): String {
        if (context == null) return DEFAULT_IMTIHAN_SCHEDULE
        return prefs(context).getString(KEY_IMTIHAN_SCHEDULE, null)
            ?.takeIf { it.isNotBlank() }
            ?: DEFAULT_IMTIHAN_SCHEDULE
    }

    fun getImtihanTime(context: Context?): String {
        if (context == null) return DEFAULT_IMTIHAN_TIME
        return prefs(context).getString(KEY_IMTIHAN_TIME, null)
            ?.takeIf { it.isNotBlank() }
            ?: DEFAULT_IMTIHAN_TIME
    }

    fun getImtihanSubjects(context: Context?): String {
        if (context == null) return DEFAULT_IMTIHAN_SUBJECTS
        return prefs(context).getString(KEY_IMTIHAN_SUBJECTS, null)
            ?.takeIf { it.isNotBlank() }
            ?: DEFAULT_IMTIHAN_SUBJECTS
    }

    fun saveImtihanDetails(
        context: Context?,
        schedule: String,
        time: String,
        subjects: String
    ) {
        if (context == null) return
        prefs(context).edit {
            val cleanSchedule = schedule.trim()
            val cleanTime = time.trim()
            val cleanSubjects = subjects.trim()
            if (cleanSchedule.isEmpty()) remove(KEY_IMTIHAN_SCHEDULE) else putString(KEY_IMTIHAN_SCHEDULE, cleanSchedule)
            if (cleanTime.isEmpty()) remove(KEY_IMTIHAN_TIME) else putString(KEY_IMTIHAN_TIME, cleanTime)
            if (cleanSubjects.isEmpty()) remove(KEY_IMTIHAN_SUBJECTS) else putString(KEY_IMTIHAN_SUBJECTS, cleanSubjects)
        }
        _templatesVersion.value = _templatesVersion.value + 1L
    }

    fun resetImtihanDetails(context: Context?) {
        if (context == null) return
        prefs(context).edit {
            remove(KEY_IMTIHAN_SCHEDULE)
            remove(KEY_IMTIHAN_TIME)
            remove(KEY_IMTIHAN_SUBJECTS)
        }
        _templatesVersion.value = _templatesVersion.value + 1L
    }

    fun formatIndonesianImtihanDateRange(startUtcMillis: Long, endUtcMillis: Long? = null): String {
        val utc = java.util.TimeZone.getTimeZone("UTC")
        val idLocale = java.util.Locale.forLanguageTag("id-ID")
        val dayFmt = java.text.SimpleDateFormat("EEEE", idLocale).apply { timeZone = utc }
        val monthFmt = java.text.SimpleDateFormat("MMMM", idLocale).apply { timeZone = utc }
        val startCal = java.util.Calendar.getInstance(utc).apply { timeInMillis = startUtcMillis }
        val endCal = java.util.Calendar.getInstance(utc).apply { timeInMillis = endUtcMillis ?: startUtcMillis }
        if (endCal.before(startCal)) {
            endCal.timeInMillis = startCal.timeInMillis
        }
        val startDayName = dayFmt.format(startCal.time).replaceFirstChar { it.uppercase(idLocale) }
        val endDayName = dayFmt.format(endCal.time).replaceFirstChar { it.uppercase(idLocale) }
        val startDayNum = startCal.get(java.util.Calendar.DAY_OF_MONTH)
        val endDayNum = endCal.get(java.util.Calendar.DAY_OF_MONTH)
        val startMonth = monthFmt.format(startCal.time).replaceFirstChar { it.uppercase(idLocale) }
        val endMonth = monthFmt.format(endCal.time).replaceFirstChar { it.uppercase(idLocale) }
        val startYear = startCal.get(java.util.Calendar.YEAR)
        val endYear = endCal.get(java.util.Calendar.YEAR)

        return when {
            startYear == endYear && startMonth == endMonth && startDayNum == endDayNum ->
                "$startDayName, $startDayNum $startMonth $startYear"
            startYear == endYear && startMonth == endMonth ->
                "$startDayName – $endDayName, $startDayNum – $endDayNum $startMonth $startYear"
            startYear == endYear ->
                "$startDayName – $endDayName, $startDayNum $startMonth – $endDayNum $endMonth $startYear"
            else ->
                "$startDayName – $endDayName, $startDayNum $startMonth $startYear – $endDayNum $endMonth $endYear"
        }
    }

    fun formatMaklumatImtihanWhatsAppMessage(
        student: Student,
        imtihanSchedule: String? = null,
        imtihanSubjects: String? = null,
        context: Context? = null,
        imtihanTime: String? = null
    ): String {
        val template = resolveEffectiveTemplate(context, WaNotificationCategory.MAKLUMAT_IMTIHAN_SANTRI)
        val effectiveSchedule = imtihanSchedule?.trim()?.takeIf { it.isNotBlank() }
            ?: getImtihanSchedule(context)
        val effectiveTime = imtihanTime?.trim()?.takeIf { it.isNotBlank() }
            ?: getImtihanTime(context)
        val effectiveSubjects = imtihanSubjects?.trim()?.takeIf { it.isNotBlank() }
            ?: getImtihanSubjects(context)
        return renderWaMessageTemplate(
            template = template,
            category = WaNotificationCategory.MAKLUMAT_IMTIHAN_SANTRI,
            student = student,
            walletBalance = student.pocketMoney,
            unpaidInvoice = null,
            topicOrSchedule = effectiveSchedule,
            imtihanSchedule = effectiveSchedule,
            imtihanSubjects = effectiveSubjects,
            imtihanTime = effectiveTime
        )
    }

    fun getUpdatedAt(context: Context): Long = prefs(context).getLong(KEY_UPDATED_AT, 0L)

    fun isPendingCloudSync(context: Context): Boolean = prefs(context).getBoolean(KEY_PENDING_CLOUD_SYNC, false)

    fun refreshPendingCloudSyncFlag(context: Context) {
        _pendingCloudSyncCount.value = if (isPendingCloudSync(context)) 1 else 0
    }

    fun markCloudSynced(context: Context, syncedAt: Long = getUpdatedAt(context).coerceAtLeast(System.currentTimeMillis())) {
        if (getUpdatedAt(context) <= syncedAt) {
            prefs(context).edit { putBoolean(KEY_PENDING_CLOUD_SYNC, false) }
            _pendingCloudSyncCount.value = 0
        }
    }

    fun resolveEffectiveTemplate(context: Context?, category: WaNotificationCategory): String {
        if (context != null) {
            runCatching { getCategoryTemplate(context, category) }.getOrNull()?.let { return it }
        }
        return buildDefaultWaTemplate(category)
    }

    fun toPlainNotificationText(waMarkdown: String): String {
        return waMarkdown
            .replace("────────────────────────", "")
            .replace("*", "")
            .replace(Regex("(?<=^|[\\s(])_|_(?=[\\s.,!?:;)]|$)"), "")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    fun getCategoryTemplate(context: Context, category: WaNotificationCategory): String? {
        return prefs(context).getString(KEY_CATEGORY_PREFIX + category.id, null)
            ?.takeIf { it.isNotBlank() }
    }

    fun saveCategoryTemplate(context: Context, category: WaNotificationCategory, template: String) {
        val cleaned = template.trim()
        if (cleaned.isEmpty()) return
        val now = System.currentTimeMillis()
        prefs(context).edit {
            putString(KEY_CATEGORY_PREFIX + category.id, cleaned)
            putLong(KEY_UPDATED_AT, now)
            putBoolean(KEY_PENDING_CLOUD_SYNC, true)
        }
        _pendingCloudSyncCount.value = 1
        _templatesVersion.value = _templatesVersion.value + 1L
        pushTemplatesToCloudAsync(context, now)
    }

    fun resetCategoryTemplate(context: Context, category: WaNotificationCategory) {
        val now = System.currentTimeMillis()
        prefs(context).edit {
            remove(KEY_CATEGORY_PREFIX + category.id)
            putLong(KEY_UPDATED_AT, now)
            putBoolean(KEY_PENDING_CLOUD_SYNC, true)
        }
        _pendingCloudSyncCount.value = 1
        _templatesVersion.value = _templatesVersion.value + 1L
        pushTemplatesToCloudAsync(context, now)
    }

    fun getCustomizedCategoryIds(context: Context): Set<String> {
        val all = prefs(context).all
        return all.keys
            .filter { it.startsWith(KEY_CATEGORY_PREFIX) && !(all[it] as? String).isNullOrBlank() }
            .map { it.removePrefix(KEY_CATEGORY_PREFIX) }
            .toSet()
    }

    fun getAllCategoryTemplatesMap(context: Context): Map<String, String> {
        val all = prefs(context).all
        return buildMap {
            for ((k, v) in all) {
                if (k.startsWith(KEY_CATEGORY_PREFIX)) {
                    val text = (v as? String)?.trim()
                    if (!text.isNullOrEmpty()) {
                        put(k.removePrefix(KEY_CATEGORY_PREFIX), text)
                    }
                }
            }
        }
    }

    fun getSavedCustomTemplates(context: Context): List<CustomWaTemplate> {
        val raw = prefs(context).getString(KEY_NAMED_TEMPLATES_JSON, null) ?: return emptyList()
        return parseNamedTemplatesJson(raw)
    }

    fun saveNamedTemplate(context: Context, name: String, content: String): List<CustomWaTemplate> {
        val cleanName = name.trim()
        val cleanContent = content.trim()
        if (cleanName.isEmpty() || cleanContent.isEmpty()) return getSavedCustomTemplates(context)

        val now = System.currentTimeMillis()
        val current = getSavedCustomTemplates(context).toMutableList()
        val existingIdx = current.indexOfFirst { it.name.equals(cleanName, ignoreCase = true) }
        val entry = CustomWaTemplate(
            id = if (existingIdx >= 0) current[existingIdx].id else "tpl_${UUID.randomUUID()}",
            name = cleanName,
            content = cleanContent,
            updatedAt = now
        )
        if (existingIdx >= 0) {
            current[existingIdx] = entry
        } else {
            current.add(0, entry)
        }
        prefs(context).edit {
            putString(KEY_NAMED_TEMPLATES_JSON, serializeNamedTemplatesJson(current))
            putLong(KEY_UPDATED_AT, now)
            putBoolean(KEY_PENDING_CLOUD_SYNC, true)
        }
        _pendingCloudSyncCount.value = 1
        _templatesVersion.value = _templatesVersion.value + 1L
        pushTemplatesToCloudAsync(context, now)
        return current
    }

    fun deleteNamedTemplate(context: Context, id: String): List<CustomWaTemplate> {
        val now = System.currentTimeMillis()
        val updated = getSavedCustomTemplates(context).filterNot { it.id == id }
        prefs(context).edit {
            putString(KEY_NAMED_TEMPLATES_JSON, serializeNamedTemplatesJson(updated))
            putLong(KEY_UPDATED_AT, now)
            putBoolean(KEY_PENDING_CLOUD_SYNC, true)
        }
        _pendingCloudSyncCount.value = 1
        _templatesVersion.value = _templatesVersion.value + 1L
        pushTemplatesToCloudAsync(context, now)
        return updated
    }

    fun buildCloudPayload(context: Context, updatedAt: Long = getUpdatedAt(context).takeIf { it > 0L } ?: System.currentTimeMillis()): Map<String, Any> {
        val catTemplates = getAllCategoryTemplatesMap(context)
        val namedJson = serializeNamedTemplatesJson(getSavedCustomTemplates(context))
        return mapOf(
            "id" to CLOUD_DOCUMENT_ID,
            "categoryTemplates" to catTemplates,
            "namedTemplatesJson" to namedJson,
            "updatedAt" to updatedAt,
            "serverTimestamp" to FieldValue.serverTimestamp()
        )
    }

    fun pushTemplatesToCloudAsync(context: Context, updatedAt: Long = System.currentTimeMillis()) {
        runCatching {
            val hasAuth = FirebaseAuth.getInstance().currentUser != null
            if (!hasAuth) return
            val dbId = context.applicationContext.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(dbId)
            val payload = buildCloudPayload(context, updatedAt)
            db.collection(CLOUD_COLLECTION).document(CLOUD_DOCUMENT_ID)
                .set(payload, SetOptions.merge())
                .addOnSuccessListener {
                    markCloudSynced(context, updatedAt)
                }
                .addOnFailureListener {
                    runCatching {
                        com.example.service.FirestoreTransactionSyncWorker.enqueueImmediateWhenOnline(
                            context.applicationContext,
                            "wa_templates_write"
                        )
                    }
                }
            // Mirror ke namespace Cloud bersama pesantren_data/al_mustaqim/wa_message_templates
            db.collection(CLOUD_SHARED_ROOT)
                .document(CLOUD_SHARED_INSTITUTION_DOC)
                .collection(CLOUD_COLLECTION)
                .document(CLOUD_DOCUMENT_ID)
                .set(payload, SetOptions.merge())
        }
    }

    /**
     * Rekonsiliasi template WA dari Cloud Firestore ke SharedPreferences lokal (Last-Write-Wins).
     * Melindungi perubahan lokal yang belum tersinkron apabila timestamp lokal lebih baru.
     */
    fun reconcileRemoteTemplates(
        context: Context,
        remoteCategoryTemplates: Map<String, String>,
        remoteNamedTemplatesJson: String?,
        remoteUpdatedAt: Long
    ): Boolean {
        val localUpdatedAt = getUpdatedAt(context)
        val hasPendingLocal = isPendingCloudSync(context)
        if (hasPendingLocal && localUpdatedAt > remoteUpdatedAt) {
            return false
        }

        val sp = prefs(context)
        val existingCatKeys = sp.all.keys.filter { it.startsWith(KEY_CATEGORY_PREFIX) }
        sp.edit {
            existingCatKeys.forEach { remove(it) }
            remoteCategoryTemplates.forEach { (catId, text) ->
                val clean = text.trim()
                if (catId.isNotBlank() && clean.isNotEmpty()) {
                    putString(KEY_CATEGORY_PREFIX + catId, clean)
                }
            }
            if (remoteNamedTemplatesJson != null) {
                val parsedNamed = parseNamedTemplatesJson(remoteNamedTemplatesJson)
                putString(KEY_NAMED_TEMPLATES_JSON, serializeNamedTemplatesJson(parsedNamed))
            }
            putLong(KEY_UPDATED_AT, maxOf(remoteUpdatedAt, System.currentTimeMillis()))
            putBoolean(KEY_PENDING_CLOUD_SYNC, false)
        }
        _pendingCloudSyncCount.value = 0
        _templatesVersion.value = _templatesVersion.value + 1L
        return true
    }

    internal fun serializeNamedTemplatesJson(templates: List<CustomWaTemplate>): String {
        val array = JSONArray()
        templates.forEach { tpl ->
            val obj = JSONObject()
            obj.put("id", tpl.id)
            obj.put("name", tpl.name)
            obj.put("content", tpl.content)
            obj.put("updatedAt", tpl.updatedAt)
            array.put(obj)
        }
        return array.toString()
    }

    internal fun parseNamedTemplatesJson(raw: String): List<CustomWaTemplate> {
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id").ifBlank { "tpl_$i" }
                    val name = obj.optString("name").trim()
                    val content = obj.optString("content").trim()
                    val updatedAt = obj.optLong("updatedAt", 0L)
                    if (name.isNotEmpty() && content.isNotEmpty()) {
                        add(CustomWaTemplate(id = id, name = name, content = content, updatedAt = updatedAt))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }
}
