package com.prostatetracker.app.updater

import android.content.Context
import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.StateFlow

/**
 * Contrato neutro do atualizador de aplicativo.
 *
 * - No flavor `personal`, é implementado por `PersonalAppUpdateController` + `PersonalAppUpdateUiSection`.
 * - No flavor `storeNeutral`, é implementado por `StoreNeutralNoOpAppUpdateController` + `StoreNeutralNoOpAppUpdateUiSection`,
 *   garantindo ausência física de código funcional, UI e permissão `REQUEST_INSTALL_PACKAGES`.
 */
interface AppUpdateController {
    val isSupported: Boolean
    val uiState: StateFlow<AppUpdateUiState>

    fun checkForUpdates()
    fun startDownload()
    fun cancelDownload()
    fun requestInstall(context: Context): InstallLaunchOutcome
    fun clearError()
}

interface AppUpdateUiSection {
    @Composable
    fun Render(
        state: AppUpdateUiState,
        onCheckForUpdates: () -> Unit,
        onStartDownload: () -> Unit,
        onCancelDownload: () -> Unit,
        onRequestInstall: () -> Unit,
        onClearError: () -> Unit,
    )
}

enum class AppUpdatePhase {
    UNSUPPORTED,
    IDLE,
    CHECKING,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    DOWNLOADING,
    VERIFYING,
    READY_TO_INSTALL,
    ERROR,
}

enum class AppUpdateErrorKind {
    OFFLINE,
    TIMEOUT,
    HTTP_FORBIDDEN,
    HTTP_NOT_FOUND,
    HTTP_RATE_LIMITED,
    HTTP_SERVER_ERROR,
    INVALID_RESPONSE,
    MISSING_APK_ASSET,
    MISSING_CHECKSUM_ASSET,
    DOWNLOAD_FAILED,
    DOWNLOAD_INCOMPLETE,
    CHECKSUM_MISMATCH,
    PACKAGE_MISMATCH,
    VERSION_NOT_NEWER,
    SIGNATURE_MISMATCH,
    CORRUPTED_APK,
    INSTALL_PERMISSION_REQUIRED,
    INSTALL_LAUNCH_FAILED,
}

enum class InstallLaunchOutcome {
    LAUNCHED,
    PERMISSION_SETTINGS_OPENED,
    NOT_READY,
    FAILED,
}

data class AvailableReleaseSummary(
    val tagName: String,
    val releaseNotes: String,
    val apkFileName: String,
    val apkSizeBytes: Long,
    val publishedAtIso: String?,
)

data class AppUpdateUiState(
    val isSupported: Boolean = false,
    val installedVersionName: String = "",
    val installedVersionCode: Long = 0L,
    val phase: AppUpdatePhase = AppUpdatePhase.UNSUPPORTED,
    val availableRelease: AvailableReleaseSummary? = null,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val integrityVerified: Boolean = false,
    val signatureVerified: Boolean = false,
    val errorKind: AppUpdateErrorKind? = null,
    val errorDetail: String? = null,
)
