package com.example.util

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.R
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

/**
 * Konfigurasi Firebase App Check khusus build RELEASE.
 * Hanya menggunakan RecaptchaAppCheckProviderFactory tanpa dependensi provider debug.
 */
fun configureAppCheck(context: Context, @Suppress("UNUSED_PARAMETER") intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        val siteKey = runCatching { context.getString(R.string.recaptcha_site_key) }.getOrDefault("")
        if (siteKey.isNotBlank()) {
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                RecaptchaAppCheckProviderFactory.getInstance(siteKey)
            )
        } else {
            Log.e(TAG, "recaptcha_site_key resource string is blank.")
        }
    } catch (t: Throwable) {
        Log.e(TAG, "Failed to initialize release Firebase App Check", t)
    }
}
