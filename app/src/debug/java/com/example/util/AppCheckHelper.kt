package com.example.util

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private val DEBUG_TOKEN_UUID_REGEX = Regex(
    "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"
)

/**
 * Konfigurasi Firebase App Check khusus build DEBUG (memakai DebugAppCheckProviderFactory).
 * Provider debug tidak disertakan pada APK rilis.
 */
@SuppressLint("ApplySharedPref")
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        val isDebuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (!isDebuggable) {
            Log.e(TAG, "Refusing to install debug App Check provider in non-debuggable app.")
            return
        }

        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim()
        if (!debugToken.isNullOrEmpty() && DEBUG_TOKEN_UUID_REGEX.matches(debugToken)) {
            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            val prefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )
            // WAJIB commit() sinkron agar secret tersimpan sebelum provider factory membaca
            prefs.edit()
                .putString(DEBUG_SECRET_KEY, debugToken)
                .commit()
        } else if (!debugToken.isNullOrEmpty()) {
            Log.w(TAG, "Ignoring malformed debug token extra.")
        } else {
            Log.w(TAG, "No debug token found in Intent extra.")
        }

        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
            DebugAppCheckProviderFactory.getInstance()
        )
    } catch (t: Throwable) {
        Log.e(TAG, "Failed to initialize debug Firebase App Check", t)
    }
}
