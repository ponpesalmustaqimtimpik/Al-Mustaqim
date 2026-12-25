package com.example

import com.example.util.CrashReporter
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * CrashReporter harus tidak pernah melempar galat walau FirebaseApp belum terinisialisasi
 * (kondisi unit test dan build tanpa konfigurasi Firebase lengkap), karena semua panggilan
 * dibungkus runCatching agar tidak menggagalkan alur utama aplikasi.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CrashReporterTest {

    @Test
    fun initRecordLogAndSetUserRole_doNotThrowWithoutFirebaseApp() {
        CrashReporter.init()
        CrashReporter.record(IllegalStateException("uji crash reporter"), "unit-test")
        CrashReporter.log("pesan uji crash reporter")
        CrashReporter.setUserRole("SUPER_ADMIN")
        CrashReporter.setUserRole("STUDENT")
        CrashReporter.setUserRole(null)
        CrashReporter.setUserRole("")
    }
}
