package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.MadinClassConfig
import com.example.data.model.MadinWeeklyDaySlot
import com.example.data.model.MasterKitab
import com.example.data.model.MasterTeacher
import com.example.ui.theme.*

/**
 * Kartu Tabel Jadwal Pelajaran Kelas Diniyah (Senin s/d Ahad) untuk setiap Kelas (Kelas 1 - Kelas 4)
 * sesuai dengan gambar Jadwal Pelajaran Kelas Diniyah Ponpes Al Mustaqim Tahun 2026/2027.
 */
@Composable
fun MadinWeeklyScheduleTableCard(
    config: MadinClassConfig,
    isAdmin: Boolean,
    onEditFullClass: () -> Unit,
    onEditDaySlot: (MadinWeeklyDaySlot) -> Unit
) {
    val scrollState = rememberScrollState()
    val days = config.weeklySchedule

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("madin_schedule_card_${config.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, EmeraldPrimary.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Card Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = EmeraldPrimary
                    ) {
                        Text(
                            text = config.className.uppercase(),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${config.room} • Wali: ${config.waliKelasName}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Tahun Ajaran ${config.academicYear} • ${config.totalStudents} Santri",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (isAdmin) {
                    Button(
                        onClick = onEditFullClass,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .height(30.dp)
                            .testTag("edit_class_schedule_${config.id}")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Edit Jadwal", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Scrollable Weekly Table (7 Days: SENIN - AHAD x 4 Time Slots: Ba'da Ashar, Ba'da Maghrib, Ba'da Isya', Ba'da Subuh)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                    .horizontalScroll(scrollState)
            ) {
                val timeColWidth = 96.dp
                val dayColWidth = 122.dp

                Column {
                    // Header Row: Waktu | SENIN | SELASA | RABU | KAMIS | JUM'AT | SABTU | AHAD
                    Row(
                        modifier = Modifier
                            .background(EmeraldPrimary.copy(alpha = 0.14f))
                    ) {
                        Box(
                            modifier = Modifier
                                .width(timeColWidth)
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = "WAKTU",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = EmeraldPrimary
                            )
                        }
                        days.forEach { slot ->
                            Box(
                                modifier = Modifier
                                    .width(dayColWidth)
                                    .clickable(enabled = isAdmin) { onEditDaySlot(slot) }
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = slot.dayName,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = EmeraldPrimary
                                    )
                                    if (isAdmin) {
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "Edit ${slot.dayName}",
                                            tint = EmeraldPrimary.copy(alpha = 0.7f),
                                            modifier = Modifier.size(11.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Row 1: Ba'da Ashar (Mapel, Kitab & Guru)
                    Row(
                        modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(timeColWidth)
                                .padding(horizontal = 6.dp, vertical = 10.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = "Ba'da Ashar",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        days.forEach { slot ->
                            Column(
                                modifier = Modifier
                                    .width(dayColWidth)
                                    .clickable(enabled = isAdmin) { onEditDaySlot(slot) }
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = slot.asharSubject,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (slot.asharKitab.isNotBlank() && !slot.asharKitab.equals(slot.asharSubject, ignoreCase = true)) {
                                    Text(
                                        text = "(${slot.asharKitab})",
                                        fontSize = 9.sp,
                                        color = EmeraldPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (slot.asharTeacher.isNotBlank()) {
                                    Text(
                                        text = slot.asharTeacher,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Row 2: Ba'da Maghrib (Al Qur'an / Sholawat Al Barzanji - Hijau seperti pada gambar)
                    Row(
                        modifier = Modifier.background(Color(0xFF84A98C).copy(alpha = 0.25f))
                    ) {
                        Box(
                            modifier = Modifier
                                .width(timeColWidth)
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = "Ba'da Maghrib",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary
                            )
                        }
                        days.forEach { slot ->
                            Box(
                                modifier = Modifier
                                    .width(dayColWidth)
                                    .clickable(enabled = isAdmin) { onEditDaySlot(slot) }
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = slot.maghribSubject,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = EmeraldPrimary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Row 3: Ba'da Isya' (Mapel, Kitab & Guru / Tadarus Bersama / Kajian Umum / Khitobah / Mujahadah)
                    Row(
                        modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(timeColWidth)
                                .padding(horizontal = 6.dp, vertical = 10.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = "Ba'da Isya'",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        days.forEach { slot ->
                            Column(
                                modifier = Modifier
                                    .width(dayColWidth)
                                    .clickable(enabled = isAdmin) { onEditDaySlot(slot) }
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = slot.isyaSubject,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (slot.isyaKitab.isNotBlank() &&
                                    !slot.isyaKitab.equals(slot.isyaSubject, ignoreCase = true) &&
                                    !slot.isyaKitab.equals("Al Qur'an / Qiro'ah", ignoreCase = true) &&
                                    !slot.isyaKitab.equals("Al Qur'an", ignoreCase = true)
                                ) {
                                    Text(
                                        text = "(${slot.isyaKitab})",
                                        fontSize = 9.sp,
                                        color = DanaBlue,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (slot.isyaTeacher.isNotBlank()) {
                                    Text(
                                        text = slot.isyaTeacher,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Row 4: Ba'da Subuh (Bpk. Muhammad Amin/Hujjah Ahlussunah Wal Jamaah, Ziarah/Yasin Tahlil, Yasin Fadhilah - Oranye muda sesuai gambar)
                    Row(
                        modifier = Modifier.background(Color(0xFFF4A261).copy(alpha = 0.22f))
                    ) {
                        Box(
                            modifier = Modifier
                                .width(timeColWidth)
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = "Ba'da Subuh",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFB45309)
                            )
                        }
                        days.forEach { slot ->
                            Column(
                                modifier = Modifier
                                    .width(dayColWidth)
                                    .clickable(enabled = isAdmin) { onEditDaySlot(slot) }
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = slot.subuhSubject,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (slot.subuhTeacher.isNotBlank()) {
                                    Text(
                                        text = slot.subuhTeacher,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFFB45309),
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Tabel Referensi Kitab Per Kelas (Kelas 1, Kelas 2, Kelas 3, Kelas 4)
 * sesuai dengan tabel bagian bawah pada gambar Jadwal Pelajaran Kelas Diniyah Ponpes Al Mustaqim.
 */
@Composable
fun MadinKitabMatrixCard(
    masterKitabs: List<MasterKitab>,
    madinClassConfigs: List<MadinClassConfig>,
    isAdmin: Boolean,
    onEditKitab: (MasterKitab) -> Unit,
    onAddKitab: () -> Unit
) {
    val scrollState = rememberScrollState()

    // Helper untuk mencari kitab dari masterKitabs atau jadwal kelas
    fun findKitabTitle(categoryKey: String, classNum: Int, fallback: String): Pair<String, MasterKitab?> {
        val classLabel = "Kelas $classNum"
        val matched = masterKitabs.find { k ->
            k.category.contains(categoryKey, ignoreCase = true) &&
                    k.targetClass.contains(classLabel, ignoreCase = true)
        }
        return (matched?.title ?: fallback) to matched
    }

    val matrixRows = remember(masterKitabs, madinClassConfigs) {
        listOf(
            "Fiqih" to listOf(
                findKitabTitle("Fiqih", 1, "Mabadi' Fiqih I"),
                findKitabTitle("Fiqih", 2, "Mabadi' Fiqih II"),
                findKitabTitle("Fiqih", 3, "Safinatunnajah"),
                findKitabTitle("Fiqih", 4, "Fatkhul Qarib")
            ),
            "Akhlaq" to listOf(
                findKitabTitle("Akhlaq", 1, "Akhlaq Lil Banin I"),
                findKitabTitle("Akhlaq", 2, "Akhlaq Lil Banin II"),
                findKitabTitle("Akhlaq", 3, "Ta'lim Muta'alim"),
                findKitabTitle("Akhlaq", 4, "Ta'lim Muta'alim")
            ),
            "Tauhid" to listOf(
                findKitabTitle("Tauhid", 1, "Aqidatul awam"),
                findKitabTitle("Tauhid", 2, "Aqidatul Awam"),
                findKitabTitle("Tauhid", 3, "Tijanuddarori"),
                findKitabTitle("Tauhid", 4, "Kitab Umum")
            ),
            "Fiqih / Nahwu" to listOf(
                findKitabTitle("Nahwu", 1, "Asy Syabrowi"),
                findKitabTitle("Nahwu", 2, "Al Jurumiyah"),
                findKitabTitle("Nahwu", 3, "Al Jurumiyah"),
                findKitabTitle("Nahwu", 4, "Imrithi")
            ),
            "Shorof" to listOf(
                findKitabTitle("Shorof", 1, "Amtsilatutashrifiyah"),
                findKitabTitle("Shorof", 2, "Amtsilatutashrifiyah"),
                findKitabTitle("Shorof", 3, "Amtsilatutashrifiyah"),
                findKitabTitle("Shorof", 4, "Al Izzi")
            ),
            "Tarikh" to listOf(
                findKitabTitle("Tarikh", 1, "Khulashoh I"),
                findKitabTitle("Tarikh", 2, "Khulashoh II"),
                findKitabTitle("Tarikh", 3, "Khulashoh III"),
                findKitabTitle("Tarikh", 4, "Usfuriyah")
            ),
            "Hadits" to listOf(
                findKitabTitle("Hadits", 1, "Tsalatsu rosail"),
                findKitabTitle("Hadits", 2, "Washiyatul Mustofa"),
                findKitabTitle("Hadits", 3, "Arba'in Nawawi"),
                findKitabTitle("Hadits", 4, "Bulughul Marom")
            ),
            "Tajwid" to listOf(
                findKitabTitle("Tajwid", 1, "Tanwirul Qori'"),
                findKitabTitle("Tajwid", 2, "Syifaul Jinan"),
                findKitabTitle("Tajwid", 3, "Tuhfatul Athfal"),
                findKitabTitle("Tajwid", 4, "Jazariyah")
            ),
            "Lughot" to listOf(
                findKitabTitle("Lughot", 1, "Ro'sun Sirah"),
                findKitabTitle("Lughot", 2, "Durusul Arobiyah 1"),
                findKitabTitle("Lughot", 3, "Durusul Arobiyah 2"),
                findKitabTitle("Usul Fiqh", 4, "Usul Fiqh")
            )
        )
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("madin_kitab_matrix_card"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, GoldAccent.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "DAFTAR KITAB KELAS DINIYAH (KELAS 1 - KELAS 4)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = EmeraldPrimary
                    )
                    Text(
                        text = if (isAdmin) "Ketuk nama kitab pada tabel untuk mengedit kitab" else "Kurikulum Kitab Pondok Pesantren Al Mustaqim",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isAdmin) {
                    OutlinedButton(
                        onClick = onAddKitab,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Kitab", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                    .horizontalScroll(scrollState)
            ) {
                val mapelColWidth = 96.dp
                val classColWidth = 135.dp

                Column {
                    // Header
                    Row(
                        modifier = Modifier.background(EmeraldPrimary.copy(alpha = 0.15f))
                    ) {
                        Box(
                            modifier = Modifier
                                .width(mapelColWidth)
                                .padding(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Text("Kitab / Mapel", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = EmeraldPrimary)
                        }
                        listOf("Kelas 1", "Kelas 2", "Kelas 3", "Kelas 4").forEach { cls ->
                            Box(
                                modifier = Modifier
                                    .width(classColWidth)
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(cls, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = EmeraldPrimary)
                            }
                        }
                    }

                    matrixRows.forEach { (subjectName, classKitabs) ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(mapelColWidth)
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                    .padding(horizontal = 8.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = subjectName,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            classKitabs.forEach { (kitabName, kitabObj) ->
                                Box(
                                    modifier = Modifier
                                        .width(classColWidth)
                                        .clickable(enabled = isAdmin && kitabObj != null) {
                                            kitabObj?.let { onEditKitab(it) }
                                        }
                                        .padding(horizontal = 8.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = kitabName,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TeacherCardItem(
    teacher: MasterTeacher,
    isAdmin: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(EmeraldContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = teacher.name.replace("Bpk. ", "").replace("Ustazah ", "").replace("Gus ", "").take(2).uppercase(),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp,
                    color = EmeraldPrimary
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = teacher.name,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (teacher.status == "Aktif") StatusSuccessContainer else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = teacher.status,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (teacher.status == "Aktif") StatusSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                if (teacher.notes.isNotBlank()) {
                    Text(
                        text = teacher.notes,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = GenZSecondaryContainer.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = teacher.specialization,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = GenZSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = EmeraldContainer.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = teacher.assignedClass,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = EmeraldPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            if (isAdmin) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit", tint = EmeraldPrimary, modifier = Modifier.size(17.dp))
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Hapus", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(17.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun KitabCardItem(
    kitab: MasterKitab,
    isAdmin: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(GoldAccent.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.AutoStories, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = kitab.title,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = kitab.author,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (isAdmin) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit", tint = EmeraldPrimary, modifier = Modifier.size(17.dp))
                        }
                        IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "Hapus", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(17.dp))
                        }
                    }
                }
            }

            if (kitab.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = kitab.description,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = DanaBlueContainer
                ) {
                    Text(
                        text = kitab.category,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = DanaBlue,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = EmeraldContainer
                ) {
                    Text(
                        text = kitab.targetClass,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EmeraldPrimary,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}
