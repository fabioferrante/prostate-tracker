package com.prostatetracker.app.updater

import android.content.Context
import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Implementação No-Op exclusiva do flavor `storeNeutral`.
 * Não possui código de rede, download, verificação de APK, FileProvider de updates ou UI.
 */
class StoreNeutralNoOpAppUpdateController : AppUpdateController {
    override val isSupported: Boolean = false
    override val uiState: StateFlow<AppUpdateUiState> = MutableStateFlow(
        AppUpdateUiState(
            isSupported = false,
            phase = AppUpdatePhase.UNSUPPORTED,
        ),
    ).asStateFlow()

    override fun checkForUpdates() = Unit
    override fun startDownload() = Unit
    override fun cancelDownload() = Unit
    override fun requestInstall(context: Context): InstallLaunchOutcome = InstallLaunchOutcome.NOT_READY
    override fun clearError() = Unit
}

class StoreNeutralNoOpAppUpdateUiSection : AppUpdateUiSection {
    @Composable
    override fun Render(
        state: AppUpdateUiState,
        onCheckForUpdates: () -> Unit,
        onStartDownload: () -> Unit,
        onCancelDownload: () -> Unit,
        onRequestInstall: () -> Unit,
        onClearError: () -> Unit,
    ) {
        // Intencionalmente vazio no flavor storeNeutral.
    }
}
