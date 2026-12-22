package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.example.data.repository.SimpRepository

object DanaIndonesiaIntegrationHelper {

    const val DANA_PACKAGE_NAME = "id.dana"
    const val MERCHANT_DANA_NUMBER = "085700220282"
    const val MERCHANT_DANA_DISPLAY = "085700220282"
    const val MERCHANT_NAME = "widodo"
    const val MERCHANT_NMID = "ID1020269988771"
    const val MERCHANT_CITY = "SEMARANG"

    /**
     * Calculates dynamic CRC16-CCITT (polynomial 0x1021, initial 0xFFFF)
     * as required by EMVCo QR Code and Bank Indonesia ASPI QRIS specifications.
     */
    fun calculateCrc16Ccitt(data: String): String {
        var crc = 0xFFFF
        val polynomial = 0x1021
        val bytes = data.toByteArray(Charsets.ISO_8859_1)

        for (b in bytes) {
            for (i in 0 until 8) {
                val bit = ((b.toInt() shr (7 - i)) and 1) == 1
                val c15 = ((crc shr 15) and 1) == 1
                crc = crc shl 1
                if (c15 xor bit) {
                    crc = crc xor polynomial
                }
            }
        }
        crc = crc and 0xFFFF
        return String.format(java.util.Locale.US, "%04X", crc)
    }

    /**
     * Builds an EMVCo-compliant QRIS Indonesia payload string for DANA Merchant PP Al-Mustaqim,
     * dynamically computing the official CRC16-CCITT checksum for Tag 63.
     */
    fun buildStandardIndonesianQrisPayload(
        studentNis: String,
        amount: Long,
        referenceId: String = "SIMP"
    ): String {
        val cleanNis = studentNis.replace("[^0-9A-Za-z]".toRegex(), "")
        val amountStr = amount.toString()
        val amountLen = amountStr.length.toString().padStart(2, '0')
        val refValue = "$cleanNis-$referenceId"
        val refValueLen = refValue.length.toString().padStart(2, '0')
        val subTag62 = "01$refValueLen$refValue"
        val tag62Len = subTag62.length.toString().padStart(2, '0')

        val merchantNameLen = MERCHANT_NAME.length.toString().padStart(2, '0')
        val payloadWithoutCrc = "00020101021226670016ID.CO.DANA.WWW01189360091530202699880215$MERCHANT_NMID" +
            "0303UMI52048299530336054$amountLen$amountStr" +
            "5802ID59$merchantNameLen${MERCHANT_NAME}6008${MERCHANT_CITY}62$tag62Len$subTag62" +
            "6304"

        val crcChecksum = calculateCrc16Ccitt(payloadWithoutCrc)
        return payloadWithoutCrc + crcChecksum
    }

    /**
     * Verifies whether the CRC16-CCITT checksum of a given EMVCo QRIS payload is valid.
     */
    fun verifyQrisPayloadCrc(fullPayload: String): Boolean {
        if (fullPayload.length < 8) return false
        val tagIndex = fullPayload.lastIndexOf("6304")
        if (tagIndex == -1 || tagIndex + 8 != fullPayload.length) return false
        val expectedCrc = fullPayload.substring(tagIndex + 4).uppercase()
        val dataToHash = fullPayload.substring(0, tagIndex + 4)
        val computedCrc = calculateCrc16Ccitt(dataToHash)
        return expectedCrc == computedCrc
    }

    /**
     * Copies the DANA Merchant Number and/or Nominal to the system Clipboard.
     */
    fun copyDanaMerchantNumber(
        context: Context,
        amount: Long? = null,
        showToast: Boolean = true
    ) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clipText = MERCHANT_DANA_NUMBER
        clipboard?.setPrimaryClip(ClipData.newPlainText("Nomor DANA widodo", clipText))
        if (showToast) {
            val amountInfo = if (amount != null && amount > 0) {
                " (${SimpRepository.formatRupiah(amount)})"
            } else ""
            Toast.makeText(
                context,
                "Nomor DANA $MERCHANT_DANA_DISPLAY a/n $MERCHANT_NAME$amountInfo disalin ke Clipboard!",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    /**
     * Launches the official DANA Indonesia application (`id.dana`) via deep link or package intent,
     * automatically copying the destination Merchant DANA number and nominal so the user can
     * immediately complete the payment or top-up inside DANA Indonesia.
     */
    fun openDanaIndonesiaAppForPayment(
        context: Context,
        amount: Long,
        purpose: String,
        studentName: String,
        studentNis: String = ""
    ): Boolean {
        copyDanaMerchantNumber(context, amount = amount, showToast = false)

        // 1. Try DANA Indonesia native deep link scheme (`dana://`)
        val deepLinkUri = Uri.parse(
            "dana://sendmoney?phoneNumber=$MERCHANT_DANA_NUMBER&amount=$amount&note=${Uri.encode("$purpose - $studentName ($studentNis)")}"
        )
        val deepLinkIntent = Intent(Intent.ACTION_VIEW, deepLinkUri).apply {
            setPackage(DANA_PACKAGE_NAME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launchedDeepLink = runCatching {
            context.startActivity(deepLinkIntent)
            true
        }.getOrDefault(false)

        if (launchedDeepLink) {
            Toast.makeText(
                context,
                "Membuka Aplikasi DANA Indonesia... Nomor $MERCHANT_DANA_DISPLAY (${SimpRepository.formatRupiah(amount)}) telah disalin.",
                Toast.LENGTH_LONG
            ).show()
            return true
        }

        // 2. Try launching DANA Indonesia app main package (`id.dana`)
        val packageLaunchIntent = context.packageManager.getLaunchIntentForPackage(DANA_PACKAGE_NAME)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (packageLaunchIntent != null) {
            val launchedPackage = runCatching {
                context.startActivity(packageLaunchIntent)
                true
            }.getOrDefault(false)
            if (launchedPackage) {
                Toast.makeText(
                    context,
                    "Membuka DANA Indonesia... Nomor tujuan $MERCHANT_DANA_DISPLAY (${SimpRepository.formatRupiah(amount)}) sudah disalin!",
                    Toast.LENGTH_LONG
                ).show()
                return true
            }
        }

        // 3. Fallback to official DANA Indonesia web checkout / deep link (`https://link.dana.id/...`)
        val webDanaUri = Uri.parse(
            "https://link.dana.id/m/sendmoney?phoneNumber=$MERCHANT_DANA_NUMBER&amount=$amount&memo=${Uri.encode("$purpose - $studentName")}"
        )
        val webIntent = Intent(Intent.ACTION_VIEW, webDanaUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launchedWeb = runCatching {
            context.startActivity(webIntent)
            true
        }.getOrDefault(false)

        Toast.makeText(
            context,
            "Nomor DANA $MERCHANT_DANA_DISPLAY (${SimpRepository.formatRupiah(amount)}) disalin! Membuka portal DANA Indonesia...",
            Toast.LENGTH_LONG
        ).show()
        return launchedWeb
    }

    /**
     * Shares QRIS & DANA payment details via Android Share Sheet (WhatsApp, Telegram, etc.).
     */
    fun shareQrisPaymentDetails(
        context: Context,
        studentName: String,
        studentNis: String,
        purpose: String,
        amount: Long,
        qrPayload: String
    ) {
        val shareText = buildString {
            appendLine("*INSTRUKSI PEMBAYARAN QRIS & DANA INDONESIA*")
            appendLine("*Pondok Pesantren Al-Mustaqim*")
            appendLine("────────────────────────────")
            appendLine("• Santri: $studentName (NIS: $studentNis)")
            appendLine("• Keperluan: $purpose")
            appendLine("• Nominal: *${SimpRepository.formatRupiah(amount)}*")
            appendLine("• Wallet DANA: *$MERCHANT_DANA_DISPLAY a/n $MERCHANT_NAME*")
            appendLine("────────────────────────────")
            appendLine("Setelah transfer di aplikasi DANA, silakan unggah bukti struk pada menu Tagihan/Tabungan untuk verifikasi & penambahan saldo otomatis.")
        }

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Pembayaran DANA - $studentName")
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        val chooser = Intent.createChooser(sendIntent, "Bagikan Instruksi Pembayaran DANA").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
    }
}
