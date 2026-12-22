package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.SchoolInfaqOption
import com.example.ui.theme.CyberOrangePrimary

/**
 * Pemilih opsi Infak Operasional Sekolah: 25k, 50k, 75k, 100k, 125k, 150k (opsional Lainnya).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SchoolInfaqOptionSelector(
    selectedOption: SchoolInfaqOption,
    onOptionSelected: (SchoolInfaqOption) -> Unit,
    customAmountText: String = "",
    onCustomAmountChange: ((String) -> Unit)? = null,
    showInlineCustomInput: Boolean = false,
    includeCustomOption: Boolean = true,
    onApplyCustomAmount: ((Long) -> Unit)? = null,
    accentColor: Color = CyberOrangePrimary,
    tagPrefix: String = "school_infaq_option",
    modifier: Modifier = Modifier
) {
    val visibleOptions = if (includeCustomOption) {
        SchoolInfaqOption.entries
    } else {
        SchoolInfaqOption.standardPresets
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            visibleOptions.forEach { option ->
                val isSelected = selectedOption == option
                FilterChip(
                    selected = isSelected,
                    onClick = { onOptionSelected(option) },
                    label = {
                        Text(
                            text = option.label,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    },
                    leadingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    } else {
                        null
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accentColor,
                        selectedLabelColor = Color.White,
                        selectedLeadingIconColor = Color.White
                    ),
                    modifier = Modifier.testTag("${tagPrefix}_${option.label.lowercase()}")
                )
            }
        }

        if (showInlineCustomInput && selectedOption == SchoolInfaqOption.LAINNYA && onCustomAmountChange != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = customAmountText,
                    onValueChange = { raw -> onCustomAmountChange(raw.filter { it.isDigit() }) },
                    label = { Text("Nominal Infak Lainnya (Rp)", fontSize = 11.sp) },
                    prefix = { Text("Rp ", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${tagPrefix}_custom_input")
                )

                if (onApplyCustomAmount != null) {
                    val parsed = customAmountText.filter { it.isDigit() }.toLongOrNull() ?: 0L
                    Button(
                        onClick = { if (parsed > 0L) onApplyCustomAmount(parsed) },
                        enabled = parsed > 0L,
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("${tagPrefix}_apply_custom_button")
                    ) {
                        Text(
                            text = "Terapkan",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}
