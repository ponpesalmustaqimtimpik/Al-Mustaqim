package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

@Composable
fun BulkAttendanceToggleCard(
    sessionTitle: String,
    totalStudents: Int,
    presentCount: Int,
    isAllPresent: Boolean,
    onToggleAllPresent: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onQuickPresetAlpa: (() -> Unit)? = null,
    enabled: Boolean = true
) {
    val haptic = com.example.util.rememberHapticFeedback()

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("bulk_attendance_card"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isAllPresent) {
                StatusSuccessContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (isAllPresent) StatusSuccess.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Auto Fill",
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )

            Switch(
                checked = isAllPresent,
                enabled = enabled,
                onCheckedChange = { checked ->
                    haptic()
                    onToggleAllPresent(checked)
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = StatusSuccess,
                    uncheckedThumbColor = MaterialTheme.colorScheme.outline,
                    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                modifier = Modifier.testTag("bulk_attendance_toggle")
            )
        }
    }
}
