package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

@Composable
fun WaMessageTemplateEditorCard(
    selectedCategory: WaNotificationCategory,
    editableTemplateText: String,
    renderedPreviewMessage: String,
    isCategoryCustomized: Boolean,
    hasUnsavedEdits: Boolean,
    savedNamedTemplates: List<CustomWaTemplate>,
    onTemplateTextChange: (String) -> Unit,
    onSaveToCategory: () -> Unit,
    onResetToDefault: () -> Unit,
    onSaveNamedTemplate: (name: String) -> Unit,
    onApplyNamedTemplate: (CustomWaTemplate) -> Unit,
    onDeleteNamedTemplate: (String) -> Unit,
    onCopyRenderedPreview: () -> Unit,
    onSendTestToWa: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var isEditingMode by remember(selectedCategory) { mutableStateOf(false) }
    var showSaveNamedDialog by remember { mutableStateOf(false) }
    var newTemplateName by remember { mutableStateOf("") }
    var templatePendingDelete by remember { mutableStateOf<CustomWaTemplate?>(null) }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (isEditingMode) 1.5.dp else 1.dp,
            color = if (isEditingMode) selectedCategory.accentColor else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("wa_message_template_editor_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header ringkas
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (isEditingMode) "Edit Pesan" else "Pesan",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (hasUnsavedEdits || isCategoryCustomized) {
                        val pillColor = if (hasUnsavedEdits) GoldDark else EmeraldPrimary
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = pillColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = if (hasUnsavedEdits) "Diubah" else "Kustom",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = pillColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilledTonalButton(
                        onClick = { isEditingMode = !isEditingMode },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("toggle_edit_wa_message_button")
                    ) {
                        Icon(
                            imageVector = if (isEditingMode) Icons.Default.Check else Icons.Default.Edit,
                            contentDescription = if (isEditingMode) "Selesai Edit" else "Edit Pesan",
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isEditingMode) "Selesai" else "Edit",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }

                    IconButton(
                        onClick = onCopyRenderedPreview,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("copy_preview_wa_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Salin Pesan",
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Daftar template tersimpan (tanpa label panjang)
            if (savedNamedTemplates.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(savedNamedTemplates, key = { it.id }) { tpl ->
                        InputChip(
                            selected = editableTemplateText.trim() == tpl.content.trim(),
                            onClick = {
                                onApplyNamedTemplate(tpl)
                                isEditingMode = true
                            },
                            label = {
                                Text(
                                    text = tpl.name,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Hapus ${tpl.name}",
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clickable { templatePendingDelete = tpl }
                                )
                            },
                            modifier = Modifier.testTag("saved_named_template_${tpl.id}")
                        )
                    }
                }
            }

            if (isEditingMode) {
                // Variabel cepat (1 baris chip tanpa deskripsi panjang)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(WA_TEMPLATE_PLACEHOLDERS, key = { it.token }) { placeholder ->
                        AssistChip(
                            onClick = {
                                val separator = if (
                                    editableTemplateText.isEmpty() ||
                                    editableTemplateText.endsWith(" ") ||
                                    editableTemplateText.endsWith("\n")
                                ) "" else " "
                                onTemplateTextChange("$editableTemplateText$separator${placeholder.token}")
                            },
                            label = {
                                Text(
                                    text = "+ ${placeholder.label}",
                                    fontSize = 11.sp
                                )
                            },
                            modifier = Modifier.testTag(
                                "insert_placeholder_${placeholder.token.trim('{', '}', '[', ']')}"
                            )
                        )
                    }
                }

                // Editor naskah penuh
                OutlinedTextField(
                    value = editableTemplateText,
                    onValueChange = onTemplateTextChange,
                    placeholder = { Text("Tulis isi pesan...", fontSize = 12.sp) },
                    minLines = 6,
                    maxLines = 14,
                    textStyle = LocalTextStyle.current.copy(
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wa_full_message_editor_input")
                )

                // Tombol simpan & reset dalam 1 baris ringkas
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onSaveToCategory,
                        enabled = editableTemplateText.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("save_category_wa_template_button")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Simpan",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            newTemplateName = ""
                            showSaveNamedDialog = true
                        },
                        enabled = editableTemplateText.isNotBlank(),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, GoldDark.copy(alpha = 0.7f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("save_named_wa_template_button")
                    ) {
                        Icon(Icons.Default.BookmarkAdd, contentDescription = null, tint = GoldDark, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Simpan Baru",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = GoldDark,
                            maxLines = 1
                        )
                    }
                }
            } else {
                // Pratinjau bersih ber-Kop Surat resmi (ketuk untuk langsung edit)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { isEditingMode = true }
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        PesantrenKopSuratHeader()
                        Text(
                            text = renderedPreviewMessage,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // Aksi Cepat Per Kategori: Reset ke Default & Kirim Tes ke WA
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onResetToDefault,
                    enabled = isCategoryCustomized || hasUnsavedEdits,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isCategoryCustomized || hasUnsavedEdits) {
                            StatusError.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("reset_category_wa_template_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = "Reset Template ${selectedCategory.shortLabel} ke Default",
                        tint = if (isCategoryCustomized || hasUnsavedEdits) {
                            StatusError
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Reset ke Default",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isCategoryCustomized || hasUnsavedEdits) {
                            StatusError
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                FilledTonalButton(
                    onClick = onSendTestToWa,
                    enabled = renderedPreviewMessage.isNotBlank(),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = EmeraldPrimary.copy(alpha = 0.14f),
                        contentColor = EmeraldPrimary
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("test_send_wa_template_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Kirim Tes ke WhatsApp",
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Kirim Tes ke WA",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    if (showSaveNamedDialog) {
        AlertDialog(
            onDismissRequest = { showSaveNamedDialog = false },
            title = { Text("Simpan Template", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                OutlinedTextField(
                    value = newTemplateName,
                    onValueChange = { newTemplateName = it },
                    label = { Text("Nama Template") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("named_wa_template_title_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newTemplateName.isNotBlank()) {
                            onSaveNamedTemplate(newTemplateName)
                            showSaveNamedDialog = false
                        }
                    },
                    enabled = newTemplateName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_save_named_wa_template_button")
                ) {
                    Text("Simpan", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSaveNamedDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Batal")
                }
            }
        )
    }

    templatePendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { templatePendingDelete = null },
            title = { Text("Hapus Template?", fontWeight = FontWeight.Bold) },
            text = { Text("\"${target.name}\" akan dihapus.", fontSize = 13.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteNamedTemplate(target.id)
                        templatePendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { templatePendingDelete = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Batal")
                }
            }
        )
    }
}
