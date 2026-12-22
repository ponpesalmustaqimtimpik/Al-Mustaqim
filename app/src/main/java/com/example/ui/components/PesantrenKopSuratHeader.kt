package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.EmeraldPrimary

/**
 * Header Kop Surat resmi Pondok Pesantren Al-Mustaqim (latar belakang transparan)
 * untuk setiap kartu dan pratinjau pesan pemberitahuan.
 */
@Composable
fun PesantrenKopSuratHeader(
    modifier: Modifier = Modifier,
    showBottomDivider: Boolean = true
) {
    Column(
        modifier = modifier.fillMaxWidth()
    ) {
        Image(
            painter = painterResource(id = R.drawable.kop_surat_menubar_bg),
            contentDescription = "Kop Surat Pondok Pesantren Al-Mustaqim",
            contentScale = ContentScale.FillWidth,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1400f / 347f)
                .padding(horizontal = 6.dp, vertical = 3.dp)
        )
        if (showBottomDivider) {
            HorizontalDivider(
                thickness = 1.dp,
                color = EmeraldPrimary.copy(alpha = 0.25f)
            )
        }
    }
}
