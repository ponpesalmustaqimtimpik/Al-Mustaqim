package com.example.service

import android.util.Log
import com.example.BuildConfig
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * Jembatan sesi Firebase Auth untuk login kredensial lokal.
 *
 * Login username/password tetap diverifikasi secara lokal (offline-first),
 * tetapi sesi itu sendiri tidak memberi akses ke layanan yang mensyaratkan
 * Firebase Auth (custom claims Storage, ID token untuk backend, listener
 * cloud). Setelah verifikasi lokal berhasil, jembatan ini menukar kredensial
 * yang sama ke fungsi `exchangeCredentialForCustomToken`, yang memverifikasi
 * ulang di server lalu menerbitkan custom token; token ditukar menjadi sesi
 * Firebase Auth melalui [FirebaseAuth.signInWithCustomToken].
 *
 * Semua kegagalan ditelan sebagai [Result] gagal: pemanggil tidak boleh
 * memblokir login lokal ketika backend tidak terjangkau atau fungsi belum
 * dideploy. Kata sandi dan token tidak pernah ditulis ke log.
 */
object CredentialAuthBridge {
    private const val TAG = "CredentialAuthBridge"
    private const val FUNCTION_NAME = "exchangeCredentialForCustomToken"

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    suspend fun exchangeAndSignIn(username: String, password: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val endpoint = resolveExchangeEndpoint()
                if (endpoint != null) {
                    val body = JSONObject()
                        .put("username", username.trim().lowercase())
                        .put("password", password.trim())
                        .toString()
                    val request = Request.Builder()
                        .url(endpoint)
                        .post(body.toRequestBody("application/json".toMediaType()))
                        .build()
                    val token = httpClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            null
                        } else {
                            response.body?.string()?.let { text ->
                                runCatching { JSONObject(text).optString("token").trim() }.getOrNull()
                            }
                        }
                    }
                    if (!token.isNullOrBlank()) {
                        FirebaseAuth.getInstance().signInWithCustomToken(token).await()
                    }
                }
                Unit
            }.onFailure { error ->
                // Best-effort: sesi kredensial lokal tetap berlaku tanpa sesi Auth.
                Log.d(TAG, "Pertukaran custom token dilewati: ${error.javaClass.simpleName}")
            }
        }

    /**
     * Endpoint fungsi diturunkan dari origin backend Midtrans yang sudah
     * dikonfigurasi (fungsi Gen2 berbagi host yang sama). Mengembalikan null
     * bila backend belum dikonfigurasi, masih placeholder, atau menunjuk ke
     * localhost/emulator — pemanggil lalu melewati jembatan tanpa efek samping.
     */
    internal fun resolveExchangeEndpoint(
        isProduction: Boolean = runCatching {
            BuildConfig.MIDTRANS_IS_PRODUCTION.equals("true", ignoreCase = true)
        }.getOrDefault(false),
        primaryUrl: String = runCatching { BuildConfig.MIDTRANS_BACKEND_URL }.getOrDefault(""),
        sandboxUrl: String = runCatching { BuildConfig.MIDTRANS_SANDBOX_BACKEND_URL }.getOrDefault(""),
        productionUrl: String = runCatching { BuildConfig.MIDTRANS_PRODUCTION_BACKEND_URL }.getOrDefault("")
    ): String? {
        val modeSpecific = if (isProduction) productionUrl.trim() else sandboxUrl.trim()
        val chosen = when {
            modeSpecific.isNotBlank() && !isPlaceholderValue(modeSpecific) -> modeSpecific
            else -> primaryUrl.trim()
        }
        if (chosen.isBlank() || isPlaceholderValue(chosen)) return null
        val uri = runCatching { URI(chosen) }.getOrNull() ?: return null
        if (!"https".equals(uri.scheme, ignoreCase = true)) return null
        val host = uri.host?.trim()?.lowercase()?.trimEnd('.') ?: return null
        if (host.isBlank() || isLocalOrLoopbackHost(host)) return null
        val portSuffix = if (uri.port > 0 && uri.port != 443) ":${uri.port}" else ""
        return "https://$host$portSuffix/$FUNCTION_NAME"
    }

    private fun isPlaceholderValue(value: String): Boolean {
        val v = value.trim()
        return v.isBlank() ||
            v.contains("api.example.com", ignoreCase = true) ||
            v.contains("YOUR_", ignoreCase = true) ||
            v.contains("REPLACE_WITH", ignoreCase = true) ||
            v.contains("PLACEHOLDER", ignoreCase = true)
    }

    private fun isLocalOrLoopbackHost(host: String): Boolean {
        val h = host.trim().lowercase()
        return h == "localhost" ||
            h == "127.0.0.1" ||
            h == "10.0.2.2" ||
            h == "0.0.0.0" ||
            h == "::1" ||
            h.endsWith(".local")
    }
}
