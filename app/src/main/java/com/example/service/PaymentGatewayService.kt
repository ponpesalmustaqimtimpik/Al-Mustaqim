package com.example.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.example.BuildConfig
import com.example.data.model.GatewayChannel
import com.example.data.model.GatewayTransactionStatus
import com.example.data.model.Invoice
import com.example.data.model.PaymentGatewayTransaction
import com.example.data.repository.SimpRepository
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import java.io.IOException
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.tasks.await
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val TAG = "PaymentGatewayService"

sealed interface PaymentGatewayUiState {
    data object Idle : PaymentGatewayUiState
    data class Loading(val message: String) : PaymentGatewayUiState
    data class CheckoutReady(val transaction: PaymentGatewayTransaction) : PaymentGatewayUiState
    data class Settled(val transaction: PaymentGatewayTransaction) : PaymentGatewayUiState
    data class Error(val message: String) : PaymentGatewayUiState
}

@JsonClass(generateAdapter = true)
data class MidtransCustomerDetails(
    @param:Json(name = "first_name") val firstName: String,
    @param:Json(name = "email") val email: String? = null,
    @param:Json(name = "phone") val phone: String? = null
)

@JsonClass(generateAdapter = true)
data class MidtransBackendCheckoutRequest(
    @param:Json(name = "order_id") val orderId: String,
    @param:Json(name = "gross_amount") val grossAmount: Long,
    @param:Json(name = "channel") val channel: String,
    @param:Json(name = "payment_type") val paymentType: String,
    @param:Json(name = "purpose_type") val purposeType: String = "TAGIHAN",
    @param:Json(name = "invoice_id") val invoiceId: String,
    @param:Json(name = "invoice_number") val invoiceNumber: String,
    @param:Json(name = "student_id") val studentId: String,
    @param:Json(name = "student_name") val studentName: String,
    @param:Json(name = "payer_name") val payerName: String,
    @param:Json(name = "payer_phone") val payerPhone: String? = null,
    @param:Json(name = "customer_details") val customerDetails: MidtransCustomerDetails? = null,
    @param:Json(name = "item_title") val itemTitle: String,
    @param:Json(name = "is_production") val isProduction: Boolean
)

@JsonClass(generateAdapter = true)
data class MidtransBackendCheckoutResponse(
    @param:Json(name = "order_id") val orderId: String? = null,
    @param:Json(name = "snap_token") val snapToken: String? = null,
    @param:Json(name = "token") val token: String? = null,
    @param:Json(name = "redirect_url") val redirectUrl: String? = null,
    @param:Json(name = "qr_string") val qrString: String? = null,
    @param:Json(name = "qr_url") val qrUrl: String? = null,
    @param:Json(name = "va_number") val vaNumber: String? = null,
    @param:Json(name = "payment_type") val paymentType: String? = null,
    @param:Json(name = "transaction_status") val transactionStatus: String? = null,
    @param:Json(name = "status_message") val statusMessage: String? = null,
    @param:Json(name = "error_messages") val errorMessages: List<String>? = null
)

@JsonClass(generateAdapter = true)
data class MidtransStatusResponse(
    @param:Json(name = "status_code") val statusCode: String? = null,
    @param:Json(name = "status_message") val statusMessage: String? = null,
    @param:Json(name = "transaction_id") val transactionId: String? = null,
    @param:Json(name = "order_id") val orderId: String? = null,
    @param:Json(name = "gross_amount") val grossAmount: String? = null,
    @param:Json(name = "payment_type") val paymentType: String? = null,
    @param:Json(name = "transaction_status") val transactionStatus: String? = null,
    @param:Json(name = "fraud_status") val fraudStatus: String? = null,
    @param:Json(name = "qr_string") val qrString: String? = null
)

interface MidtransBackendApi {
    @POST("checkout")
    suspend fun createCheckout(
        @Header("Accept") accept: String = "application/json",
        @Header("Authorization") authorization: String? = null,
        @Body request: MidtransBackendCheckoutRequest
    ): Response<MidtransBackendCheckoutResponse>

    @GET("status/{orderId}")
    suspend fun getTransactionStatus(
        @Header("Accept") accept: String = "application/json",
        @Header("Authorization") authorization: String? = null,
        @Path("orderId") orderId: String
    ): Response<MidtransStatusResponse>
}

/**
 * Layanan Payment Gateway Midtrans berbasis Retrofit + OkHttp + Moshi.
 * Proses signature dan transaksi Midtrans diteruskan melalui Backend Server (`MIDTRANS_BACKEND_URL`)
 * agar Server Key tidak pernah tersimpan atau terekspos di sisi client APK.
 */
class PaymentGatewayService {

    companion object {
        val instance: PaymentGatewayService by lazy { PaymentGatewayService() }
    }

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .add(KotlinJsonAdapterFactory())
            .build()
    }

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .callTimeout(35, TimeUnit.SECONDS)
            .apply {
                if (BuildConfig.DEBUG) {
                    val logging = HttpLoggingInterceptor { msg -> Log.d(TAG, msg) }.apply {
                        level = HttpLoggingInterceptor.Level.BASIC
                    }
                    addInterceptor(logging)
                }
            }
            .build()
    }

    fun isProductionMode(): Boolean {
        return runCatching {
            BuildConfig.MIDTRANS_IS_PRODUCTION.equals("true", ignoreCase = true)
        }.getOrDefault(false)
    }

    internal fun resolveBackendBaseUrlForMode(
        isProduction: Boolean = isProductionMode(),
        primaryUrl: String = runCatching { BuildConfig.MIDTRANS_BACKEND_URL }.getOrDefault(""),
        sandboxUrl: String = runCatching { BuildConfig.MIDTRANS_SANDBOX_BACKEND_URL }.getOrDefault(""),
        productionUrl: String = runCatching { BuildConfig.MIDTRANS_PRODUCTION_BACKEND_URL }.getOrDefault("")
    ): String {
        val modeSpecific = if (isProduction) productionUrl.trim() else sandboxUrl.trim()
        val chosen = when {
            modeSpecific.isNotBlank() && !isPlaceholderValue(modeSpecific) -> modeSpecific
            else -> primaryUrl.trim()
        }
        return if (chosen.endsWith("/")) chosen else if (chosen.isNotEmpty()) "$chosen/" else ""
    }

    private fun resolvedBackendBaseUrl(): String = resolveBackendBaseUrlForMode()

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

    internal fun validateGatewayConfiguration(
        rawBackendUrl: String = resolvedBackendBaseUrl(),
        rawClientKey: String = runCatching { BuildConfig.MIDTRANS_CLIENT_KEY }.getOrDefault("").trim(),
        isProduction: Boolean = isProductionMode()
    ): String? {
        val url = rawBackendUrl.trim()
        val clientKey = rawClientKey.trim()
        if (isPlaceholderValue(url)) {
            return "Endpoint backend Midtrans (MIDTRANS_BACKEND_URL) belum dikonfigurasi pada Secrets / .env."
        }
        val parsedUri = runCatching { java.net.URI(url) }.getOrNull()
        val isHttps = parsedUri?.scheme.equals("https", ignoreCase = true)
        val isHttp = parsedUri?.scheme.equals("http", ignoreCase = true)
        val host = parsedUri?.host.orEmpty()
        if ((!isHttps && !isHttp) || host.isBlank()) {
            return "Format MIDTRANS_BACKEND_URL tidak valid. Gunakan URL server HTTPS yang aktif."
        }
        if (isProduction && !isHttps) {
            return "Mode produksi Midtrans wajib menggunakan endpoint HTTPS yang aman."
        }
        if (isProduction && isLocalOrLoopbackHost(host)) {
            return "Mode produksi tidak boleh mengarah ke localhost atau IP lokal ($host). Gunakan domain HTTPS produksi."
        }
        if (isPlaceholderValue(clientKey)) {
            return "MIDTRANS_CLIENT_KEY belum dikonfigurasi pada Secrets / .env."
        }
        if (clientKey.contains("-server-", ignoreCase = true)) {
            return "Konfigurasi tidak aman: gunakan MIDTRANS_CLIENT_KEY di aplikasi Android, bukan Server Key."
        }
        if (isProduction && clientKey.startsWith("SB-Mid-", ignoreCase = true)) {
            return "Mode produksi tidak boleh memakai Sandbox Client Key (SB-Mid-*). Gunakan Midtrans Production Client Key."
        }
        return null
    }

    internal fun classifyHttpFailureMessage(
        code: Int,
        actionLabel: String,
        bodyStatusMessage: String? = null,
        errorMessages: List<String>? = null,
        rawErrorBody: String = ""
    ): String {
        val detail = errorMessages?.joinToString("; ")?.takeIf { it.isNotBlank() }
            ?: bodyStatusMessage?.takeIf { it.isNotBlank() }
            ?: rawErrorBody.trim().take(180)
        return when (code) {
            401, 403 -> "$actionLabel ditolak (HTTP $code). Periksa kredensial Midtrans di server backend."
            404 -> "Endpoint backend Midtrans tidak ditemukan (HTTP 404). Periksa MIDTRANS_BACKEND_URL."
            in 500..599 -> "Server proxy Midtrans bermasalah (HTTP $code)." + if (detail.isNotBlank()) " $detail" else ""
            else -> "$actionLabel gagal (HTTP $code)." + if (detail.isNotBlank()) " $detail" else ""
        }
    }

    internal fun classifyNetworkExceptionMessage(actionLabel: String, error: Throwable): String {
        return when (error) {
            is java.net.UnknownHostException ->
                "Host server backend Midtrans tidak ditemukan atau tidak ada koneksi internet. Periksa jaringan Anda lalu coba lagi."
            is TimeoutCancellationException,
            is java.net.SocketTimeoutException ->
                "Koneksi ke server backend Midtrans timeout. Silakan coba kembali."
            is java.net.ConnectException ->
                "Gagal terhubung ke server backend Midtrans. Pastikan koneksi internet aktif dan layanan proxy tersedia."
            is javax.net.ssl.SSLException ->
                "Koneksi aman HTTPS/SSL ke backend Midtrans gagal diverifikasi."
            is IOException ->
                "$actionLabel terputus karena gangguan jaringan. Pastikan koneksi internet stabil lalu coba lagi."
            is IllegalArgumentException ->
                "Konfigurasi MIDTRANS_BACKEND_URL tidak valid."
            else ->
                "$actionLabel gagal sementara. Periksa koneksi internet Anda lalu coba kembali."
        }
    }

    fun isGatewayConfigured(): Boolean = validateGatewayConfiguration() == null

    fun getEnvironmentLabel(): String = if (isProductionMode()) "Production Live" else "Midtrans Sandbox"

    @Volatile
    private var cachedApiBaseUrl: String = ""
    @Volatile
    private var cachedApi: MidtransBackendApi? = null
    private val apiLock = Any()

    private fun backendApi(): MidtransBackendApi {
        val baseUrl = resolvedBackendBaseUrl()
        cachedApi?.let { existing ->
            if (cachedApiBaseUrl == baseUrl) return existing
        }
        return synchronized(apiLock) {
            val current = cachedApi
            if (current != null && cachedApiBaseUrl == baseUrl) {
                current
            } else {
                val created = Retrofit.Builder()
                    .baseUrl(baseUrl)
                    .client(okHttpClient)
                    .addConverterFactory(MoshiConverterFactory.create(moshi))
                    .build()
                    .create(MidtransBackendApi::class.java)
                cachedApiBaseUrl = baseUrl
                cachedApi = created
                created
            }
        }
    }

    private suspend fun buildBearerAuthHeader(): String? {
        return try {
            val user = FirebaseAuth.getInstance().currentUser ?: return null
            val token = user.getIdToken(false).await().token
            token?.takeIf { it.isNotBlank() }?.let { "Bearer $it" }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Unable to attach Firebase ID token to Midtrans request", e)
            null
        }
    }

    internal fun buildCheckoutRequest(
        invoice: Invoice,
        payerPhone: String,
        channel: GatewayChannel,
        payerEmail: String = "",
        isProduction: Boolean = isProductionMode()
    ): Pair<String, MidtransBackendCheckoutRequest> {
        val amount = invoice.remainingBalance
        val cleanInv = invoice.invoiceNumber.replace(Regex("[^A-Za-z0-9-]"), "").take(16)
        val suffix = UUID.randomUUID().toString().replace("-", "").take(10)
        val orderId = "NISWA-${cleanInv}-${suffix}"
        val safeTitle = invoice.title.take(48).ifBlank { "Pembayaran Pesantren" }
        val safePayer = invoice.guardianName.ifBlank { invoice.studentName }.take(40)
        val isTopUp = invoice.id.startsWith("inv_topup_") ||
            invoice.invoiceNumber.startsWith("INV/STR/") ||
            invoice.category.contains("Uang Saku", ignoreCase = true) ||
            invoice.title.contains("Top Up", ignoreCase = true) ||
            invoice.title.contains("Setoran", ignoreCase = true)
        val purposeType = if (isTopUp) "TOPUP_SALDO" else "TAGIHAN"
        val cleanEmail = payerEmail.trim().takeIf { it.isNotBlank() }
        val cleanPhone = payerPhone.trim().takeIf { it.isNotBlank() }

        val req = MidtransBackendCheckoutRequest(
            orderId = orderId,
            grossAmount = amount,
            channel = channel.name,
            paymentType = channel.midtransPaymentType,
            purposeType = purposeType,
            invoiceId = invoice.id,
            invoiceNumber = invoice.invoiceNumber,
            studentId = invoice.studentId,
            studentName = invoice.studentName,
            payerName = safePayer,
            payerPhone = cleanPhone,
            customerDetails = MidtransCustomerDetails(
                firstName = safePayer,
                email = cleanEmail,
                phone = cleanPhone
            ),
            itemTitle = "$safeTitle (${invoice.studentName})".take(50),
            isProduction = isProduction
        )
        return orderId to req
    }

    suspend fun createGatewayCheckout(
        invoice: Invoice,
        payerPhone: String,
        channel: GatewayChannel,
        payerEmail: String = ""
    ): Result<PaymentGatewayTransaction> = withContext(Dispatchers.IO) {
        val configError = validateGatewayConfiguration()
        if (configError != null) {
            return@withContext Result.failure(IllegalStateException(configError))
        }

        val amount = invoice.remainingBalance
        if (amount <= 0L) {
            return@withContext Result.failure(IllegalArgumentException("Nominal tagihan harus lebih dari Rp 0."))
        }

        val (orderId, req) = buildCheckoutRequest(
            invoice = invoice,
            payerPhone = payerPhone,
            channel = channel,
            payerEmail = payerEmail,
            isProduction = isProductionMode()
        )

        return@withContext try {
            val authHeader = buildBearerAuthHeader()
            val response = backendApi().createCheckout(authorization = authHeader, request = req)
            val body = response.body()
            val resolvedToken = body?.snapToken ?: body?.token.orEmpty()
            val resolvedRedirect = body?.redirectUrl ?: body?.qrUrl.orEmpty()
            val resolvedQr = body?.qrString ?: body?.qrUrl.orEmpty()
            val resolvedVa = body?.vaNumber.orEmpty()

            if (response.isSuccessful && body != null &&
                (resolvedToken.isNotBlank() || resolvedRedirect.isNotBlank() || resolvedQr.isNotBlank() || resolvedVa.isNotBlank())
            ) {
                val providerName = when (channel) {
                    GatewayChannel.SNAP_ALL -> "Midtrans Snap"
                    GatewayChannel.QRIS_CORE -> "Midtrans QRIS"
                    GatewayChannel.BRI_VA -> "Midtrans BRI VA"
                }
                Result.success(
                    PaymentGatewayTransaction(
                        id = "gw_${UUID.randomUUID().toString().take(8)}",
                        orderId = body.orderId ?: orderId,
                        invoiceId = invoice.id,
                        invoiceNumber = invoice.invoiceNumber,
                        studentId = invoice.studentId,
                        studentName = invoice.studentName,
                        grossAmount = amount,
                        channel = channel,
                        provider = providerName,
                        snapToken = resolvedToken,
                        redirectUrl = resolvedRedirect,
                        qrStringOrUrl = resolvedQr,
                        vaNumber = resolvedVa,
                        status = mapMidtransStatus(body.transactionStatus, null),
                        paymentTypeRaw = body.paymentType ?: channel.midtransPaymentType,
                        isSandbox = !isProductionMode(),
                        createdAt = SimpRepository.currentDateFormatted(),
                        updatedAt = System.currentTimeMillis()
                    )
                )
            } else if (response.isSuccessful) {
                Result.failure(Exception("Respons backend Midtrans tidak lengkap (token/URL/VA kosong)."))
            } else {
                val errText = response.errorBody()?.string().orEmpty()
                Result.failure(
                    Exception(
                        classifyHttpFailureMessage(
                            code = response.code(),
                            actionLabel = "Checkout Midtrans",
                            bodyStatusMessage = body?.statusMessage,
                            errorMessages = body?.errorMessages,
                            rawErrorBody = errText
                        )
                    )
                )
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Midtrans checkout timed out", e)
            Result.failure(Exception(classifyNetworkExceptionMessage("Koneksi ke backend Midtrans", e)))
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "Error creating Midtrans gateway checkout via backend", e)
            Result.failure(Exception(classifyNetworkExceptionMessage("Koneksi ke backend Midtrans", e)))
        }
    }

    suspend fun fetchTransactionStatus(orderId: String): Result<GatewayTransactionStatus> = withContext(Dispatchers.IO) {
        val configError = validateGatewayConfiguration()
        if (configError != null) {
            return@withContext Result.failure(IllegalStateException(configError))
        }
        return@withContext try {
            val authHeader = buildBearerAuthHeader()
            val response = backendApi().getTransactionStatus(authorization = authHeader, orderId = orderId)
            val body = response.body()
            if (response.isSuccessful && body != null) {
                Result.success(mapMidtransStatus(body.transactionStatus, body.fraudStatus))
            } else {
                val errText = response.errorBody()?.string().orEmpty()
                Result.failure(
                    Exception(
                        classifyHttpFailureMessage(
                            code = response.code(),
                            actionLabel = "Cek status order $orderId",
                            bodyStatusMessage = body?.statusMessage,
                            rawErrorBody = errText
                        )
                    )
                )
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Midtrans status check timed out for $orderId", e)
            Result.failure(Exception(classifyNetworkExceptionMessage("Cek status pembayaran", e)))
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching Midtrans status for $orderId", e)
            Result.failure(Exception(classifyNetworkExceptionMessage("Cek status pembayaran", e)))
        }
    }

    fun mapMidtransStatus(
        rawStatus: String?,
        fraudStatus: String? = null
    ): GatewayTransactionStatus {
        val status = rawStatus?.trim()?.lowercase()
        val fraud = fraudStatus?.trim()?.lowercase()
        return when (status) {
            "settlement", "success" -> GatewayTransactionStatus.SETTLEMENT
            "capture" -> when (fraud) {
                "challenge" -> GatewayTransactionStatus.PENDING
                "deny" -> GatewayTransactionStatus.CANCEL
                else -> GatewayTransactionStatus.SETTLEMENT
            }
            "expire" -> GatewayTransactionStatus.EXPIRE
            "cancel", "deny" -> GatewayTransactionStatus.CANCEL
            "failure" -> GatewayTransactionStatus.FAILURE
            else -> GatewayTransactionStatus.PENDING
        }
    }

    internal fun isSafeGatewayRedirectUrl(
        url: String,
        isProduction: Boolean = isProductionMode()
    ): Boolean {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return false
        val parsed = runCatching { java.net.URI(trimmed) }.getOrNull() ?: return false
        val scheme = parsed.scheme?.lowercase() ?: return false
        val host = parsed.host
        if (host.isNullOrBlank()) return false
        return scheme == "https" || (!isProduction && scheme == "http")
    }

    fun openGatewayUrl(context: Context, url: String): Boolean {
        if (!isSafeGatewayRedirectUrl(url)) {
            Log.w(TAG, "Blocked unsafe or non-HTTPS gateway redirect URL")
            return false
        }
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url.trim())).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
