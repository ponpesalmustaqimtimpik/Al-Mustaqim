package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.model.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

class AcademicDormRepository(
    private val core: SimpRepository
) {
    // ACADEMIC & MADIN 4 KELAS (1 Ula, 2 Wustho, 3 'Ulya, 4 Al-Jami'ah)
    val madinClasses = listOf(
        MadinClass("cls_01", "Kelas 1 Ula", "Ruang Ibnu Sina", 28),
        MadinClass("cls_02", "Kelas 2 Wustho", "Ruang Al-Ghazali", 30),
        MadinClass("cls_03", "Kelas 3 'Ulya", "Ruang Asy-Syafi'i", 25),
        MadinClass("cls_04", "Kelas 4 Al-Jami'ah", "Ruang An-Nawawi", 22)
    )

    internal val _hafalanRecords = MutableStateFlow<List<HafalanRecord>>(emptyList())
    val hafalanRecords: StateFlow<List<HafalanRecord>> = _hafalanRecords.asStateFlow()

    // JADWAL PELAJARAN HARIAN (DAILY LESSONS) 4 KELAS AKADEMIK
    internal val _dailyLessons = MutableStateFlow<List<DailyLesson>>(
        listOf(
            // KELAS 1 ULA
            DailyLesson("les_01", "Kelas 1 Ula", "Fiqih Dasar (Safinatun Najah)", "Fiqih & Ibadah", "Ust. Ahmad Al-Hafidz, Lc.", "07:30 - 09:00 WIB", "Ruang Ibnu Sina 01"),
            DailyLesson("les_02", "Kelas 1 Ula", "Nahwu Dasar (Al-Jurumiyyah)", "Gramatika Nahwu", "Ust. M. Syukron, S.Pd.", "09:15 - 10:45 WIB", "Ruang Ibnu Sina 01"),
            DailyLesson("les_03", "Kelas 1 Ula", "Aqidah & Tauhid (Aqidatul Awam)", "Tauhid Dasar", "Ustzah. Nurul Hidayah, S.Pd.I.", "13:30 - 15:00 WIB", "Ruang Ibnu Sina 01"),
            DailyLesson("les_04", "Kelas 1 Ula", "Sorogan Al-Qur'an & Tajwid Praktis", "Al-Qur'an & Tajwid", "Ust. H. Rahmat Hidayat, S.Kom.", "16:00 - 17:15 WIB", "Ruang Ibnu Sina 01"),
            // KELAS 2 WUSTHO
            DailyLesson("les_05", "Kelas 2 Wustho", "Fiqih & Adab (Sulam Taufiq)", "Fiqih Terapan", "Ust. M. Syukron, S.Pd.", "07:30 - 09:00 WIB", "Ruang Al-Ghazali 02"),
            DailyLesson("les_06", "Kelas 2 Wustho", "Shorof & Tashrif (Amtsilah Tashrifiyyah)", "Morfologi Shorof", "Ust. Zaenal Abidin, S.Ag.", "09:15 - 10:45 WIB", "Ruang Al-Ghazali 02"),
            DailyLesson("les_07", "Kelas 2 Wustho", "Hadits Shahih (Arbain Nawawi)", "Hadits Nabawi", "Ust. Ahmad Al-Hafidz, Lc.", "13:30 - 15:00 WIB", "Ruang Al-Ghazali 02"),
            DailyLesson("les_08", "Kelas 2 Wustho", "Sorogan Al-Qur'an & Matan Diniyah", "Al-Qur'an", "Ust. H. Rahmat Hidayat, S.Kom.", "16:00 - 17:15 WIB", "Ruang Al-Ghazali 02"),
            // KELAS 3 'ULYA
            DailyLesson("les_09", "Kelas 3 'Ulya", "Fiqih Muamalah (Fathul Qorib Al-Mujib)", "Fiqih Muamalah", "Ust. Zaenal Abidin, S.Ag.", "07:30 - 09:00 WIB", "Ruang Asy-Syafi'i 03"),
            DailyLesson("les_10", "Kelas 3 'Ulya", "Nahwu Lanjutan (Matan Al-Imrithi)", "Nahwu Lanjutan", "Ust. M. Syukron, S.Pd.", "09:15 - 10:45 WIB", "Ruang Asy-Syafi'i 03"),
            DailyLesson("les_11", "Kelas 3 'Ulya", "Adab Penuntut Ilmu (Ta'lim Muta'allim)", "Akhlaq & Adab", "Dr. K.H. Ahmad Mustaqim, M.Pd.I.", "13:30 - 15:00 WIB", "Ruang Asy-Syafi'i 03"),
            DailyLesson("les_12", "Kelas 3 'Ulya", "Nasehat Ruhani (Nashaihul 'Ibad)", "Tasawuf", "Dr. K.H. Ahmad Mustaqim, M.Pd.I.", "16:00 - 17:15 WIB", "Ruang Asy-Syafi'i 03"),
            // KELAS 4 AL-JAMI'AH
            DailyLesson("les_13", "Kelas 4 Al-Jami'ah", "Ushul Fiqih & Qawaid Fiqhiyyah (Al-Luma')", "Ushul Fiqih", "Dr. K.H. Ahmad Mustaqim, M.Pd.I.", "08:00 - 10:00 WIB", "Ruang An-Nawawi 04"),
            DailyLesson("les_14", "Kelas 4 Al-Jami'ah", "Hadits Hukum Ahkam (Bulughul Maram)", "Hadits Ahkam", "Ust. Zaenal Abidin, S.Ag.", "10:15 - 11:45 WIB", "Ruang An-Nawawi 04"),
            DailyLesson("les_15", "Kelas 4 Al-Jami'ah", "Syarah Fiqih Mendalam (Kasyifatus Saja)", "Fiqih Lanjutan", "Dr. K.H. Ahmad Mustaqim, M.Pd.I.", "13:30 - 15:00 WIB", "Ruang An-Nawawi 04"),
            DailyLesson("les_16", "Kelas 4 Al-Jami'ah", "Bahtsul Masail & Tafsir Ayat Ahkam", "Tafsir & Masail", "Dr. K.H. Ahmad Mustaqim, M.Pd.I.", "16:00 - 17:30 WIB", "Ruang An-Nawawi 04")
        )
    )
    val dailyLessons: StateFlow<List<DailyLesson>> = _dailyLessons.asStateFlow()

    internal val _madinSessions = MutableStateFlow<List<MadinSession>>(
        listOf(
            MadinSession("ses_01", "Ba'da Subuh", "04:00 - 05:30 WIB", "Kitab Fiqih Dasar", "K. Amin, Lc.", "Fiqih & Ibadah"),
            MadinSession("ses_02", "Ba'da Ashar", "16:00 - 17:00 WIB", "Kitab Al-Jurumiyyah / Nahwu Shorof", "Ust. M. Syukron, S.Pd.", "Gramatika Nahwu & Shorof"),
            MadinSession("ses_03", "Ba'da Maghrib Sorogan)", "18:00 - 19:00 WIB", "Sorogan Al-Qur'an & Tajwid (Setiap Hari)", "Ust. H. Rahmat Hidayat, S.Kom.", "Sorogan Al-Qur'an Rutin"),
            MadinSession("ses_04", "Ba'da Isya'", "20:00 - 21:30 WIB", "Kitab Ta'lim Muta'allim / Aqidatul Awam", "Dr. K.H. Ahmad Mustaqim, M.Pd.I.", "Akhlak & Tauhid")
        )
    )
    val madinSessions: StateFlow<List<MadinSession>> = _madinSessions.asStateFlow()

    val madinWeeklySchedule = listOf(
        MadinDailyScheduleItem("Senin", "Kitab Safinatun Naja (Fiqih)", "Kitab Al-Jurumiyyah (Nahwu)", "Sorogan Al-Qur'an & Tajwid (Rutin)", "Kitab Ta'lim Muta'allim (Akhlak)"),
        MadinDailyScheduleItem("Selasa", "Kitab Sulam Taufiq (Fiqih)", "Kitab Amtsilah Tashrifiyyah (Shorof)", "Sorogan Al-Qur'an & Tajwid (Rutin)", "Kitab Nashaihul 'Ibad (Nasehat)"),
        MadinDailyScheduleItem("Rabu", "Kitab Bidayatul Hidayah (Tasawuf)", "Kitab Al-Imrithi (Nahwu Lanjutan)", "Sorogan Al-Qur'an & Tajwid (Rutin)", "Kitab Fathul Qorib (Fiqih)"),
        MadinDailyScheduleItem("Kamis", "Kitab Taisirul Khalaq (Adab)", "Kitab Aqidatul Awam (Tauhid)", "Sorogan Al-Qur'an & Tajwid (Rutin)", "Simtuddurar / Maulid & Shalawat"),
        MadinDailyScheduleItem("Jumat", "Kajian Al-Kahfi & Yasin", "Mujahadah & Khotmil Qur'an", "Sorogan Al-Qur'an & Tajwid (Rutin)", "Malam Istighotsah & Doa Bersama"),
        MadinDailyScheduleItem("Sabtu", "Kitab Matan Ghoyah wat Taqrib", "Kitab Syu'abul Iman (Aqidah)", "Sorogan Al-Qur'an & Tajwid (Rutin)", "Kitab Bulughul Maram (Hadits)"),
        MadinDailyScheduleItem("Ahad", "Kitab Arbain Nawawi (Hadits)", "Bahasa Arab & Muhadatsah", "Sorogan Al-Qur'an & Tajwid (Rutin)", "Kitab Kasyifatus Saja (Fiqih)")
    )

    // MASTER DATA GURU, KITAB & KELAS MADIN (JADWAL PELAJARAN KELAS DINIYAH PONPES AL MUSTAQIM TAHUN 2026/2027)
    internal val _masterTeachers = MutableStateFlow<List<MasterTeacher>>(
        listOf(
            MasterTeacher("tch_001", "MDN-2026-01", "Bpk. Wisnu", "0812-2501-0001", "Akhlaq", "Kelas 1 & Kelas 2", "Aktif", "Pengampu Akhlaq Lil Banin I & II (Ba'da Ashar: Senin Kelas 1, Kamis Kelas 2)"),
            MasterTeacher("tch_002", "MDN-2026-02", "Bpk. Faizin", "0812-2501-0002", "Hadits", "Kelas 1 & Kelas 4", "Aktif", "Pengampu Tsalatsu Rosail & Bulughul Marom (Ba'da Ashar: Selasa Kelas 1, Senin Kelas 4)"),
            MasterTeacher("tch_003", "MDN-2026-03", "Bpk. Haryo", "0812-2501-0003", "Nahwu", "Kelas 1, Kelas 2 & Kelas 4", "Aktif", "Pengampu Asy Syabrowi, Al Jurumiyah & Imrithi (Rabu Kls 1, Selasa Kls 2, Senin Isya Kls 4)"),
            MasterTeacher("tch_004", "MDN-2026-04", "Ustazah Hasna", "0812-2501-0004", "Lughot", "Kelas 1", "Aktif", "Pengampu Ro'sun Sirah (Kamis Ba'da Ashar Kelas 1)"),
            MasterTeacher("tch_005", "MDN-2026-05", "Bpk. Mufadi", "0812-2501-0005", "Tauhid", "Kelas 1, Kelas 3 & Kelas 4", "Aktif", "Pengampu Aqidatul Awam, Tijanuddarori & Kitab Umum (Jum'at Kls 1, Sabtu Kls 3, Ahad Kls 4)"),
            MasterTeacher("tch_006", "MDN-2026-06", "Bpk. Mashudi", "0812-2501-0006", "Tarikh", "Kelas 1, Kelas 2, Kelas 3 & Kelas 4", "Aktif", "Pengampu Khulashoh I, II, III & Usfuriyah (Sabtu Kls 1, Ahad Kls 2, Jum'at Kls 3, Kamis Kls 4)"),
            MasterTeacher("tch_007", "MDN-2026-07", "Bpk. F. Muttaqin", "0812-2501-0007", "Shorof, Tauhid & Akhlaq", "Kelas 1, Kelas 2 & Kelas 4", "Aktif", "Pengampu Amtsilatutashrifiyah (Ahad Kls 1), Aqidatul Awam (Sabtu Kls 2), Ta'lim Muta'alim (Rabu Kls 4)"),
            MasterTeacher("tch_008", "MDN-2026-08", "Bpk. M. Irsyad", "0812-2501-0008", "Tajwid & Fiqh", "Kelas 1 & Kelas 4", "Aktif", "Pengampu Tanwirul Qori' (Senin Isya Kls 1) & Fatkhul Qarib (Selasa Ashar Kls 4)"),
            MasterTeacher("tch_009", "MDN-2026-09", "Bpk. Sriyanto", "0812-2501-0009", "Fiqh", "Kelas 1", "Aktif", "Pengampu Mabadi' Fiqih I (Selasa Ba'da Isya' Kelas 1)"),
            MasterTeacher("tch_010", "MDN-2026-10", "Gus Yasir", "0812-2501-0010", "Qiro'ah", "Semua Kelas (Kelas 1 - 4)", "Aktif", "Pengampu Qiro'ah Al-Qur'an (Rabu Ba'da Isya' Kelas 1, 2, 3, dan 4)"),
            MasterTeacher("tch_011", "MDN-2026-11", "Bpk. Muhammad Amin", "0812-2501-0011", "Aswaja, Hadits & Lughot", "Semua Kelas (Kelas 1 - 4)", "Aktif", "Pengampu Hujjah Ahlussunah Wal Jamaah (Ba'da Subuh), Durusul Arobiyah 1 (Jum'at Kls 2), Arba'in Nawawi (Senin Kls 3)"),
            MasterTeacher("tch_012", "MDN-2026-12", "Bpk. Muslimin", "0812-2501-0012", "Shorof & Tajwid", "Kelas 2, Kelas 3 & Kelas 4", "Aktif", "Pengampu Amtsilatutashrifiyah (Senin Kls 2, Kamis Kls 3), Syifaul Jinan (Selasa Isya Kls 2), Al Izzi (Jum'at Kls 4)"),
            MasterTeacher("tch_013", "MDN-2026-13", "Bpk. Amin M", "0812-2501-0013", "Hadits", "Kelas 2", "Aktif", "Pengampu Washiyatul Mustofa (Rabu Ba'da Ashar Kelas 2)"),
            MasterTeacher("tch_014", "MDN-2026-14", "Bpk. Alim Rois", "0812-2501-0014", "Fiqih & Nahwu", "Kelas 2 & Kelas 3", "Aktif", "Pengampu Mabadi' Fiqih II (Senin Isya Kls 2) & Al Jurumiyah (Selasa Ashar Kls 3)"),
            MasterTeacher("tch_015", "MDN-2026-15", "Bpk. Khalimi", "0812-2501-0015", "Akhlaq & Usul Fiqh", "Kelas 3 & Kelas 4", "Aktif", "Pengampu Ta'lim Muta'alim (Rabu Ashar Kls 3) & Usul Fiqh (Sabtu Ashar Kls 4)"),
            MasterTeacher("tch_016", "MDN-2026-16", "Ustazah Nova", "0812-2501-0016", "Lughot", "Kelas 3", "Aktif", "Pengampu Durusul Arobiyah 2 (Ahad Ba'da Ashar Kelas 3)"),
            MasterTeacher("tch_017", "MDN-2026-17", "Bpk. Umam", "0812-2501-0017", "Tajwid", "Kelas 3 & Kelas 4", "Aktif", "Pengampu Tuhfatul Athfal (Senin Isya Kls 3) & Jazariyah (Selasa Isya Kls 4)"),
            MasterTeacher("tch_018", "MDN-2026-18", "Bpk. Ikhwani", "0812-2501-0018", "Fiqh", "Kelas 3", "Aktif", "Pengampu Safinatunnajah (Selasa Ba'da Isya' Kelas 3)")
        )
    )
    val masterTeachers: StateFlow<List<MasterTeacher>> = _masterTeachers.asStateFlow()

    internal val _masterKitabs = MutableStateFlow<List<MasterKitab>>(
        listOf(
            // 1. FIQIH
            MasterKitab("ktb_001", "Mabadi' Fiqih I", "Umar Abdul Jabbar", "Fiqih", "Kelas 1", "Kitab Fiqih Kelas 1 (Selasa Ba'da Isya' - Bpk. Sriyanto)"),
            MasterKitab("ktb_002", "Mabadi' Fiqih II", "Umar Abdul Jabbar", "Fiqih", "Kelas 2", "Kitab Fiqih Kelas 2 (Senin Ba'da Isya' - Bpk. Alim Rois)"),
            MasterKitab("ktb_003", "Safinatunnajah", "Syeikh Salim bin Sumair Al-Hadhrami", "Fiqih", "Kelas 3", "Kitab Fiqih Kelas 3 (Selasa Ba'da Isya' - Bpk. Ikhwani)"),
            MasterKitab("ktb_004", "Fatkhul Qarib", "Syeikh Ibnu Qasim Al-Ghazi", "Fiqih", "Kelas 4", "Kitab Fiqih Kelas 4 (Selasa Ba'da Ashar - Bpk. M. Irsyad)"),
            // 2. AKHLAQ
            MasterKitab("ktb_005", "Akhlaq Lil Banin I", "Umar bin Ahmad Baraja", "Akhlaq", "Kelas 1", "Kitab Akhlaq Kelas 1 (Senin Ba'da Ashar - Bpk. Wisnu)"),
            MasterKitab("ktb_006", "Akhlaq Lil Banin II", "Umar bin Ahmad Baraja", "Akhlaq", "Kelas 2", "Kitab Akhlaq Kelas 2 (Kamis Ba'da Ashar - Bpk. Wisnu)"),
            MasterKitab("ktb_007", "Ta'lim Muta'alim", "Syeikh Az-Zarnuji", "Akhlaq", "Kelas 3 & Kelas 4", "Kitab Akhlaq Kelas 3 (Rabu Ashar - Bpk. Khalimi) & Kelas 4 (Rabu Ashar - Bpk. F. Muttaqin)"),
            // 3. TAUHID
            MasterKitab("ktb_008", "Aqidatul Awam", "Syeikh Ahmad Al-Marzuki", "Tauhid", "Kelas 1 & Kelas 2", "Kitab Tauhid Kelas 1 (Jum'at Ashar - Bpk. Mufadi) & Kelas 2 (Sabtu Ashar - Bpk. F. Muttaqin)"),
            MasterKitab("ktb_009", "Tijanuddarori", "Syeikh Nawawi Al-Bantani", "Tauhid", "Kelas 3", "Kitab Tauhid Kelas 3 (Sabtu Ba'da Ashar - Bpk. Mufadi)"),
            MasterKitab("ktb_010", "Kitab Umum (Tauhid)", "Kurikulum Diniyah Al Mustaqim", "Tauhid", "Kelas 4", "Kitab Tauhid Kelas 4 (Ahad Ba'da Ashar - Bpk. Mufadi)"),
            // 4. NAHWU
            MasterKitab("ktb_011", "Asy Syabrowi", "Syeikh Abdullah Asy-Syabrawi", "Nahwu", "Kelas 1", "Kitab Nahwu Kelas 1 (Rabu Ba'da Ashar - Bpk. Haryo)"),
            MasterKitab("ktb_012", "Al Jurumiyah", "Syeikh Ash-Shanhaji", "Nahwu", "Kelas 2 & Kelas 3", "Kitab Nahwu Kelas 2 (Selasa Ashar - Bpk. Haryo) & Kelas 3 (Selasa Ashar - Bpk. Alim Rois)"),
            MasterKitab("ktb_013", "Imrithi", "Syeikh Syarafuddin Yahya Al-Imrithi", "Nahwu", "Kelas 4", "Kitab Nahwu Kelas 4 (Senin Ba'da Isya' - Bpk. Haryo)"),
            // 5. SHOROF
            MasterKitab("ktb_014", "Amtsilatutashrifiyah", "KH. Muhammad Ma'shum bin Ali", "Shorof", "Kelas 1, Kelas 2 & Kelas 3", "Kitab Shorof Kelas 1 (Ahad - Bpk. F. Muttaqin), Kelas 2 (Senin - Bpk. Muslimin), Kelas 3 (Kamis - Bpk. Muslimin)"),
            MasterKitab("ktb_015", "Al Izzi", "Syeikh Izzuddin Abdul Wahhab Az-Zanjani", "Shorof", "Kelas 4", "Kitab Shorof Kelas 4 (Jum'at Ba'da Ashar - Bpk. Muslimin)"),
            // 6. TARIKH
            MasterKitab("ktb_016", "Khulashoh I", "Umar Abdul Jabbar", "Tarikh", "Kelas 1", "Kitab Tarikh Kelas 1 (Sabtu Ba'da Ashar - Bpk. Mashudi)"),
            MasterKitab("ktb_017", "Khulashoh II", "Umar Abdul Jabbar", "Tarikh", "Kelas 2", "Kitab Tarikh Kelas 2 (Ahad Ba'da Ashar - Bpk. Mashudi)"),
            MasterKitab("ktb_018", "Khulashoh III", "Umar Abdul Jabbar", "Tarikh", "Kelas 3", "Kitab Tarikh Kelas 3 (Jum'at Ba'da Ashar - Bpk. Mashudi)"),
            MasterKitab("ktb_019", "Usfuriyah", "Syeikh Muhammad bin Abu Bakar Al-Usfuri", "Tarikh", "Kelas 4", "Kitab Tarikh Kelas 4 (Kamis Ba'da Ashar - Bpk. Mashudi)"),
            // 7. HADITS
            MasterKitab("ktb_020", "Tsalatsu Rosail", "Kurikulum Diniyah Al Mustaqim", "Hadits", "Kelas 1", "Kitab Hadits Kelas 1 (Selasa Ba'da Ashar - Bpk. Faizin)"),
            MasterKitab("ktb_021", "Washiyatul Mustofa", "Syeikh Abdul Wahhab Asy-Sya'rani", "Hadits", "Kelas 2", "Kitab Hadits Kelas 2 (Rabu Ba'da Ashar - Bpk. Amin M)"),
            MasterKitab("ktb_022", "Arba'in Nawawi", "Imam An-Nawawi", "Hadits", "Kelas 3", "Kitab Hadits Kelas 3 (Senin Ba'da Ashar - Bpk. Muh Amin)"),
            MasterKitab("ktb_023", "Bulughul Marom", "Al-Hafizh Ibnu Hajar Al-Asqalani", "Hadits", "Kelas 4", "Kitab Hadits Kelas 4 (Senin Ba'da Ashar - Bpk. Faizin)"),
            // 8. TAJWID
            MasterKitab("ktb_024", "Tanwirul Qori'", "KH. Mundzir Nadzir", "Tajwid", "Kelas 1", "Kitab Tajwid Kelas 1 (Senin Ba'da Isya' - Bpk. M. Irsyad)"),
            MasterKitab("ktb_025", "Syifaul Jinan", "KH. Ahmad Muthohar", "Tajwid", "Kelas 2", "Kitab Tajwid Kelas 2 (Selasa Ba'da Isya' - Bpk. Muslimin)"),
            MasterKitab("ktb_026", "Tuhfatul Athfal", "Syeikh Sulaiman Al-Jamzuri", "Tajwid", "Kelas 3", "Kitab Tajwid Kelas 3 (Senin Ba'da Isya' - Bpk. Umam)"),
            MasterKitab("ktb_027", "Jazariyah", "Imam Ibnul Jazari", "Tajwid", "Kelas 4", "Kitab Tajwid Kelas 4 (Selasa Ba'da Isya' - Bpk. Umam)"),
            // 9. LUGHOT & USUL FIQH & ASWAJA
            MasterKitab("ktb_028", "Ro'sun Sirah", "Kurikulum Lughot Diniyah", "Lughot", "Kelas 1", "Kitab Lughot Kelas 1 (Kamis Ba'da Ashar - Ustazah Hasna)"),
            MasterKitab("ktb_029", "Durusul Arobiyah 1", "Syeikh Musthofa Al-Ghalayaini", "Lughot", "Kelas 2", "Kitab Lughot Kelas 2 (Jum'at Ba'da Ashar - Bpk. Muh Amin)"),
            MasterKitab("ktb_030", "Durusul Arobiyah 2", "Syeikh Musthofa Al-Ghalayaini", "Lughot", "Kelas 3", "Kitab Lughot Kelas 3 (Ahad Ba'da Ashar - Ustazah Nova)"),
            MasterKitab("ktb_031", "Usul Fiqh", "Syeikh Abdul Hamid Hakim", "Usul Fiqh", "Kelas 4", "Kitab Usul Fiqh / Lughot Kelas 4 (Sabtu Ba'da Ashar - Bpk. Khalimi)"),
            MasterKitab("ktb_032", "Hujjah Ahlussunah Wal Jamaah", "KH. Ali Maksum", "Aswaja", "Semua Kelas", "Kajian Rutin Ba'da Subuh Senin-Kamis & Sabtu bersama Bpk. Muhammad Amin")
        )
    )
    val masterKitabs: StateFlow<List<MasterKitab>> = _masterKitabs.asStateFlow()

    internal val _madinClassConfigs = MutableStateFlow<List<MadinClassConfig>>(
        defaultMadinClassConfigs2026()
    )
    val madinClassConfigs: StateFlow<List<MadinClassConfig>> = _madinClassConfigs.asStateFlow()

    // MANAJEMEN ASRAMA & KAMAR SANTRI
    internal val _dormRooms = MutableStateFlow<List<DormRoom>>(
        listOf(
            DormRoom("room_01", "Kamar Abu Bakar", "Komplek Al-Falah (Putra)", 8, "", "", Gender.PUTRA, "Lantai 2 Gedung Asrama Putra"),
            DormRoom("room_02", "Kamar Umar bin Khattab", "Komplek Al-Falah (Putra)", 8, "", "", Gender.PUTRA, "Lantai 2 Gedung Asrama Putra"),
            DormRoom("room_03", "Kamar Utsman bin Affan", "Komplek Al-Falah (Putra)", 8, "", "", Gender.PUTRA, "Lantai 2 Gedung Asrama Putra"),
            DormRoom("room_04", "Kamar Ali bin Abi Thalib", "Komplek Al-Falah (Putra)", 8, "", "", Gender.PUTRA, "Lantai 2 Gedung Asrama Putra"),
            DormRoom("room_05", "Kamar Sayyidah Khadijah", "Komplek Khadijah (Putri)", 8, "", "", Gender.PUTRI, "Lantai 2 Gedung Asrama Putri"),
            DormRoom("room_06", "Kamar Sayyidah Aisyah", "Komplek Khadijah (Putri)", 8, "", "", Gender.PUTRI, "Lantai 2 Gedung Asrama Putri"),
            DormRoom("room_07", "Kamar Hafshah binti Umar", "Komplek Khadijah (Putri)", 8, "", "", Gender.PUTRI, "Lantai 2 Gedung Asrama Putri"),
            DormRoom("room_08", "Kamar Ummu Salamah", "Komplek Khadijah (Putri)", 8, "", "", Gender.PUTRI, "Lantai 2 Gedung Asrama Putri")
        )
    )
    val dormRooms: StateFlow<List<DormRoom>> = _dormRooms.asStateFlow()

    // EVALUASI AKADEMIK & NILAI MADRASAH DINIYAH (MADIN)
    internal val _madinScores = MutableStateFlow<List<MadinScoreRecord>>(emptyList())
    val madinScores: StateFlow<List<MadinScoreRecord>> = _madinScores.asStateFlow()

    // JADWAL PIKET & RO'AN PESANTREN (SINKRONISASI ANTAR HP)
    internal val _piketAssignments = MutableStateFlow<List<DormPiketAssignment>>(emptyList())
    val piketAssignments: StateFlow<List<DormPiketAssignment>> = _piketAssignments.asStateFlow()

    // PERSISTENSI STATE LAYAR (Tiket Sambangan & Mutaba'ah Harian)
    internal val _sambanganTickets = MutableStateFlow<List<SambanganVisitTicket>>(emptyList())
    val sambanganTickets: StateFlow<List<SambanganVisitTicket>> = _sambanganTickets.asStateFlow()

    internal val _completedMutabaahIds = MutableStateFlow<Set<String>>(emptySet())
    val completedMutabaahIds: StateFlow<Set<String>> = _completedMutabaahIds.asStateFlow()

    internal val _studentDailyDays = MutableStateFlow<Map<String, Set<Int>>>(emptyMap())
    val studentDailyDays: StateFlow<Map<String, Set<Int>>> = _studentDailyDays.asStateFlow()

    internal fun seedInitialData() {
        _hafalanRecords.value = emptyList()
        _madinScores.value = emptyList()
    }

    internal fun defaultMadinClassConfigs2026(): List<MadinClassConfig> = listOf(
        MadinClassConfig(
            id = "cls_01",
            className = "Kelas 1",
            room = "Ruang Diniyah Kelas 1",
            waliKelasName = "Bpk. Wisnu",
            totalStudents = 28,
            session1Kitab = "Akhlaq (Akhlaq Lil Banin I) • Hadits (Tsalatsu Rosail) • Nahwu (Asy Syabrowi)",
            session1Teacher = "Bpk. Wisnu / Bpk. Faizin / Bpk. Haryo / Ustazah Hasna / Bpk. Mufadi / Bpk. Mashudi / Bpk. F. Muttaqin",
            session2Kitab = "Al Qur'an & Sholawat / Al Barzanji (Kamis)",
            session2Teacher = "Asatidz Al-Qur'an",
            session3Kitab = "Tajwid (Tanwirul Qori') • Fiqh (Mabadi' Fiqih I) • Qiro'ah",
            session3Teacher = "Bpk. M. Irsyad / Bpk. Sriyanto / Gus Yasir",
            session4Kitab = "Hujjah Ahlussunah Wal Jamaah • Ziarah/Yasin Tahlil • Yasin Fadhilah",
            session4Teacher = "Bpk. Muhammad Amin",
            academicYear = "2026/2027",
            weeklySchedule = listOf(
                MadinWeeklyDaySlot("SENIN", "Akhlaq", "Akhlaq Lil Banin I", "Bpk. Wisnu", "Al Qur'an", "Al Qur'an", "", "Tajwid", "Tanwirul Qori'", "Bpk. M. Irsyad", "Hujjah Ahlussunah Wal Jamaah", "Hujjah Ahlussunah Wal Jamaah", "Bpk. Muhammad Amin"),
                MadinWeeklyDaySlot("SELASA", "Hadits", "Tsalatsu rosail", "Bpk. Faizin", "Al Qur'an", "Al Qur'an", "", "Fiqh", "Mabadi' Fiqih I", "Bpk. Sriyanto", "Hujjah Ahlussunah Wal Jamaah", "Hujjah Ahlussunah Wal Jamaah", "Bpk. Muhammad Amin"),
                MadinWeeklyDaySlot("RABU", "Nahwu", "Asy Syabrowi", "Bpk. Haryo", "Al Qur'an", "Al Qur'an", "", "Qiro'ah", "Al Qur'an / Qiro'ah", "Gus Yasir", "Hujjah Ahlussunah Wal Jamaah", "Hujjah Ahlussunah Wal Jamaah", "Bpk. Muhammad Amin"),
                MadinWeeklyDaySlot("KAMIS", "Lughot", "Ro'sun Sirah", "Ustazah Hasna", "Sholawat / Al Barzanji", "Al Barzanji", "", "Tadarus Bersama", "Al Qur'an", "", "Hujjah Ahlussunah Wal Jamaah", "Hujjah Ahlussunah Wal Jamaah", "Bpk. Muhammad Amin"),
                MadinWeeklyDaySlot("JUM'AT", "Tauhid", "Aqidatul awam", "Bpk. Mufadi", "Al Qur'an", "Al Qur'an", "", "Kajian Umum", "Kajian Umum", "", "Ziarah/Yasin Tahlil", "Yasin & Tahlil", ""),
                MadinWeeklyDaySlot("SABTU", "Tarikh", "Khulashoh I", "Bpk. Mashudi", "Al Qur'an", "Al Qur'an", "", "Khitobah", "Khitobah", "", "Hujjah Ahlussunah Wal Jamaah", "Hujjah Ahlussunah Wal Jamaah", "Bpk. Muhammad Amin"),
                MadinWeeklyDaySlot("AHAD", "Shorof", "Amtsilatutashrifiyah", "Bpk. F. Muttaqin", "Al Qur'an", "Al Qur'an", "", "Mujahadah", "Mujahadah", "", "Yasin Fadhilah", "Yasin Fadhilah", "")
            )
        ),
        MadinClassConfig(
            id = "cls_02",
            className = "Kelas 2",
            room = "Ruang Diniyah Kelas 2",
            waliKelasName = "Bpk. Muslimin",
            totalStudents = 30,
            session1Kitab = "Shorof (Amtsilatutashrifiyah) • Nahwu (Al Jurumiyah) • Hadits (Washiyatul Mustofa)",
            session1Teacher = "Bpk. Muslimin / Bpk. Haryo / Bpk. Amin M / Bpk. Wisnu / Bpk. Muh Amin / Bpk. F. Muttaqin / Bpk. Mashudi",
            session2Kitab = "Al Qur'an & Sholawat / Al Barzanji (Kamis)",
            session2Teacher = "Asatidz Al-Qur'an",
            session3Kitab = "Fiqih (Mabadi' Fiqih II) • Tajwid (Syifaul Jinan) • Qiro'ah",
            session3Teacher = "Bpk. Alim Rois / Bpk. Muslimin / Gus Yasir",
            session4Kitab = "Hujjah Ahlussunah Wal Jamaah • Ziarah/Yasin Tahlil • Yasin Fadhilah",
            session4Teacher = "Bpk. Muhammad Amin",
            academicYear = "2026/2027",
            weeklySchedule = listOf(
                MadinWeeklyDaySlot("SENIN", "Shorof", "Amtsilatutashrifiyah", "Bpk. Muslimin", "Al Qur'an", "Al Qur'an", "", "Fiqih", "Mabadi' Fiqih II", "Bpk. Alim Rois", "Hujjah Ahlussunah Wal Jamaah", "Hujjah Ahlussunah Wal Jamaah", "Bpk. Muhammad Amin"),
                MadinWeeklyDaySlot("SELASA", "Nahwu", "Al Jurumiyah", "Bpk. Haryo", "Al Qur'an", "Al Qur'an", "", "Tajwid", "Syifaul Jinan", "Bpk. Muslimin", "Hujjah Ahlussunah Wal Jamaah", "Hujjah Ahlussunah Wal Jamaah", "Bpk. Muhammad Amin"),
                MadinWeeklyDaySlot("RABU", "Hadits", "Washiyatul Mustofa", "Bpk. Amin M", "Al Qur'an", "Al Qur'an", "", "Qiro'ah", "Al Qur'an / Qiro'ah", "Gus Yasir", "Hujjah Ahlussunah Wal Jamaah", "Hujjah Ahlussunah Wal Jamaah", "Bpk. Muhammad Amin"),
                MadinWeeklyDaySlot("KAMIS", "Akhlaq", "Akhlaq Lil Banin II", "Bpk. Wisnu", "Sholawat / Al Barzanji", "Al Barzanji", "", "Tadarus Bersama", "Al Qur'an", "", "Hujjah Ahlussunah Wal Jamaah", "Hujjah Ahlussunah Wal Jamaah", "Bpk. Muhammad Amin"),
                MadinWeeklyDaySlot("JUM'AT", "Lughot", "Durusul Arobiyah 1", "Bpk. Muh Amin", "Al Qur'an", "Al Qur'an", "", "Kajian Umum", "Kajian Umum", "", "Ziarah/Yasin Tahlil", "Yasin & Tahlil", ""),
                MadinWeeklyDaySlot("SABTU", "Tauhid", "Aqidatul Awam", "Bpk. F. Muttaqin", "Al Qur'an", "Al Qur'an", "", "Khitobah", "Khitobah", "", "Hujjah Ahlussunah Wal Jamaah", "Hujjah Ahlussunah Wal Jamaah", "Bpk. Muhammad Amin"),
                MadinWeeklyDaySlot("AHAD", "Tarikh", "Khulashoh II", "Bpk. Mashudi", "Al Qur'an", "Al Qur'an", "", "Mujahadah", "Mujahadah", "", "Yasin Fadhilah", "Yasin Fadhilah", "")
            )
        ),
        MadinClassConfig(
            id = "cls_03",
            className = "Kelas 3",
            room = "Ruang Diniyah Kelas 3",
            waliKelasName = "Bpk. Alim Rois",
            totalStudents = 25,
            session1Kitab = "Hadits (Arba'in Nawawi) • Nahwu (Al Jurumiyah) • Akhlaq (Ta'lim Muta'alim)",
            session1Teacher = "Bpk. Muh Amin / Bpk. Alim Rois / Bpk. Khalimi / Bpk. Muslimin / Bpk. Mashudi / Bpk. Mufadi / Ustazah Nova",
            session2Kitab = "Al Qur'an & Sholawat / Al Barzanji (Kamis)",
            session2Teacher = "Asatidz Al-Qur'an",
            session3Kitab = "Tajwid (Tuhfatul Athfal) • Fiqh (Safinatunnajah) • Qiro'ah",
            session3Teacher = "Bpk. Umam / Bpk. Ikhwani / Gus Yasir",
            session4Kitab = "Hujjah Ahlussunah Wal Jamaah • Ziarah/Yasin Tahlil • Yasin Fadhilah",
            session4Teacher = "Bpk. Muhammad Amin",
            academicYear = "2026/2027",
            weeklySchedule = listOf(
                MadinWeeklyDaySlot("SENIN", "Hadits", "Arba'in Nawawi", "Bpk. Muh Amin", "Al Qur'an", "Al Qur'an", "", "Tajwid", "Tuhfatul Athfal", "Bpk. Umam", "Hujjah Ahlussunah Wal Jamaah", "Hujjah Ahlussunah Wal Jamaah", "Bpk. Muhammad Amin"),
                MadinWeeklyDaySlot("SELASA", "Nahwu", "Al Jurumiyah", "Bpk. Alim Rois", "Al Qur'an", "Al Qur'an", "", "Fiqh", "Safinatunnajah", "Bpk. Ikhwani", "Hujjah Ahlussunah Wal Jamaah", "Hujjah Ahlussunah Wal Jamaah", "Bpk. Muhammad Amin"),
                MadinWeeklyDaySlot("RABU", "Akhlaq", "Ta'lim Muta'alim", "Bpk. Khalimi", "Al Qur'an", "Al Qur'an", "", "Qiro'ah", "Al Qur'an / Qiro'ah", "Gus Yasir", "Hujjah Ahlussunah Wal Jamaah", "Hujjah Ahlussunah Wal Jamaah", "Bpk. Muhammad Amin"),
                MadinWeeklyDaySlot("KAMIS", "Shorof", "Amtsilatutashrifiyah", "Bpk. Muslimin", "Sholawat / Al Barzanji", "Al Barzanji", "", "Tadarus Bersama", "Al Qur'an", "", "Hujjah Ahlussunah Wal Jamaah", "Hujjah Ahlussunah Wal Jamaah", "Bpk. Muhammad Amin"),
                MadinWeeklyDaySlot("JUM'AT", "Tarikh", "Khulashoh III", "Bpk. Mashudi", "Al Qur'an", "Al Qur'an", "", "Kajian Umum", "Kajian Umum", "", "Ziarah/Yasin Tahlil", "Yasin & Tahlil", ""),
                MadinWeeklyDaySlot("SABTU", "Tauhid", "Tijanuddarori", "Bpk. Mufadi", "Al Qur'an", "Al Qur'an", "", "Khitobah", "Khitobah", "", "Hujjah Ahlussunah Wal Jamaah", "Hujjah Ahlussunah Wal Jamaah", "Bpk. Muhammad Amin"),
                MadinWeeklyDaySlot("AHAD", "Lughot", "Durusul Arobiyah 2", "Ustazah Nova", "Al Qur'an", "Al Qur'an", "", "Mujahadah", "Mujahadah", "", "Yasin Fadhilah", "Yasin Fadhilah", "")
            )
        ),
        MadinClassConfig(
            id = "cls_04",
            className = "Kelas 4",
            room = "Ruang Diniyah Kelas 4",
            waliKelasName = "Bpk. Faizin",
            totalStudents = 22,
            session1Kitab = "Hadits (Bulughul Marom) • Fiqh (Fatkhul Qarib) • Akhlaq (Ta'lim Muta'alim)",
            session1Teacher = "Bpk. Faizin / Bpk. Irsyad / Bpk. F. Muttaqin / Bpk. Mashudi / Bpk. Muslimin / Bpk. Khalimi / Bpk. Mufadi",
            session2Kitab = "Al Qur'an & Sholawat / Al Barzanji (Kamis)",
            session2Teacher = "Asatidz Al-Qur'an",
            session3Kitab = "Nahwu (Imrithi) • Tajwid (Jazariyah) • Qiro'ah",
            session3Teacher = "Bpk. Haryo / Bpk. Umam / Gus Yasir",
            session4Kitab = "Hujjah Ahlussunah Wal Jamaah • Ziarah/Yasin Tahlil • Yasin Fadhilah",
            session4Teacher = "Bpk. Muhammad Amin",
            academicYear = "2026/2027",
            weeklySchedule = listOf(
                MadinWeeklyDaySlot("SENIN", "Hadits", "Bulughul Marom", "Bpk. Faizin", "Al Qur'an", "Al Qur'an", "", "Nahwu", "Imrithi", "Bpk. Haryo", "Hujjah Ahlussunah Wal Jamaah", "Hujjah Ahlussunah Wal Jamaah", "Bpk. Muhammad Amin"),
                MadinWeeklyDaySlot("SELASA", "Fiqh", "Fatkhul Qarib", "Bpk. Irsyad", "Al Qur'an", "Al Qur'an", "", "Tajwid", "Jazariyah", "Bpk. Umam", "Hujjah Ahlussunah Wal Jamaah", "Hujjah Ahlussunah Wal Jamaah", "Bpk. Muhammad Amin"),
                MadinWeeklyDaySlot("RABU", "Akhlaq", "Ta'lim Muta'alim", "Bpk. F. Muttaqin", "Al Qur'an", "Al Qur'an", "", "Qiro'ah", "Al Qur'an / Qiro'ah", "Gus Yasir", "Hujjah Ahlussunah Wal Jamaah", "Hujjah Ahlussunah Wal Jamaah", "Bpk. Muhammad Amin"),
                MadinWeeklyDaySlot("KAMIS", "Tarikh", "Usfuriyah", "Bpk. Mashudi", "Sholawat / Al Barzanji", "Al Barzanji", "", "Tadarus Bersama", "Al Qur'an", "", "Hujjah Ahlussunah Wal Jamaah", "Hujjah Ahlussunah Wal Jamaah", "Bpk. Muhammad Amin"),
                MadinWeeklyDaySlot("JUM'AT", "Shorof", "Al Izzi", "Bpk. Muslimin", "Al Qur'an", "Al Qur'an", "", "Kajian Umum", "Kajian Umum", "", "Ziarah/Yasin Tahlil", "Yasin & Tahlil", ""),
                MadinWeeklyDaySlot("SABTU", "Usul Fiqh", "Usul Fiqh", "Bpk. Khalimi", "Al Qur'an", "Al Qur'an", "", "Khitobah", "Khitobah", "", "Hujjah Ahlussunah Wal Jamaah", "Hujjah Ahlussunah Wal Jamaah", "Bpk. Muhammad Amin"),
                MadinWeeklyDaySlot("AHAD", "Tauhid", "Kitab Umum", "Bpk. Mufadi", "Al Qur'an", "Al Qur'an", "", "Mujahadah", "Mujahadah", "", "Yasin Fadhilah", "Yasin Fadhilah", "")
            )
        )
    )

    fun updateSambanganTickets(tickets: List<SambanganVisitTicket>) {
        _sambanganTickets.value = tickets
        core.triggerAutoSyncSnapshot("Update tiket sambangan (${tickets.size} tiket)")
    }

    fun updateCompletedMutabaahIds(ids: Set<String>) {
        _completedMutabaahIds.value = ids
        core.triggerAutoSyncSnapshot("Update capaian mutaba'ah mingguan (${ids.size} santri)")
    }

    fun updateStudentDailyDays(days: Map<String, Set<Int>>) {
        _studentDailyDays.value = days
        core.triggerAutoSyncSnapshot("Update checklist harian mutaba'ah")
    }

    // Hafalan Al-Qur'an
    fun addHafalanRecord(record: HafalanRecord) {
        _hafalanRecords.value = listOf(record) + _hafalanRecords.value
        if (record.status == HafalanStatus.APPROVED) {
            val juzIncrement = if (record.setoranType.contains("Muraja", ignoreCase = true) || record.setoranType.contains("Istima", ignoreCase = true)) {
                0.02
            } else {
                (record.pageCount / 20.0).coerceIn(0.05, 1.0)
            }
            core._students.value = core._students.value.map { st ->
                if (st.id == record.studentId) {
                    val rounded = kotlin.math.round((st.currentJuz + juzIncrement).coerceAtMost(30.0) * 100.0) / 100.0
                    val updatedSt = st.copy(currentJuz = rounded)
                    core.persistStudentsToRoom(listOf(updatedSt), isSynced = false)
                    core.syncStudentToCloud(updatedSt)
                    updatedSt
                } else st
            }
        }
        core.addAuditLog(core._currentUser.value.name, core._currentUser.value.role.title, "HAFALAN_RECORDED", "Mencatat ${record.setoranType} ${record.surahName} (${record.ayatStart}-${record.ayatEnd}) santri ${record.studentName}")
        syncHafalanToCloud(record)
        core.triggerAutoSyncSnapshot("Auto-sync setoran hafalan: ${record.studentName} (${record.surahName})")
    }

    fun approveHafalanRecord(recordId: String, newStatus: HafalanStatus) {
        var updatedRecord: HafalanRecord? = null
        var wasAlreadyApproved = false
        _hafalanRecords.value = _hafalanRecords.value.map {
            if (it.id == recordId) {
                wasAlreadyApproved = (it.status == HafalanStatus.APPROVED)
                val r = it.copy(status = newStatus)
                updatedRecord = r
                r
            } else it
        }
        val rec = updatedRecord
        if (rec != null && newStatus == HafalanStatus.APPROVED && !wasAlreadyApproved) {
            val juzIncrement = (rec.pageCount / 20.0).coerceIn(0.05, 1.0)
            core._students.value = core._students.value.map { st ->
                if (st.id == rec.studentId) {
                    val rounded = kotlin.math.round((st.currentJuz + juzIncrement).coerceAtMost(30.0) * 100.0) / 100.0
                    val updatedSt = st.copy(currentJuz = rounded)
                    core.persistStudentsToRoom(listOf(updatedSt), isSynced = false)
                    core.syncStudentToCloud(updatedSt)
                    updatedSt
                } else st
            }
        }
        core.addAuditLog(core._currentUser.value.name, core._currentUser.value.role.title, "HAFALAN_STATUS_UPDATED", "Memperbarui status setoran ID $recordId ke ${newStatus.title}")
        updatedRecord?.let { syncHafalanToCloud(it) }
        core.triggerAutoSyncSnapshot("Auto-sync verifikasi hafalan: ${newStatus.title}")
    }

    fun updateMadinSession(sessionId: String, newKitabTitle: String, newTeacherName: String, newCategory: String) {
        if (!core._currentUser.value.role.canManageMadinCurriculum) return
        _madinSessions.value = _madinSessions.value.map { session ->
            if (session.id == sessionId) {
                session.copy(
                    kitabTitle = newKitabTitle,
                    teacherName = newTeacherName,
                    category = newCategory
                )
            } else {
                session
            }
        }
        core.addAuditLog(core._currentUser.value.name, core._currentUser.value.role.title, "MADIN_CURRICULUM_UPDATED", "Pengaturan Kitab ($newKitabTitle) & Pengampu ($newTeacherName) diperbarui oleh Admin")
    }

    fun addMadinSession(sessionName: String, timeRange: String, kitabTitle: String, teacherName: String, category: String) {
        if (!core._currentUser.value.role.canManageMadinCurriculum) return
        val newSession = MadinSession(
            id = "ses_" + UUID.randomUUID().toString().take(6),
            sessionName = sessionName,
            timeRange = timeRange,
            kitabTitle = kitabTitle,
            teacherName = teacherName,
            category = category
        )
        _madinSessions.value = _madinSessions.value + newSession
        core.addAuditLog(core._currentUser.value.name, core._currentUser.value.role.title, "MADIN_CURRICULUM_ADDED", "Penambahan Kitab & Sesi Diniyah Baru oleh Admin: $sessionName ($kitabTitle)")
    }

    // Master Data Guru CRUD
    fun saveMasterTeacher(teacher: MasterTeacher, context: Context? = core.appContext, onComplete: (Boolean) -> Unit = {}) {
        val currentList = _masterTeachers.value.toMutableList()
        val index = currentList.indexOfFirst { it.id == teacher.id }
        if (index >= 0) {
            currentList[index] = teacher
        } else {
            currentList.add(0, teacher)
        }
        _masterTeachers.value = currentList

        core.addAuditLog(
            actor = core._currentUser.value.name,
            role = core._currentUser.value.role.title,
            actionType = "MASTER_TEACHER_SAVED",
            description = "Menyimpan master data guru ${teacher.name} (${teacher.specialization}) ke Firestore."
        )

        try {
            val db = core.getNamedFirestore(context ?: core.appContext) ?: run {
                onComplete(false)
                return
            }
            val docData = mapOf(
                "id" to teacher.id,
                "nip" to teacher.nip,
                "name" to teacher.name,
                "phone" to teacher.phone,
                "specialization" to teacher.specialization,
                "assignedClass" to teacher.assignedClass,
                "status" to teacher.status,
                "notes" to teacher.notes,
                "updatedAt" to System.currentTimeMillis()
            )
            db.collection("teachers").document(teacher.id)
                .set(docData, SetOptions.merge())
                .addOnSuccessListener { onComplete(true) }
                .addOnFailureListener { onComplete(false) }
        } catch (e: Exception) {
            onComplete(false)
        }
    }

    fun deleteMasterTeacher(teacherId: String, context: Context? = core.appContext, onComplete: (Boolean) -> Unit = {}) {
        val target = _masterTeachers.value.find { it.id == teacherId }
        _masterTeachers.value = _masterTeachers.value.filterNot { it.id == teacherId }
        core.addAuditLog(
            actor = core._currentUser.value.name,
            role = core._currentUser.value.role.title,
            actionType = "MASTER_TEACHER_DELETED",
            description = "Menghapus master guru ${target?.name ?: teacherId} dari Firestore."
        )
        try {
            val db = core.getNamedFirestore(context ?: core.appContext) ?: run {
                onComplete(false)
                return
            }
            db.collection("teachers").document(teacherId).delete()
                .addOnSuccessListener { onComplete(true) }
                .addOnFailureListener { onComplete(false) }
        } catch (e: Exception) {
            onComplete(false)
        }
    }

    // Master Data Kitab CRUD
    fun saveMasterKitab(kitab: MasterKitab, context: Context? = core.appContext, onComplete: (Boolean) -> Unit = {}) {
        val currentList = _masterKitabs.value.toMutableList()
        val index = currentList.indexOfFirst { it.id == kitab.id }
        if (index >= 0) {
            currentList[index] = kitab
        } else {
            currentList.add(0, kitab)
        }
        _masterKitabs.value = currentList

        core.addAuditLog(
            actor = core._currentUser.value.name,
            role = core._currentUser.value.role.title,
            actionType = "MASTER_KITAB_SAVED",
            description = "Menyimpan data kitab kuning '${kitab.title}' (${kitab.category}) ke Firestore."
        )

        try {
            val db = core.getNamedFirestore(context ?: core.appContext) ?: run {
                onComplete(false)
                return
            }
            val docData = mapOf(
                "id" to kitab.id,
                "title" to kitab.title,
                "author" to kitab.author,
                "category" to kitab.category,
                "targetClass" to kitab.targetClass,
                "description" to kitab.description,
                "updatedAt" to System.currentTimeMillis()
            )
            db.collection("kitab_list").document(kitab.id)
                .set(docData, SetOptions.merge())
                .addOnSuccessListener { onComplete(true) }
                .addOnFailureListener { onComplete(false) }
        } catch (e: Exception) {
            onComplete(false)
        }
    }

    fun deleteMasterKitab(kitabId: String, context: Context? = core.appContext, onComplete: (Boolean) -> Unit = {}) {
        val target = _masterKitabs.value.find { it.id == kitabId }
        _masterKitabs.value = _masterKitabs.value.filterNot { it.id == kitabId }
        core.addAuditLog(
            actor = core._currentUser.value.name,
            role = core._currentUser.value.role.title,
            actionType = "MASTER_KITAB_DELETED",
            description = "Menghapus kitab kuning '${target?.title ?: kitabId}' dari Firestore."
        )
        try {
            val db = core.getNamedFirestore(context ?: core.appContext) ?: run {
                onComplete(false)
                return
            }
            db.collection("kitab_list").document(kitabId).delete()
                .addOnSuccessListener { onComplete(true) }
                .addOnFailureListener { onComplete(false) }
        } catch (e: Exception) {
            onComplete(false)
        }
    }

    internal fun applyMadinClassConfigsToSessionsAndLessons(configs: List<MadinClassConfig>) {
        if (configs.isEmpty()) return

        val updatedLessons = mutableListOf<DailyLesson>()
        val timeSlots = listOf(
            "07:30 - 09:00 WIB",
            "09:15 - 10:45 WIB",
            "13:30 - 15:00 WIB",
            "16:00 - 17:15 WIB"
        )
        configs.forEachIndexed { classIdx, cfg ->
            val sessionPairs = listOf(
                cfg.session1Kitab to cfg.session1Teacher,
                cfg.session2Kitab to cfg.session2Teacher,
                cfg.session3Kitab to cfg.session3Teacher,
                cfg.session4Kitab to cfg.session4Teacher
            )
            sessionPairs.forEachIndexed { sIdx, (kitab, teacher) ->
                val lessonNum = classIdx * 4 + sIdx + 1
                val lessonId = String.format(Locale.US, "les_%02d", lessonNum)
                val matchedKitab = _masterKitabs.value.find {
                    kitab.contains(it.title, ignoreCase = true) || it.title.contains(kitab, ignoreCase = true)
                }
                val category = matchedKitab?.category ?: when (sIdx) {
                    0 -> "Fiqih & Ibadah"
                    1 -> "Gramatika Nahwu & Shorof"
                    2 -> "Sorogan Al-Qur'an & Tajwid"
                    else -> "Akhlaq & Tauhid"
                }
                updatedLessons.add(
                    DailyLesson(
                        lessonId,
                        cfg.className,
                        kitab.ifBlank { "Kajian Kitab Diniyah" },
                        category,
                        teacher.ifBlank { cfg.waliKelasName },
                        timeSlots.getOrElse(sIdx) { "08:00 - 09:30 WIB" },
                        cfg.room
                    )
                )
            }
        }
        if (updatedLessons.isNotEmpty()) {
            _dailyLessons.value = updatedLessons
        }

        val primaryCfg = configs.first()
        _madinSessions.value = listOf(
            MadinSession(
                id = "ses_01",
                sessionName = "Waktu 1 (Subuh)",
                timeRange = "05:30 - 06:30 WIB",
                kitabTitle = primaryCfg.session1Kitab.ifBlank { "Kitab Safinatun Naja / Fiqih Dasar" },
                teacherName = primaryCfg.session1Teacher.ifBlank { primaryCfg.waliKelasName },
                category = "Fiqih & Ibadah"
            ),
            MadinSession(
                id = "ses_02",
                sessionName = "Waktu 2 (Ashar)",
                timeRange = "16:00 - 17:00 WIB",
                kitabTitle = primaryCfg.session2Kitab.ifBlank { "Kitab Al-Jurumiyyah / Nahwu Shorof" },
                teacherName = primaryCfg.session2Teacher.ifBlank { primaryCfg.waliKelasName },
                category = "Gramatika Nahwu & Shorof"
            ),
            MadinSession(
                id = "ses_03",
                sessionName = "Waktu 3 (Bakda Maghrib Sorogan)",
                timeRange = "18:00 - 19:00 WIB",
                kitabTitle = primaryCfg.session3Kitab.ifBlank { "Sorogan Al-Qur'an & Tajwid (Setiap Hari)" },
                teacherName = primaryCfg.session3Teacher.ifBlank { primaryCfg.waliKelasName },
                category = "Sorogan Al-Qur'an Rutin"
            ),
            MadinSession(
                id = "ses_04",
                sessionName = "Waktu 4 (Isya')",
                timeRange = "20:00 - 21:30 WIB",
                kitabTitle = primaryCfg.session4Kitab.ifBlank { "Kitab Ta'lim Muta'allim / Aqidatul Awam" },
                teacherName = primaryCfg.session4Teacher.ifBlank { primaryCfg.waliKelasName },
                category = "Akhlak & Tauhid"
            )
        )
    }

    // Master 4 Kelas Madin Config CRUD
    fun saveMadinClassConfig(config: MadinClassConfig, context: Context? = core.appContext, onComplete: (Boolean) -> Unit = {}) {
        val currentList = _madinClassConfigs.value.toMutableList()
        val index = currentList.indexOfFirst { it.id == config.id }
        if (index >= 0) {
            currentList[index] = config
        } else {
            currentList.add(config)
        }
        _madinClassConfigs.value = currentList
        applyMadinClassConfigsToSessionsAndLessons(currentList)

        core.addAuditLog(
            actor = core._currentUser.value.name,
            role = core._currentUser.value.role.title,
            actionType = "MADIN_CLASS_CONFIG_SAVED",
            description = "Memperbarui konfigurasi kelas Madin '${config.className}' (${config.room}) di Firestore."
        )

        try {
            val db = core.getNamedFirestore(context ?: core.appContext) ?: run {
                onComplete(false)
                return
            }
            val docData = mapOf(
                "id" to config.id,
                "className" to config.className,
                "room" to config.room,
                "waliKelasName" to config.waliKelasName,
                "totalStudents" to config.totalStudents,
                "session1Kitab" to config.session1Kitab,
                "session1Teacher" to config.session1Teacher,
                "session2Kitab" to config.session2Kitab,
                "session2Teacher" to config.session2Teacher,
                "session3Kitab" to config.session3Kitab,
                "session3Teacher" to config.session3Teacher,
                "session4Kitab" to config.session4Kitab,
                "session4Teacher" to config.session4Teacher,
                "academicYear" to config.academicYear,
                "weeklySchedule" to config.weeklySchedule.map { slot ->
                    mapOf(
                        "dayName" to slot.dayName,
                        "asharSubject" to slot.asharSubject,
                        "asharKitab" to slot.asharKitab,
                        "asharTeacher" to slot.asharTeacher,
                        "maghribSubject" to slot.maghribSubject,
                        "maghribKitab" to slot.maghribKitab,
                        "maghribTeacher" to slot.maghribTeacher,
                        "isyaSubject" to slot.isyaSubject,
                        "isyaKitab" to slot.isyaKitab,
                        "isyaTeacher" to slot.isyaTeacher,
                        "subuhSubject" to slot.subuhSubject,
                        "subuhKitab" to slot.subuhKitab,
                        "subuhTeacher" to slot.subuhTeacher
                    )
                },
                "updatedAt" to System.currentTimeMillis()
            )
            db.collection("madin_classes").document(config.id)
                .set(docData, SetOptions.merge())
                .addOnSuccessListener { onComplete(true) }
                .addOnFailureListener { onComplete(false) }
        } catch (e: Exception) {
            onComplete(false)
        }
    }

    private fun sharedPiketSchedulesCollection(db: FirebaseFirestore) =
        db.collection("pesantren_data")
            .document("al_mustaqim")
            .collection("piket_schedules")

    fun updatePiketAssignmentsAndSync(assignments: List<DormPiketAssignment>) {
        val previousIds = _piketAssignments.value.map { it.id }.toSet()
        val nextIds = assignments.map { it.id }.toSet()
        val removedIds = previousIds - nextIds

        _piketAssignments.value = assignments
        assignments.forEach { syncPiketAssignmentToCloud(it) }
        if (removedIds.isNotEmpty()) {
            deleteRemovedPiketAssignmentsFromCloud(removedIds)
        }
        core.triggerAutoSyncSnapshot("Sinkronisasi jadwal piket & ro'an pesantren (${assignments.size} jadwal)")
    }

    /**
     * Menyelaraskan jadwal piket yang aktif saat data santri ditambah/diedit/dinonaktifkan.
     */
    fun reconcilePiketWithActiveStudents(
        students: List<Student>,
        syncIfChanged: Boolean = false
    ) {
        val current = _piketAssignments.value
        if (current.isEmpty() || students.isEmpty()) return
        val reconciled = PiketAutoGenerator.reconcileSchedulesWithActiveStudents(
            existingSchedules = current,
            allStudents = students
        )
        if (reconciled != current) {
            _piketAssignments.value = reconciled
            if (syncIfChanged) {
                reconciled.forEach { syncPiketAssignmentToCloud(it) }
            }
        }
    }

    private fun deleteRemovedPiketAssignmentsFromCloud(removedIds: Set<String>) {
        if (!core._autoSyncState.value.isAutoSyncEnabled) return
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val db = core.getNamedFirestore() ?: return
        removedIds.forEach { docId ->
            runCatching { sharedPiketSchedulesCollection(db).document(docId).delete() }
            runCatching { db.collection("piket_assignments").document(docId).delete() }
        }
    }

    private fun syncPiketAssignmentToCloud(assignment: DormPiketAssignment) {
        if (!core._autoSyncState.value.isAutoSyncEnabled) return
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val db = core.getNamedFirestore() ?: return
        val data = mapOf(
            "id" to assignment.id,
            "dayName" to assignment.dayName,
            "roomName" to assignment.roomName,
            "gender" to assignment.gender.name,
            "areaTask" to assignment.areaTask,
            "assignedStudentsCsv" to assignment.assignedStudents.joinToString("|"),
            "assignedStudentIdsCsv" to assignment.assignedStudentIds.joinToString("|"),
            "supervisorName" to assignment.supervisorName,
            "coordinatorName" to assignment.coordinatorName,
            "roanGroupName" to assignment.roanGroupName,
            "scheduleTimeWindow" to assignment.scheduleTimeWindow,
            "isCompleted" to assignment.isCompleted,
            "areaCategory" to assignment.areaCategory.name,
            "floorLevel" to assignment.floorLevel.name,
            "dormName" to assignment.dormName,
            "roomNumberLabel" to assignment.roomNumberLabel,
            "roomsPerDorm" to assignment.roomsPerDorm,
            "isSundayRoan" to assignment.isSundayRoan,
            "isAutoGenerated" to assignment.isAutoGenerated,
            "updatedAt" to System.currentTimeMillis()
        )
        runCatching {
            sharedPiketSchedulesCollection(db).document(assignment.id).set(data, SetOptions.merge())
        }
        runCatching {
            db.collection("piket_assignments").document(assignment.id).set(data, SetOptions.merge())
        }
    }

    internal fun syncHafalanToCloud(record: HafalanRecord) {
        if (!core._autoSyncState.value.isAutoSyncEnabled) return
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val db = core.getNamedFirestore() ?: return
        val data = mapOf(
            "id" to record.id,
            "studentId" to record.studentId,
            "studentName" to record.studentName,
            "surahName" to record.surahName,
            "surahNumber" to record.surahNumber,
            "ayatStart" to record.ayatStart,
            "ayatEnd" to record.ayatEnd,
            "juzNumber" to record.juzNumber,
            "setoranType" to record.setoranType,
            "kelancaran" to record.kelancaran,
            "status" to record.status.name,
            "teacherName" to record.teacherName,
            "timestamp" to record.timestamp,
            "updatedAt" to System.currentTimeMillis()
        )
        runCatching {
            db.collection("hafalan_records").document(record.id).set(data, SetOptions.merge())
        }
    }

    fun syncDormRoomToCloud(room: DormRoom) {
        if (!core._autoSyncState.value.isAutoSyncEnabled) return
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val db = core.getNamedFirestore() ?: return
        val data = mapOf(
            "id" to room.id,
            "namaKamar" to room.namaKamar,
            "namaGedung" to room.namaGedung,
            "kapasitasMaksimal" to room.kapasitasMaksimal,
            "idKetuaKamar" to room.idKetuaKamar,
            "namaKetuaKamar" to room.namaKetuaKamar,
            "gender" to room.gender.name,
            "description" to room.description,
            "updatedAt" to System.currentTimeMillis()
        )
        runCatching {
            db.collection("dorm_rooms").document(room.id).set(data, SetOptions.merge())
        }
    }

    fun syncMadinScoreToCloud(record: MadinScoreRecord) {
        if (!core._autoSyncState.value.isAutoSyncEnabled) return
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val db = core.getNamedFirestore() ?: return
        val data = mapOf(
            "id" to record.id,
            "studentId" to record.studentId,
            "studentName" to record.studentName,
            "studentNis" to record.studentNis,
            "classId" to record.classId,
            "className" to record.className,
            "kitabId" to record.kitabId,
            "kitabTitle" to record.kitabTitle,
            "kitabCategory" to record.kitabCategory,
            "teacherName" to record.teacherName,
            "dailyScore" to record.dailyScore,
            "examScore" to record.examScore,
            "semester" to record.semester,
            "academicYear" to record.academicYear,
            "notes" to record.notes,
            "recordedBy" to record.recordedBy,
            "updatedAt" to record.updatedAt
        )
        runCatching {
            db.collection("madin_scores").document(record.id).set(data, SetOptions.merge())
        }
    }

    // MANAJEMEN ASRAMA & KAMAR SANTRI
    enum class MoveRoomOutcome {
        SUCCESS,
        STUDENT_NOT_FOUND,
        ROOM_NOT_FOUND,
        SAME_ROOM,
        ROOM_CAPACITY_INVALID,
        ROOM_FULL
    }

    fun moveStudentRoomWithOutcome(
        studentId: String,
        targetRoomId: String,
        reason: String = "Pemerataan kapasitas asrama"
    ): MoveRoomOutcome {
        val targetRoom = _dormRooms.value.find { it.id == targetRoomId } ?: return MoveRoomOutcome.ROOM_NOT_FOUND
        val student = core._students.value.find { it.id == studentId } ?: return MoveRoomOutcome.STUDENT_NOT_FOUND
        val alreadyInTarget = findOccupantsForRoom(targetRoom, listOf(student)).isNotEmpty()
        if (alreadyInTarget) return MoveRoomOutcome.SAME_ROOM
        if (targetRoom.kapasitasMaksimal <= 0) return MoveRoomOutcome.ROOM_CAPACITY_INVALID

        val currentOccupants = findOccupantsForRoom(targetRoom, core._students.value).size
        if (currentOccupants >= targetRoom.kapasitasMaksimal) return MoveRoomOutcome.ROOM_FULL

        val oldRoomName = student.roomName
        val updatedStudent = student.copy(
            roomId = targetRoom.id,
            roomName = targetRoom.namaKamar
        )

        core._students.value = core._students.value.map {
            if (it.id == studentId) updatedStudent else it
        }
        core.persistStudentsToRoom(listOf(updatedStudent), isSynced = false)
        core.syncStudentToCloud(updatedStudent)

        core.addAuditLog(
            actor = core._currentUser.value.name.ifBlank { "Musyrif Asrama" },
            role = core._currentUser.value.role.title,
            actionType = "DORM_ROOM_MIGRATION",
            description = "Pindah Kamar Santri: ${student.fullName} dari '$oldRoomName' ke '${targetRoom.namaKamar}' (${targetRoom.namaGedung}). Alasan: $reason."
        )
        core.refreshAutoSyncMetrics("Mutasi kamar santri ${student.fullName} ke ${targetRoom.namaKamar}")
        return MoveRoomOutcome.SUCCESS
    }

    fun moveStudentRoom(studentId: String, targetRoomId: String, reason: String = "Pemerataan kapasitas asrama"): Boolean {
        return moveStudentRoomWithOutcome(studentId, targetRoomId, reason) == MoveRoomOutcome.SUCCESS
    }

    fun addDormRoom(room: DormRoom) {
        _dormRooms.value = _dormRooms.value + room
        syncDormRoomToCloud(room)
        core.triggerAutoSyncSnapshot("Tambah kamar asrama ${room.namaKamar}")
    }

    fun updateDormRoom(room: DormRoom) {
        _dormRooms.value = _dormRooms.value.map { if (it.id == room.id) room else it }
        syncDormRoomToCloud(room)
        core.triggerAutoSyncSnapshot("Update kamar asrama ${room.namaKamar}")
    }

    // EVALUASI NILAI MADRASAH DINIYAH (MADIN) & E-RAPOR
    fun saveMadinScore(record: MadinScoreRecord) {
        val existingIndex = _madinScores.value.indexOfFirst {
            it.id == record.id || (it.studentId == record.studentId && it.kitabId == record.kitabId && it.semester == record.semester)
        }
        if (existingIndex >= 0) {
            val updated = _madinScores.value.toMutableList()
            updated[existingIndex] = record
            _madinScores.value = updated
        } else {
            _madinScores.value = listOf(record) + _madinScores.value
        }
        syncMadinScoreToCloud(record)
        core.addAuditLog(
            actor = core._currentUser.value.name.ifBlank { "Wali Kelas Madin" },
            role = core._currentUser.value.role.title,
            actionType = "SAVE_MADIN_SCORE",
            description = "Simpan Nilai Diniyah: ${record.studentName} - ${record.kitabTitle} (Harian: ${record.dailyScore}, Imtihan: ${record.examScore}, Akhir: ${record.finalScore} / ${record.predikat})."
        )
        core.triggerAutoSyncSnapshot("Update nilai madin ${record.studentName}")
    }

    fun batchSaveMadinScores(records: List<MadinScoreRecord>) {
        val current = _madinScores.value.toMutableList()
        records.forEach { rec ->
            val idx = current.indexOfFirst {
                it.id == rec.id || (it.studentId == rec.studentId && it.kitabId == rec.kitabId && it.semester == rec.semester)
            }
            if (idx >= 0) {
                current[idx] = rec
            } else {
                current.add(0, rec)
            }
            syncMadinScoreToCloud(rec)
        }
        _madinScores.value = current
        core.triggerAutoSyncSnapshot("Simpan ${records.size} nilai ujian Madin")
    }

    fun getMadinScoresForStudent(studentId: String): List<MadinScoreRecord> {
        return _madinScores.value.filter { it.studentId == studentId }
    }

    internal fun pushAllToCloud() {
        _hafalanRecords.value.forEach { syncHafalanToCloud(it) }
        _piketAssignments.value.forEach { syncPiketAssignmentToCloud(it) }
        _dormRooms.value.forEach { syncDormRoomToCloud(it) }
        _madinScores.value.forEach { syncMadinScoreToCloud(it) }
    }

    internal fun attachListeners(
        db: FirebaseFirestore,
        activeListeners: MutableList<ListenerRegistration>
    ) {
        val activeUser = core._currentUser.value
        val isPersonalScope = core.isPersonalScopeFirestoreQuery()
        val linkedStudentId = activeUser.linkedStudentId?.takeIf { it.isNotBlank() }

        // 5. Real-time listener for Hafalan / Tahfidz records (scoped by studentId for Guardian/Student)
        val hafalanQuery = if (isPersonalScope) {
            linkedStudentId?.let { db.collection("hafalan_records").whereEqualTo("studentId", it) }
        } else {
            db.collection("hafalan_records")
        }
        hafalanQuery?.addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                val isAuthoritative = !snapshot.metadata.isFromCache
                if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                val remoteHafalan = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    if (id in core.legacyDemoIds) return@mapNotNull null
                    val studentId = doc.getString("studentId") ?: return@mapNotNull null
                    if (studentId in core.legacyDemoIds) return@mapNotNull null
                    val studentName = doc.getString("studentName") ?: "Santri"
                    val surahName = doc.getString("surahName") ?: "Al-Fatihah"
                    val statusStr = doc.getString("status") ?: "APPROVED"
                    val status = runCatching { HafalanStatus.valueOf(statusStr) }.getOrDefault(HafalanStatus.APPROVED)
                    HafalanRecord(
                        id = id,
                        studentId = studentId,
                        studentName = studentName,
                        surahName = surahName,
                        surahNumber = (doc.getLong("surahNumber") ?: 1L).toInt(),
                        ayatStart = (doc.getLong("ayatStart") ?: 1L).toInt(),
                        ayatEnd = (doc.getLong("ayatEnd") ?: 1L).toInt(),
                        juzNumber = (doc.getLong("juzNumber") ?: 30L).toInt(),
                        setoranType = doc.getString("setoranType") ?: "Setoran Baru",
                        kelancaran = doc.getString("kelancaran") ?: "Mumtaz",
                        tajwidScore = doc.getString("tajwidScore") ?: "A",
                        makhrajScore = doc.getString("makhrajScore") ?: "A",
                        adabScore = doc.getString("adabScore") ?: "A",
                        status = status,
                        teacherName = doc.getString("teacherName") ?: "Ustaz Pengampu",
                        notes = doc.getString("notes") ?: "",
                        timestamp = doc.getString("timestamp") ?: "Hari ini"
                    )
                }
                _hafalanRecords.value = reconcileCollectionSnapshot(
                    localItems = _hafalanRecords.value,
                    remoteItems = remoteHafalan,
                    isAuthoritativeFullSnapshot = isAuthoritative,
                    idSelector = { it.id }
                )
                core.refreshAutoSyncMetrics("Sinkronisasi real-time hafalan santri dari Cloud (${_hafalanRecords.value.size} data)")
            } catch (e: Exception) {
                Log.w("AcademicDormRepository", "Hafalan snapshot parse error", e)
            }
        }?.let { activeListeners.add(it) }

        fun parsePiketDocument(doc: com.google.firebase.firestore.DocumentSnapshot): DormPiketAssignment? {
            val id = doc.getString("id") ?: doc.id
            val dayName = doc.getString("dayName") ?: return null
            val roomName = doc.getString("roomName") ?: "Kamar Tidur & Lemari"
            val genderStr = doc.getString("gender") ?: "PUTRA"
            val gender = runCatching { Gender.valueOf(genderStr) }.getOrDefault(Gender.PUTRA)
            val areaTask = doc.getString("areaTask") ?: ""
            val membersStr = doc.getString("assignedStudentsCsv") ?: ""
            val assignedStudents = membersStr.split("|").map { it.trim() }.filter { it.isNotEmpty() }
            val memberIdsStr = doc.getString("assignedStudentIdsCsv") ?: ""
            val assignedStudentIds = memberIdsStr.split("|").map { it.trim() }.filter { it.isNotEmpty() }
            val supervisorName = doc.getString("supervisorName") ?: "Pengurus Kebersihan"
            val coordinatorName = doc.getString("coordinatorName") ?: ""
            val roanGroupName = doc.getString("roanGroupName") ?: ""
            val isCompleted = doc.getBoolean("isCompleted") ?: false
            val areaStr = doc.getString("areaCategory") ?: "ASRAMA"
            val areaCat = runCatching { PiketAreaCategory.valueOf(areaStr) }.getOrDefault(PiketAreaCategory.ASRAMA)
            val floorStr = doc.getString("floorLevel") ?: "LANTAI_1"
            val floor = runCatching { PiketBuildingFloor.valueOf(floorStr) }.getOrDefault(PiketBuildingFloor.LANTAI_1)
            val dormName = doc.getString("dormName") ?: "Seluruh Kamar Asrama"
            val roomNumberLabel = doc.getString("roomNumberLabel") ?: areaCat.label
            val roomsPerDorm = (doc.getLong("roomsPerDorm") ?: 3L).toInt()
            val isSundayRoan = doc.getBoolean("isSundayRoan") ?: (
                dayName.contains("Minggu", ignoreCase = true) ||
                    dayName.contains("Ahad", ignoreCase = true) ||
                    dayName.contains("Ro'an", ignoreCase = true) ||
                    dayName.contains("Roan", ignoreCase = true)
                )
            val isAutoGenerated = doc.getBoolean("isAutoGenerated") ?: true
            val scheduleTimeWindow = doc.getString("scheduleTimeWindow") ?: if (isSundayRoan) {
                PiketAutoGenerator.SUNDAY_ROAN_TIME_WINDOW
            } else {
                PiketAutoGenerator.DAILY_PIKET_TIME_WINDOW
            }
            val updatedAt = doc.getLong("updatedAt") ?: System.currentTimeMillis()
            return DormPiketAssignment(
                id = id,
                dayName = dayName,
                roomName = roomName,
                gender = gender,
                areaTask = areaTask,
                assignedStudents = assignedStudents,
                supervisorName = supervisorName,
                isCompleted = isCompleted,
                areaCategory = areaCat,
                floorLevel = floor,
                dormName = dormName,
                roomNumberLabel = roomNumberLabel,
                roomsPerDorm = roomsPerDorm,
                isSundayRoan = isSundayRoan,
                isAutoGenerated = isAutoGenerated,
                assignedStudentIds = assignedStudentIds,
                coordinatorName = coordinatorName,
                roanGroupName = roanGroupName,
                scheduleTimeWindow = scheduleTimeWindow,
                updatedAt = updatedAt
            )
        }

        // 8a. Primary Real-time listener for Jadwal Piket & Ro'an (pesantren_data/al_mustaqim/piket_schedules)
        val sharedPiketReg = sharedPiketSchedulesCollection(db).addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                val isAuthoritative = !snapshot.metadata.isFromCache
                if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                val remotePiket = snapshot.documents.mapNotNull { parsePiketDocument(it) }
                if (remotePiket.isNotEmpty() || isAuthoritative) {
                    val merged = reconcileCollectionSnapshot(
                        localItems = _piketAssignments.value,
                        remoteItems = remotePiket,
                        isAuthoritativeFullSnapshot = isAuthoritative,
                        idSelector = { it.id }
                    )
                    _piketAssignments.value = PiketAutoGenerator.reconcileSchedulesWithActiveStudents(
                        existingSchedules = merged,
                        allStudents = core._students.value
                    )
                    core.refreshAutoSyncMetrics("Jadwal piket & roan tersinkron (${_piketAssignments.value.size})")
                }
            } catch (e: Exception) {
                Log.w("AcademicDormRepository", "Shared piket snapshot parse error", e)
            }
        }
        activeListeners.add(sharedPiketReg)

        // 8b. Legacy mirror listener for Jadwal Piket & Ro'an (piket_assignments)
        val piketReg = db.collection("piket_assignments").addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                val isAuthoritative = !snapshot.metadata.isFromCache
                if (snapshot.isEmpty) return@addSnapshotListener
                if (_piketAssignments.value.isNotEmpty()) return@addSnapshotListener
                val remotePiket = snapshot.documents.mapNotNull { parsePiketDocument(it) }
                if (remotePiket.isNotEmpty()) {
                    val merged = reconcileCollectionSnapshot(
                        localItems = _piketAssignments.value,
                        remoteItems = remotePiket,
                        isAuthoritativeFullSnapshot = isAuthoritative,
                        idSelector = { it.id }
                    )
                    _piketAssignments.value = PiketAutoGenerator.reconcileSchedulesWithActiveStudents(
                        existingSchedules = merged,
                        allStudents = core._students.value
                    )
                    core.refreshAutoSyncMetrics("Jadwal piket tersinkron (${_piketAssignments.value.size})")
                }
            } catch (e: Exception) {
                Log.w("AcademicDormRepository", "Legacy piket snapshot parse error", e)
            }
        }
        activeListeners.add(piketReg)

        // 14. Real-time Dorm Rooms Listener
        val dormReg = db.collection("dorm_rooms").addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                val isAuthoritative = !snapshot.metadata.isFromCache
                if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                val remoteList = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    val namaKamar = doc.getString("namaKamar") ?: return@mapNotNull null
                    val genderStr = doc.getString("gender") ?: "PUTRA"
                    val gender = runCatching { Gender.valueOf(genderStr) }.getOrDefault(Gender.PUTRA)
                    DormRoom(
                        id = id,
                        namaKamar = namaKamar,
                        namaGedung = doc.getString("namaGedung") ?: "Gedung Asrama",
                        kapasitasMaksimal = (doc.getLong("kapasitasMaksimal") ?: 30L).toInt(),
                        idKetuaKamar = doc.getString("idKetuaKamar") ?: "",
                        namaKetuaKamar = doc.getString("namaKetuaKamar") ?: "",
                        gender = gender,
                        description = doc.getString("description") ?: ""
                    )
                }
                _dormRooms.value = reconcileCollectionSnapshot(
                    localItems = _dormRooms.value,
                    remoteItems = remoteList,
                    isAuthoritativeFullSnapshot = isAuthoritative && remoteList.isNotEmpty(),
                    idSelector = { it.id }
                )
                core.refreshAutoSyncMetrics("Data Asrama tersinkron (${_dormRooms.value.size})")
            } catch (e: Exception) {
                Log.w("AcademicDormRepository", "Dorm rooms snapshot parse error", e)
            }
        }
        activeListeners.add(dormReg)

        // 15. Real-time Madin Scores Listener (scoped by studentId for Guardian/Student)
        val madinScoreQuery = if (isPersonalScope) {
            linkedStudentId?.let { db.collection("madin_scores").whereEqualTo("studentId", it) }
        } else {
            db.collection("madin_scores")
        }
        madinScoreQuery?.addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                val isAuthoritative = !snapshot.metadata.isFromCache
                if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                val remoteList = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    if (id in core.legacyDemoIds) return@mapNotNull null
                    val stId = doc.getString("studentId") ?: return@mapNotNull null
                    if (stId in core.legacyDemoIds) return@mapNotNull null
                    MadinScoreRecord(
                        id = id,
                        studentId = stId,
                        studentName = doc.getString("studentName") ?: "Santri",
                        studentNis = doc.getString("studentNis") ?: "",
                        classId = doc.getString("classId") ?: "cls_01",
                        className = doc.getString("className") ?: "",
                        kitabId = doc.getString("kitabId") ?: "",
                        kitabTitle = doc.getString("kitabTitle") ?: "",
                        kitabCategory = doc.getString("kitabCategory") ?: "Fiqih",
                        teacherName = doc.getString("teacherName") ?: "Ust. M. Syafi'i",
                        dailyScore = (doc.getLong("dailyScore") ?: 85L).toInt(),
                        examScore = (doc.getLong("examScore") ?: 85L).toInt(),
                        semester = doc.getString("semester") ?: "Semester 1 (Ganjil)",
                        academicYear = doc.getString("academicYear") ?: "2026/2027",
                        notes = doc.getString("notes") ?: "",
                        recordedBy = doc.getString("recordedBy") ?: "Wali Kelas Madin",
                        updatedAt = doc.getLong("updatedAt") ?: System.currentTimeMillis()
                    )
                }
                _madinScores.value = reconcileCollectionSnapshot(
                    localItems = _madinScores.value,
                    remoteItems = remoteList,
                    isAuthoritativeFullSnapshot = isAuthoritative,
                    idSelector = { it.id }
                )
                core.refreshAutoSyncMetrics("Nilai Madin tersinkron (${_madinScores.value.size})")
            } catch (e: Exception) {
                Log.w("AcademicDormRepository", "Madin scores snapshot parse error", e)
            }
        }?.let { activeListeners.add(it) }

        // 21a. Master Teachers Listener
        val teachersReg = db.collection("teachers").addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                val isAuthoritative = !snapshot.metadata.isFromCache
                if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                val remoteList = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    val name = doc.getString("name") ?: return@mapNotNull null
                    MasterTeacher(
                        id = id,
                        nip = doc.getString("nip") ?: "",
                        name = name,
                        phone = doc.getString("phone") ?: "",
                        specialization = doc.getString("specialization") ?: "",
                        assignedClass = doc.getString("assignedClass") ?: "Kelas 1 Ula",
                        status = doc.getString("status") ?: "Aktif",
                        notes = doc.getString("notes") ?: ""
                    )
                }
                _masterTeachers.value = reconcileCollectionSnapshot(
                    localItems = _masterTeachers.value,
                    remoteItems = remoteList,
                    isAuthoritativeFullSnapshot = isAuthoritative && remoteList.isNotEmpty(),
                    idSelector = { it.id }
                )
            } catch (e: Exception) {
                Log.w("AcademicDormRepository", "Teachers snapshot parse error", e)
            }
        }
        activeListeners.add(teachersReg)

        // 21b. Master Kitabs Listener
        val kitabReg = db.collection("kitab_list").addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                val isAuthoritative = !snapshot.metadata.isFromCache
                if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                val remoteList = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    val title = doc.getString("title") ?: return@mapNotNull null
                    MasterKitab(
                        id = id,
                        title = title,
                        author = doc.getString("author") ?: "",
                        category = doc.getString("category") ?: "Fiqih",
                        targetClass = doc.getString("targetClass") ?: "Kelas 1 Ula",
                        description = doc.getString("description") ?: ""
                    )
                }
                _masterKitabs.value = reconcileCollectionSnapshot(
                    localItems = _masterKitabs.value,
                    remoteItems = remoteList,
                    isAuthoritativeFullSnapshot = isAuthoritative && remoteList.isNotEmpty(),
                    idSelector = { it.id }
                )
            } catch (e: Exception) {
                Log.w("AcademicDormRepository", "Kitab snapshot parse error", e)
            }
        }
        activeListeners.add(kitabReg)

        // 21c. Madin Classes Listener
        val madinClassesReg = db.collection("madin_classes").addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                val isAuthoritative = !snapshot.metadata.isFromCache
                if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                val defaultsById = defaultMadinClassConfigs2026().associateBy { it.id }
                val remoteList = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    val className = doc.getString("className") ?: return@mapNotNull null
                    val defaultCfg = defaultsById[id]
                    val rawWeekly = doc.get("weeklySchedule") as? List<*>
                    val parsedWeekly = rawWeekly?.mapNotNull { item ->
                        val map = item as? Map<*, *> ?: return@mapNotNull null
                        MadinWeeklyDaySlot(
                            dayName = (map["dayName"] as? String) ?: "",
                            asharSubject = (map["asharSubject"] as? String) ?: "",
                            asharKitab = (map["asharKitab"] as? String) ?: "",
                            asharTeacher = (map["asharTeacher"] as? String) ?: "",
                            maghribSubject = (map["maghribSubject"] as? String) ?: "Al Qur'an",
                            maghribKitab = (map["maghribKitab"] as? String) ?: "",
                            maghribTeacher = (map["maghribTeacher"] as? String) ?: "",
                            isyaSubject = (map["isyaSubject"] as? String) ?: "",
                            isyaKitab = (map["isyaKitab"] as? String) ?: "",
                            isyaTeacher = (map["isyaTeacher"] as? String) ?: "",
                            subuhSubject = (map["subuhSubject"] as? String) ?: "",
                            subuhKitab = (map["subuhKitab"] as? String) ?: "",
                            subuhTeacher = (map["subuhTeacher"] as? String) ?: ""
                        )
                    }?.takeIf { it.isNotEmpty() } ?: defaultCfg?.weeklySchedule.orEmpty()

                    MadinClassConfig(
                        id = id,
                        className = className,
                        room = doc.getString("room") ?: defaultCfg?.room.orEmpty(),
                        waliKelasName = doc.getString("waliKelasName") ?: defaultCfg?.waliKelasName.orEmpty(),
                        totalStudents = (doc.getLong("totalStudents") ?: 25L).toInt(),
                        session1Kitab = doc.getString("session1Kitab") ?: defaultCfg?.session1Kitab.orEmpty(),
                        session1Teacher = doc.getString("session1Teacher") ?: defaultCfg?.session1Teacher.orEmpty(),
                        session2Kitab = doc.getString("session2Kitab") ?: defaultCfg?.session2Kitab.orEmpty(),
                        session2Teacher = doc.getString("session2Teacher") ?: defaultCfg?.session2Teacher.orEmpty(),
                        session3Kitab = doc.getString("session3Kitab") ?: defaultCfg?.session3Kitab.orEmpty(),
                        session3Teacher = doc.getString("session3Teacher") ?: defaultCfg?.session3Teacher.orEmpty(),
                        session4Kitab = doc.getString("session4Kitab") ?: defaultCfg?.session4Kitab.orEmpty(),
                        session4Teacher = doc.getString("session4Teacher") ?: defaultCfg?.session4Teacher.orEmpty(),
                        academicYear = doc.getString("academicYear") ?: "2026/2027",
                        weeklySchedule = parsedWeekly
                    )
                }
                if (remoteList.isNotEmpty()) {
                    val updatedConfigs = reconcileCollectionSnapshot(
                        localItems = _madinClassConfigs.value,
                        remoteItems = remoteList,
                        isAuthoritativeFullSnapshot = isAuthoritative,
                        idSelector = { it.id }
                    )
                    _madinClassConfigs.value = updatedConfigs
                    applyMadinClassConfigsToSessionsAndLessons(updatedConfigs)
                }
            } catch (e: Exception) {
                Log.w("AcademicDormRepository", "Madin classes snapshot parse error", e)
            }
        }
        activeListeners.add(madinClassesReg)
    }

    companion object {
        const val SHARED_PIKET_COLLECTION_PATH = PiketAutoGenerator.CLOUD_PIKET_COLLECTION_PATH
    }
}
