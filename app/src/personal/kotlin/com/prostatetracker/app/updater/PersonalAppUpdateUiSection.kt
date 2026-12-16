package com.prostatetracker.app.updater

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.prostatetracker.app.R
import com.prostatetracker.core.designsystem.components.PtBannerVariant
import com.prostatetracker.core.designsystem.components.PtCard
import com.prostatetracker.core.designsystem.components.PtClinicalBanner
import com.prostatetracker.core.designsystem.components.PtPrimaryButton
import com.prostatetracker.core.designsystem.components.PtSecondaryButton
import com.prostatetracker.core.designsystem.theme.PtTheme
import java.util.Locale

/**
 * Interface exclusiva do flavor `personal` para consulta, download, validação e
 * instalação assistida de atualizações via GitHub Releases.
 */
class PersonalAppUpdateUiSection : AppUpdateUiSection {

    @Composable
    override fun Render(
        state: AppUpdateUiState,
        onCheckForUpdates: () -> Unit,
        onStartDownload: () -> Unit,
        onCancelDownload: () -> Unit,
        onRequestInstall: () -> Unit,
        onClearError: () -> Unit,
    ) {
        if (!state.isSupported) return
        val colors = PtTheme.colors

        PtCard(animateSize = true) {
            Text(
                text = stringResource(R.string.updater_card_title),
                style = PtTheme.typography.titleLarge,
                color = colors.onSurface,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
            Text(
                text = stringResource(
                    R.string.updater_installed_version,
                    state.installedVersionName,
                    state.installedVersionCode,
                ),
                style = PtTheme.typography.monoSmall,
                color = colors.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))

            when (state.phase) {
                AppUpdatePhase.IDLE, AppUpdatePhase.UNSUPPORTED -> {
                    Text(
                        text = stringResource(R.string.updater_idle_hint),
                        style = PtTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                    PtSecondaryButton(
                        text = stringResource(R.string.updater_action_check),
                        leadingIcon = Icons.Outlined.SystemUpdate,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onCheckForUpdates,
                    )
                }

                AppUpdatePhase.CHECKING -> {
                    Text(
                        text = stringResource(R.string.updater_status_checking),
                        style = PtTheme.typography.bodyMedium,
                        color = colors.onSurface,
                    )
                    Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = colors.primary,
                    )
                }

                AppUpdatePhase.UP_TO_DATE -> {
                    PtClinicalBanner(
                        variant = PtBannerVariant.INFO,
                        title = stringResource(R.string.updater_up_to_date_title),
                        description = stringResource(R.string.updater_up_to_date_body, state.installedVersionName),
                    )
                    Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                    PtSecondaryButton(
                        text = stringResource(R.string.updater_action_check_again),
                        leadingIcon = Icons.Outlined.SystemUpdate,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onCheckForUpdates,
                    )
                }

                AppUpdatePhase.UPDATE_AVAILABLE -> {
                    val release = state.availableRelease
                    if (release != null) {
                        ReleaseMetadataBlock(release = release)
                        Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                        PtPrimaryButton(
                            text = stringResource(R.string.updater_action_download, release.tagName),
                            leadingIcon = Icons.Outlined.Download,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = onStartDownload,
                        )
                    }
                }

                AppUpdatePhase.DOWNLOADING -> {
                    val release = state.availableRelease
                    if (release != null) {
                        Text(
                            text = stringResource(R.string.updater_status_downloading, release.tagName),
                            style = PtTheme.typography.bodyMedium,
                            color = colors.onSurface,
                        )
                    }
                    Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                    val total = state.totalBytes.coerceAtLeast(1L)
                    val progress = (state.downloadedBytes.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = colors.primary,
                    )
                    Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${formatMegabytes(state.downloadedBytes)} / ${formatMegabytes(state.totalBytes)}",
                            style = PtTheme.typography.monoSmall,
                            color = colors.onSurfaceVariant,
                        )
                        Text(
                            text = "${(progress * 100).toInt()}%",
                            style = PtTheme.typography.monoSmall,
                            color = colors.primary,
                        )
                    }
                    Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                    PtSecondaryButton(
                        text = stringResource(R.string.updater_action_cancel_download),
                        leadingIcon = Icons.Outlined.Close,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onCancelDownload,
                    )
                }

                AppUpdatePhase.VERIFYING -> {
                    Text(
                        text = stringResource(R.string.updater_status_verifying),
                        style = PtTheme.typography.bodyMedium,
                        color = colors.onSurface,
                    )
                    Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = colors.primary,
                    )
                }

                AppUpdatePhase.READY_TO_INSTALL -> {
                    val release = state.availableRelease
                    if (release != null) {
                        ReleaseMetadataBlock(release = release)
                        Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                    }
                    PtClinicalBanner(
                        variant = PtBannerVariant.INFO,
                        title = stringResource(R.string.updater_verified_title),
                        description = stringResource(R.string.updater_verified_body),
                    )
                    if (state.errorKind == AppUpdateErrorKind.INSTALL_PERMISSION_REQUIRED) {
                        Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                        PtClinicalBanner(
                            variant = PtBannerVariant.CAUTION,
                            title = stringResource(R.string.updater_permission_title),
                            description = stringResource(R.string.updater_permission_body),
                        )
                    }
                    Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                    PtPrimaryButton(
                        text = stringResource(R.string.updater_action_install),
                        leadingIcon = Icons.Outlined.VerifiedUser,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onRequestInstall,
                    )
                }

                AppUpdatePhase.ERROR -> {
                    val errorText = resolveErrorMessage(state.errorKind)
                    PtClinicalBanner(
                        variant = PtBannerVariant.ERROR,
                        title = stringResource(R.string.updater_error_title),
                        description = errorText,
                        actionLabel = stringResource(R.string.updater_action_retry),
                        onActionClick = {
                            onClearError()
                            onCheckForUpdates()
                        },
                    )
                }
            }
        }
    }

    @Composable
    private fun ReleaseMetadataBlock(release: AvailableReleaseSummary) {
        val colors = PtTheme.colors
        Column(verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.xs)) {
            Text(
                text = stringResource(R.string.updater_available_version, release.tagName),
                style = PtTheme.typography.titleLarge,
                color = colors.primary,
            )
            Text(
                text = stringResource(
                    R.string.updater_download_size,
                    release.apkFileName,
                    formatMegabytes(release.apkSizeBytes),
                ),
                style = PtTheme.typography.monoSmall,
                color = colors.onSurfaceVariant,
            )
            if (release.releaseNotes.isNotBlank()) {
                Text(
                    text = stringResource(R.string.updater_release_notes_label),
                    style = PtTheme.typography.labelMedium,
                    color = colors.onSurface,
                )
                Text(
                    text = release.releaseNotes,
                    style = PtTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }

    @Composable
    private fun resolveErrorMessage(kind: AppUpdateErrorKind?): String = when (kind) {
        AppUpdateErrorKind.OFFLINE -> stringResource(R.string.updater_err_offline)
        AppUpdateErrorKind.TIMEOUT -> stringResource(R.string.updater_err_timeout)
        AppUpdateErrorKind.HTTP_FORBIDDEN,
        AppUpdateErrorKind.HTTP_RATE_LIMITED,
        -> stringResource(R.string.updater_err_rate_limit)
        AppUpdateErrorKind.HTTP_NOT_FOUND -> stringResource(R.string.updater_err_not_found)
        AppUpdateErrorKind.HTTP_SERVER_ERROR -> stringResource(R.string.updater_err_server)
        AppUpdateErrorKind.MISSING_APK_ASSET,
        AppUpdateErrorKind.MISSING_CHECKSUM_ASSET,
        -> stringResource(R.string.updater_err_missing_assets)
        AppUpdateErrorKind.DOWNLOAD_INCOMPLETE,
        AppUpdateErrorKind.DOWNLOAD_FAILED,
        -> stringResource(R.string.updater_err_download_failed)
        AppUpdateErrorKind.CHECKSUM_MISMATCH -> stringResource(R.string.updater_err_checksum)
        AppUpdateErrorKind.PACKAGE_MISMATCH -> stringResource(R.string.updater_err_package)
        AppUpdateErrorKind.VERSION_NOT_NEWER -> stringResource(R.string.updater_err_version_not_newer)
        AppUpdateErrorKind.SIGNATURE_MISMATCH -> stringResource(R.string.updater_err_signature)
        AppUpdateErrorKind.CORRUPTED_APK -> stringResource(R.string.updater_err_corrupted)
        AppUpdateErrorKind.INSTALL_PERMISSION_REQUIRED -> stringResource(R.string.updater_permission_body)
        AppUpdateErrorKind.INSTALL_LAUNCH_FAILED -> stringResource(R.string.updater_err_install_launch)
        AppUpdateErrorKind.INVALID_RESPONSE, null -> stringResource(R.string.updater_err_invalid_response)
    }

    private fun formatMegabytes(bytes: Long): String {
        if (bytes <= 0L) return "0,0 MB"
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        return String.format(Locale.getDefault(), "%.1f MB", mb)
    }
}
