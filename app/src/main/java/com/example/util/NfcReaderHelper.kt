package com.example.util

import android.app.Activity
import android.content.Context
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Bundle
import java.util.Locale

data class NfcHardwareStatus(
    val isSupported: Boolean,
    val isEnabled: Boolean,
    val statusLabel: String
)

object NfcReaderHelper {

    fun checkNfcStatus(context: Context): NfcHardwareStatus {
        val adapter = NfcAdapter.getDefaultAdapter(context)
        return when {
            adapter == null -> NfcHardwareStatus(
                isSupported = false,
                isEnabled = false,
                statusLabel = "Mode Dual (Input UID / Tap Virtual Aktif)"
            )
            !adapter.isEnabled -> NfcHardwareStatus(
                isSupported = true,
                isEnabled = false,
                statusLabel = "Sensor NFC HP Nonaktif (Aktifkan di Pengaturan)"
            )
            else -> NfcHardwareStatus(
                isSupported = true,
                isEnabled = true,
                statusLabel = "Sensor NFC Fisik HP Aktif • Siap Tap Kartu"
            )
        }
    }

    fun enableForegroundReader(
        activity: Activity?,
        onTagRead: (uidHex: String) -> Unit
    ) {
        if (activity == null) return
        val adapter = NfcAdapter.getDefaultAdapter(activity) ?: return
        if (!adapter.isEnabled) return

        val flags = NfcAdapter.FLAG_READER_NFC_A or
                NfcAdapter.FLAG_READER_NFC_B or
                NfcAdapter.FLAG_READER_NFC_F or
                NfcAdapter.FLAG_READER_NFC_V or
                NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK

        val options = Bundle().apply {
            putInt(NfcAdapter.EXTRA_READER_PRESENCE_CHECK_DELAY, 250)
        }

        try {
            adapter.enableReaderMode(
                activity,
                { tag: Tag? ->
                    val idBytes = tag?.id
                    if (idBytes != null && idBytes.isNotEmpty()) {
                        val hexUid = idBytes.joinToString(":") { byte ->
                            String.format(Locale.ROOT, "%02X", byte)
                        }
                        activity.runOnUiThread {
                            onTagRead(hexUid)
                        }
                    }
                },
                flags,
                options
            )
        } catch (_: Exception) {
            // Safely ignore if activity lifecycle isn't resumed
        }
    }

    fun disableForegroundReader(activity: Activity?) {
        if (activity == null) return
        val adapter = NfcAdapter.getDefaultAdapter(activity) ?: return
        try {
            adapter.disableReaderMode(activity)
        } catch (_: Exception) {
        }
    }
}
