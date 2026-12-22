package com.example.ui.scaffold

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.InstitutionSettings
import com.example.data.model.UserProfile
import com.example.ui.SimpUiState
import com.example.ui.SimpViewModel

/**
 * Minimal Immutable State Holder for root-level SIMP Al-Mustaqim UI state.
 * Keeps root subscriptions restricted exclusively to navigation/theme (`uiState`),
 * active user (`currentUser`), and institution branding (`institution`).
 * All domain data lists (students, invoices, attendance, pocket money, laundry, etc.)
 * are collected inside isolated tab/dialog/badge recomposition scopes so mutating data
 * never triggers root-level re-renders of the Scaffold or unrelated screens.
 */
@Immutable
data class SimpAppState(
    val uiState: SimpUiState,
    val currentUser: UserProfile,
    val institution: InstitutionSettings,
    val snackbarHostState: SnackbarHostState
)

/**
 * Remember and collect ONLY the 3 core root ViewModel flows to eliminate root recomposition storms.
 */
@Composable
fun rememberSimpAppState(
    viewModel: SimpViewModel,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() }
): SimpAppState {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val institution by viewModel.institution.collectAsStateWithLifecycle()

    return remember(
        uiState,
        currentUser,
        institution,
        snackbarHostState
    ) {
        SimpAppState(
            uiState = uiState,
            currentUser = currentUser,
            institution = institution,
            snackbarHostState = snackbarHostState
        )
    }
}
