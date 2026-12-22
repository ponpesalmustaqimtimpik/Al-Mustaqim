package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.EmeraldPrimary
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * State ringan untuk lazy loading / pagination bertahap di Jetpack Compose
 * agar daftar santri dan daftar mutasi yang panjang tetap ringan, cepat,
 * dan hanya menyusun batch data sesuai kebutuhan scroll pengguna.
 */
@Stable
class LazyPaginationState(
    initialPageSize: Int,
    private val pageStep: Int,
    totalCount: Int
) {
    private var currentTotal by mutableIntStateOf(totalCount)
    var visibleCount by mutableIntStateOf(initialPageSize.coerceAtMost(totalCount).coerceAtLeast(0))
        private set

    val hasMore: Boolean
        get() = visibleCount < currentTotal

    val remainingCount: Int
        get() = (currentTotal - visibleCount).coerceAtLeast(0)

    internal fun syncTotal(newTotal: Int, initialPageSize: Int) {
        currentTotal = newTotal
        visibleCount = when {
            newTotal <= 0 -> 0
            visibleCount == 0 -> initialPageSize.coerceAtMost(newTotal)
            visibleCount > newTotal -> newTotal
            else -> visibleCount
        }
    }

    fun loadMore() {
        if (visibleCount < currentTotal) {
            visibleCount = (visibleCount + pageStep).coerceAtMost(currentTotal)
        }
    }

    fun loadAll() {
        visibleCount = currentTotal
    }
}

@Composable
fun rememberLazyPaginationState(
    totalCount: Int,
    initialPageSize: Int = 20,
    pageStep: Int = 20,
    resetKey: Any? = Unit
): LazyPaginationState {
    val state = remember(resetKey, initialPageSize, pageStep) {
        LazyPaginationState(
            initialPageSize = initialPageSize,
            pageStep = pageStep,
            totalCount = totalCount
        )
    }
    LaunchedEffect(state, totalCount, initialPageSize) {
        state.syncTotal(totalCount, initialPageSize)
    }
    return state
}

/**
 * Memicu penambahan halaman otomatis saat pengguna menggulir mendekati akhir LazyColumn.
 */
@Composable
fun LazyListLoadMoreTrigger(
    listState: LazyListState,
    hasMore: Boolean,
    onLoadMore: () -> Unit,
    prefetchDistance: Int = 4
) {
    val currentOnLoadMore by rememberUpdatedState(onLoadMore)
    LaunchedEffect(listState, hasMore, prefetchDistance) {
        if (!hasMore) return@LaunchedEffect
        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            totalItems > 0 && lastVisibleIndex >= (totalItems - 1 - prefetchDistance).coerceAtLeast(0)
        }
            .distinctUntilChanged()
            .collect { shouldLoadMore ->
                if (shouldLoadMore) {
                    currentOnLoadMore()
                }
            }
    }
}

/**
 * Memicu penambahan halaman otomatis saat pengguna menggulir mendekati akhir LazyVerticalGrid.
 */
@Composable
fun LazyGridLoadMoreTrigger(
    gridState: LazyGridState,
    hasMore: Boolean,
    onLoadMore: () -> Unit,
    prefetchDistance: Int = 4
) {
    val currentOnLoadMore by rememberUpdatedState(onLoadMore)
    LaunchedEffect(gridState, hasMore, prefetchDistance) {
        if (!hasMore) return@LaunchedEffect
        snapshotFlow {
            val layoutInfo = gridState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            totalItems > 0 && lastVisibleIndex >= (totalItems - 1 - prefetchDistance).coerceAtLeast(0)
        }
            .distinctUntilChanged()
            .collect { shouldLoadMore ->
                if (shouldLoadMore) {
                    currentOnLoadMore()
                }
            }
    }
}

/**
 * Footer interaktif untuk memuat batch data berikutnya secara manual maupun indikator progres lazy loading.
 */
@Composable
fun LazyLoadMoreFooter(
    shownCount: Int,
    totalCount: Int,
    itemLabel: String,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "lazy_load_more_footer"
) {
    val remaining = (totalCount - shownCount).coerceAtLeast(0)
    if (remaining <= 0) return

    Surface(
        onClick = onLoadMore,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.ExpandMore,
                contentDescription = "Muat $itemLabel berikutnya",
                tint = EmeraldPrimary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Muat lebih banyak ($shownCount/$totalCount $itemLabel • +$remaining lagi)",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = EmeraldPrimary
            )
        }
    }
}
