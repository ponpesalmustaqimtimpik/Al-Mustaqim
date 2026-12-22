package com.example.util

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

private const val TAG = "BiometricAuthManager"
private const val PREFS_NAME = "simp_biometric_prefs"
private const val KEY_LINKED_USER_ID = "linked_user_id"
private const val KEY_LINKED_USER_NAME = "linked_user_name"
private const val KEY_LINKED_USER_ROLE = "linked_user_role"

sealed class BiometricStatus {
    object Available : BiometricStatus()
    data class Unavailable(val reason: String, val isEnrollmentNeeded: Boolean = false) : BiometricStatus()
}

data class BiometricUserBinding(
    val userId: String,
    val userName: String,
    val userRole: String
)

class BiometricAuthManager(context: Context) {
    private val appContext: Context = context.applicationContext ?: context

    private fun getPrefs(): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(appContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()

            EncryptedSharedPreferences.create(
                appContext,
                PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to initialize EncryptedSharedPreferences, falling back to MODE_PRIVATE", t)
            runCatching { appContext.deleteSharedPreferences(PREFS_NAME) }
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }
    }

    fun checkBiometricAvailability(): BiometricStatus {
        return try {
            val biometricManager = BiometricManager.from(appContext)
            val authenticators = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK
            } else {
                BiometricManager.Authenticators.BIOMETRIC_STRONG
            }

            when (biometricManager.canAuthenticate(authenticators)) {
                BiometricManager.BIOMETRIC_SUCCESS -> BiometricStatus.Available
                BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> BiometricStatus.Unavailable("Perangkat tidak memiliki sensor biometrik.", false)
                BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> BiometricStatus.Unavailable("Sensor biometrik sedang tidak tersedia.", false)
                BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricStatus.Unavailable(
                    "Sidik jari / wajah belum didaftarkan pada pengaturan HP.",
                    isEnrollmentNeeded = true
                )
                else -> BiometricStatus.Unavailable("Autentikasi biometrik tidak didukung pada perangkat ini.", false)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "checkBiometricAvailability failed safely", t)
            BiometricStatus.Unavailable("Sensor biometrik tidak tersedia pada perangkat ini.", false)
        }
    }

    fun openBiometricSettings() {
        try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Intent(Settings.ACTION_BIOMETRIC_ENROLL).apply {
                    putExtra(
                        Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED,
                        BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK
                    )
                }
            } else {
                Intent(Settings.ACTION_SECURITY_SETTINGS)
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(intent)
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to open biometric settings intent", e)
            try {
                val fallbackIntent = Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                appContext.startActivity(fallbackIntent)
            } catch (ex: Throwable) {
                Log.e(TAG, "Failed to open fallback security settings", ex)
            }
        }
    }

    fun saveBiometricBinding(userId: String, userName: String, userRole: String) {
        try {
            getPrefs().edit()
                .putString(KEY_LINKED_USER_ID, userId)
                .putString(KEY_LINKED_USER_NAME, userName)
                .putString(KEY_LINKED_USER_ROLE, userRole)
                .apply()
        } catch (t: Throwable) {
            Log.w(TAG, "Retrying biometric binding save after clearing corrupted prefs", t)
            runCatching { appContext.deleteSharedPreferences(PREFS_NAME) }
            runCatching {
                appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                    .putString(KEY_LINKED_USER_ID, userId)
                    .putString(KEY_LINKED_USER_NAME, userName)
                    .putString(KEY_LINKED_USER_ROLE, userRole)
                    .apply()
            }
        }
    }

    fun getBiometricBinding(): BiometricUserBinding? {
        return try {
            val prefs = getPrefs()
            val userId = prefs.getString(KEY_LINKED_USER_ID, null) ?: return null
            val userName = prefs.getString(KEY_LINKED_USER_NAME, "Pengguna Terdaftar") ?: "Pengguna Terdaftar"
            val userRole = prefs.getString(KEY_LINKED_USER_ROLE, "SUPER_ADMIN") ?: "SUPER_ADMIN"
            BiometricUserBinding(userId, userName, userRole)
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to read biometric binding safely", t)
            null
        }
    }

    fun clearBiometricBinding() {
        runCatching { getPrefs().edit().clear().apply() }
    }

    fun promptBiometricAuth(
        activity: FragmentActivity,
        title: String = "Autentikasi Biometrik SIMP",
        subtitle: String = "Pindai sidik jari atau wajah untuk akses cepat",
        negativeButtonText: String = "Gunakan Username & Sandi",
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(activity)

        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                Log.w(TAG, "Biometric auth error [$errorCode]: $errString")
                if (errorCode != BiometricPrompt.ERROR_USER_CANCELED && errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON) {
                    onError(errString.toString())
                }
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
                Log.w(TAG, "Biometric auth failed: fingerprint/face not recognized")
                onError("Sidik jari / wajah tidak cocok. Silakan coba kembali.")
            }
        }

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText(negativeButtonText)
            .setConfirmationRequired(false)
            .build()

        try {
            val biometricPrompt = BiometricPrompt(activity, executor, callback)
            biometricPrompt.authenticate(promptInfo)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch BiometricPrompt", e)
            onError("Gagal membuka modul biometrik: ${e.localizedMessage}")
        }
    }
}

fun Context.findFragmentActivity(): FragmentActivity? {
    var currentContext: Context? = this
    while (currentContext != null) {
        if (currentContext is FragmentActivity) {
            return currentContext
        }
        currentContext = (currentContext as? ContextWrapper)?.baseContext
    }
    return null
}

@Composable
fun rememberBiometricAuthManager(): BiometricAuthManager {
    val context = LocalContext.current
    return remember(context) { BiometricAuthManager(context) }
}
