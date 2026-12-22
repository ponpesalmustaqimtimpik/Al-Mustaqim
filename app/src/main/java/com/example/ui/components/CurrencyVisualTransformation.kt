package com.example.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import java.text.NumberFormat
import java.util.Locale

/**
 * VisualTransformation untuk memformat input nominal Rupiah secara otomatis
 * dengan separator ribuan (contoh: "50000" menjadi "Rp 50.000").
 */
class CurrencyVisualTransformation(
    private val currencySymbol: String = "Rp "
) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val rawDigits = text.text.filter { it.isDigit() }
        if (rawDigits.isEmpty()) {
            return TransformedText(
                text = AnnotatedString(""),
                offsetMapping = OffsetMapping.Identity
            )
        }

        val number = rawDigits.toLongOrNull() ?: 0L
        val formattedNumber = NumberFormat.getNumberInstance(Locale.forLanguageTag("id-ID")).format(number)
        val outText = "$currencySymbol$formattedNumber"

        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val clampedOffset = offset.coerceIn(0, rawDigits.length)
                if (clampedOffset == 0) return currencySymbol.length.coerceAtMost(outText.length)
                var digitsSeen = 0
                for (index in currencySymbol.length until outText.length) {
                    if (outText[index].isDigit()) {
                        digitsSeen++
                        if (digitsSeen == clampedOffset) {
                            return (index + 1).coerceAtMost(outText.length)
                        }
                    }
                }
                return outText.length
            }

            override fun transformedToOriginal(offset: Int): Int {
                val clampedOffset = offset.coerceIn(0, outText.length)
                if (clampedOffset <= currencySymbol.length) return 0
                var digitsSeen = 0
                for (index in currencySymbol.length until clampedOffset) {
                    if (outText[index].isDigit()) {
                        digitsSeen++
                    }
                }
                return digitsSeen.coerceIn(0, rawDigits.length)
            }
        }

        return TransformedText(
            text = AnnotatedString(outText),
            offsetMapping = offsetMapping
        )
    }
}
