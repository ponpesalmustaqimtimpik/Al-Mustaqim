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
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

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

    private fun getEncryptedPrefsOrNull(): SharedPreferences? {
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
            Log.e(TAG, "EncryptedSharedPreferences unavailable; refusing plaintext fallback", t)
            null
        }
    }

    fun checkBiometricAvailability(): BiometricStatus {
        return try {
            val biometricManager = BiometricManager.from(appContext)
            val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG

            when (biometricManager.canAuthenticate(authenticators)) {
                BiometricManager.BIOMETRIC_SUCCESS -> BiometricStatus.Available
                BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> BiometricStatus.Unavailable("Perangkat tidak memiliki sensor biometrik.", false)
                BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> BiometricStatus.Unavailable("Sensor biometrik sedang tidak tersedia.", false)
                BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricStatus.Unavailable(
                    "Sidik jari biometrik kuat belum didaftarkan pada pengaturan HP.",
                    isEnrollmentNeeded = true
                )
                else -> BiometricStatus.Unavailable("Autentikasi biometrik kuat tidak didukung pada perangkat ini.", false)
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
                        BiometricManager.Authenticators.BIOMETRIC_STRONG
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

    fun saveBiometricBinding(userId: String, userName: String, userRole: String): Boolean {
        if (userId.isBlank() || userRole.isBlank()) return false
        val prefs = getEncryptedPrefsOrNull() ?: return false
        return try {
            prefs.edit()
                .putString(KEY_LINKED_USER_ID, userId)
                .putString(KEY_LINKED_USER_NAME, userName)
                .putString(KEY_LINKED_USER_ROLE, userRole)
                .apply()
            true
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to save encrypted biometric binding", t)
            false
        }
    }

    fun getBiometricBinding(): BiometricUserBinding? {
        return try {
            val prefs = getEncryptedPrefsOrNull() ?: return null
            val userId = prefs.getString(KEY_LINKED_USER_ID, null)?.takeIf { it.isNotBlank() } ?: return null
            val userRole = prefs.getString(KEY_LINKED_USER_ROLE, null)?.takeIf { it.isNotBlank() } ?: return null
            val userName = prefs.getString(KEY_LINKED_USER_NAME, null)?.takeIf { it.isNotBlank() } ?: "Pengguna Terdaftar"
            BiometricUserBinding(userId, userName, userRole)
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to read biometric binding safely", t)
            null
        }
    }

    fun clearBiometricBinding() {
        runCatching { getEncryptedPrefsOrNull()?.edit()?.clear()?.apply() }
            .onFailure { Log.w(TAG, "Failed to clear encrypted biometric binding", it) }
    }

    private fun getOrCreateBiometricCipher(): Cipher? {
        return runCatching {
            val alias = "simp_biometric_aes_key"
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val secretKey = if (keyStore.containsAlias(alias)) {
                keyStore.getKey(alias, null) as SecretKey
            } else {
                val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
                val spec = KeyGenParameterSpec.Builder(
                    alias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setUserAuthenticationRequired(true)
                    .setInvalidatedByBiometricEnrollment(true)
                    .build()
                keyGen.init(spec)
                keyGen.generateKey()
            }
            Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.ENCRYPT_MODE, secretKey)
            }
        }.onFailure { Log.w(TAG, "Keystore CryptoObject unavailable", it) }.getOrNull()
    }

    fun promptBiometricAuth(
        activity: FragmentActivity,
        title: String = "Autentikasi Biometrik SIMP",
        subtitle: String = "Pindai sidik jari untuk akses cepat",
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
                Log.w(TAG, "Biometric auth failed: biometric not recognized")
                onError("Sidik jari tidak cocok. Silakan coba kembali.")
            }
        }

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .setNegativeButtonText(negativeButtonText)
            .setConfirmationRequired(true)
            .build()

        try {
            val biometricPrompt = BiometricPrompt(activity, executor, callback)
            val cipher = getOrCreateBiometricCipher()
            if (cipher != null) {
                biometricPrompt.authenticate(promptInfo, BiometricPrompt.CryptoObject(cipher))
            } else {
                onError("Kunci keamanan perangkat tidak tersedia untuk autentikasi biometrik kuat.")
            }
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
