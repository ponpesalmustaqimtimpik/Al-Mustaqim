package com.example.util

import com.example.BuildConfig
import com.google.firebase.crashlytics.FirebaseCrashlytics

/**
 * Pelaporan crash non-fatal ke Firebase Crashlytics.
 *
 * Semua panggilan dibungkus [runCatching] sehingga aman dipanggil kapan pun — termasuk saat
 * FirebaseApp belum terinisialisasi (unit test, build tanpa google-services lengkap, atau
 * kegagalan inisialisasi awal aplikasi) — dan tidak pernah menggagalkan alur utama aplikasi.
 * Crash fatal (uncaught exception) sudah ditangani otomatis oleh FirebaseInitProvider
 * Crashlytics; utilitas ini hanya untuk `recordException` non-fatal dan kunci konteks.
 *
 * Data pribadi tidak boleh dikirim: hanya nama peran (mis. "SUPER_ADMIN"/"guest") sebagai
 * kunci konteks, tidak pernah nama pengguna, email, atau isi data santri/keuangan.
 */
object CrashReporter {

    fun init() {
        runCatching {
            val crashlytics = FirebaseCrashlytics.getInstance()
            crashlytics.setCrashlyticsCollectionEnabled(true)
            crashlytics.setCustomKey(
                "build_type",
                if (BuildConfig.DEBUG) "debug" else "release"
            )
        }
    }

    fun record(throwable: Throwable, context: String? = null) {
        runCatching {
            val crashlytics = FirebaseCrashlytics.getInstance()
            context?.takeIf { it.isNotBlank() }?.let {
                crashlytics.setCustomKey("error_context", it)
            }
            crashlytics.recordException(throwable)
        }
    }

    fun log(message: String) {
        runCatching {
            FirebaseCrashlytics.getInstance().log(message)
        }
    }

    /** Kunci peran sesi aktif untuk pengelompokan crash; `null`/kosong berarti tamu (setelah logout). */
    fun setUserRole(roleName: String?) {
        runCatching {
            FirebaseCrashlytics.getInstance().setCustomKey(
                "user_role",
                roleName?.takeIf { it.isNotBlank() } ?: "guest"
            )
        }
    }
}
