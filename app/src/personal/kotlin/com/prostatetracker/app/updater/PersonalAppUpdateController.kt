package com.prostatetracker.app.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.prostatetracker.app.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/**
 * Orquestrador exclusivo do flavor `personal` para consulta, download, validação
 * criptográfica/identidade e abertura do instalador oficial do Android.
 *
 * Garantias:
 * - Nunca executa instalação silenciosa; sempre exige confirmação do usuário via sistema Android.
 * - Protege contra consultas e downloads duplicados via `Mutex` + `Job`.
 * - Mantém ETag para respeitar rate limit da API pública do GitHub.
 * - Apaga imediatamente arquivos rejeitados na validação SHA-256 ou assinatura.
 */
class PersonalAppUpdateController(
    private val appContext: Context,
    private val releaseClient: GitHubReleaseClient,
    private val downloader: ApkDownloader,
    private val integrityVerifier: ApkIntegrityVerifier,
    private val installedVersionName: String = BuildConfig.VERSION_NAME,
    private val installedVersionCode: Long = BuildConfig.VERSION_CODE.toLong(),
    private val fileProviderAuthority: String = "${BuildConfig.APPLICATION_ID}.fileprovider",
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : AppUpdateController {

    override val isSupported: Boolean = true

    private val _uiState = MutableStateFlow(
        AppUpdateUiState(
            isSupported = true,
            installedVersionName = installedVersionName,
            installedVersionCode = installedVersionCode,
            phase = AppUpdatePhase.IDLE,
        ),
    )
    override val uiState: StateFlow<AppUpdateUiState> = _uiState.asStateFlow()

    private val operationMutex = Mutex()
    private var activeDownloadJob: Job? = null
    private var cachedEtag: String? = null
    private var cachedLatestRelease: ValidatedReleaseInfo? = null
    private var verifiedApkFile: File? = null

    override fun checkForUpdates() {
        val currentPhase = _uiState.value.phase
        if (currentPhase == AppUpdatePhase.CHECKING ||
            currentPhase == AppUpdatePhase.DOWNLOADING ||
            currentPhase == AppUpdatePhase.VERIFYING
        ) {
            return
        }

        scope.launch {
            operationMutex.withLock {
                _uiState.update {
                    it.copy(
                        phase = AppUpdatePhase.CHECKING,
                        errorKind = null,
                        errorDetail = null,
                    )
                }

                when (val outcome = releaseClient.fetchLatestRelease(installedVersionName, cachedEtag)) {
                    is ReleaseFetchOutcome.NotModified -> {
                        cachedEtag = outcome.etag
                        val cached = cachedLatestRelease
                        if (cached != null && ReleaseVersionComparator.isRemoteVersionNewer(installedVersionName, cached.tagName)) {
                            _uiState.update {
                                it.copy(
                                    phase = if (verifiedApkFile?.exists() == true) {
                                        AppUpdatePhase.READY_TO_INSTALL
                                    } else {
                                        AppUpdatePhase.UPDATE_AVAILABLE
                                    },
                                    availableRelease = cached.toSummary(),
                                    errorKind = null,
                                    errorDetail = null,
                                )
                            }
                        } else {
                            _uiState.update {
                                it.copy(
                                    phase = AppUpdatePhase.UP_TO_DATE,
                                    availableRelease = null,
                                    errorKind = null,
                                    errorDetail = null,
                                )
                            }
                        }
                    }

                    is ReleaseFetchOutcome.UpToDate -> {
                        cachedEtag = outcome.etag
                        cachedLatestRelease = null
                        verifiedApkFile = null
                        _uiState.update {
                            it.copy(
                                phase = AppUpdatePhase.UP_TO_DATE,
                                availableRelease = null,
                                downloadedBytes = 0L,
                                totalBytes = 0L,
                                integrityVerified = false,
                                signatureVerified = false,
                                errorKind = null,
                                errorDetail = null,
                            )
                        }
                    }

                    is ReleaseFetchOutcome.IgnoredNonStable -> {
                        cachedEtag = outcome.etag
                        cachedLatestRelease = null
                        _uiState.update {
                            it.copy(
                                phase = AppUpdatePhase.UP_TO_DATE,
                                availableRelease = null,
                                errorKind = null,
                                errorDetail = null,
                            )
                        }
                    }

                    is ReleaseFetchOutcome.UpdateAvailable -> {
                        cachedEtag = outcome.etag
                        cachedLatestRelease = outcome.release
                        verifiedApkFile = null
                        _uiState.update {
                            it.copy(
                                phase = AppUpdatePhase.UPDATE_AVAILABLE,
                                availableRelease = outcome.release.toSummary(),
                                downloadedBytes = 0L,
                                totalBytes = outcome.release.apkSizeBytes,
                                integrityVerified = false,
                                signatureVerified = false,
                                errorKind = null,
                                errorDetail = null,
                            )
                        }
                    }

                    is ReleaseFetchOutcome.Failure -> {
                        _uiState.update {
                            it.copy(
                                phase = AppUpdatePhase.ERROR,
                                errorKind = outcome.kind,
                                errorDetail = outcome.detail,
                            )
                        }
                    }
                }
            }
        }
    }

    override fun startDownload() {
        val release = cachedLatestRelease ?: return
        if (activeDownloadJob?.isActive == true) return
        if (_uiState.value.phase == AppUpdatePhase.DOWNLOADING ||
            _uiState.value.phase == AppUpdatePhase.VERIFYING
        ) {
            return
        }

        activeDownloadJob = scope.launch {
            operationMutex.withLock {
                verifiedApkFile = null
                _uiState.update {
                    it.copy(
                        phase = AppUpdatePhase.DOWNLOADING,
                        downloadedBytes = 0L,
                        totalBytes = release.apkSizeBytes,
                        integrityVerified = false,
                        signatureVerified = false,
                        errorKind = null,
                        errorDetail = null,
                    )
                }

                try {
                    val downloadResult = downloader.downloadReleaseArtifacts(
                        release = release,
                        onProgress = { downloaded, total ->
                            _uiState.update { current ->
                                if (current.phase == AppUpdatePhase.DOWNLOADING) {
                                    current.copy(
                                        downloadedBytes = downloaded,
                                        totalBytes = if (total > 0L) total else current.totalBytes,
                                    )
                                } else {
                                    current
                                }
                            }
                        },
                    )

                    when (downloadResult) {
                        is DownloadOutcome.Failure -> {
                            _uiState.update {
                                it.copy(
                                    phase = AppUpdatePhase.ERROR,
                                    errorKind = downloadResult.kind,
                                    errorDetail = downloadResult.detail,
                                )
                            }
                            return@withLock
                        }

                        is DownloadOutcome.Success -> {
                            _uiState.update {
                                it.copy(
                                    phase = AppUpdatePhase.VERIFYING,
                                    downloadedBytes = downloadResult.apkFile.length(),
                                    totalBytes = release.apkSizeBytes.coerceAtLeast(downloadResult.apkFile.length()),
                                )
                            }

                            val verification = integrityVerifier.verifyDownloadedApk(
                                apkFile = downloadResult.apkFile,
                                checksumFileContent = downloadResult.checksumContent,
                                expectedAssetFileName = release.apkAssetName,
                                expectedReleaseTag = release.tagName,
                            )

                            when (verification) {
                                is ApkVerificationResult.Verified -> {
                                    verifiedApkFile = downloadResult.apkFile
                                    _uiState.update {
                                        it.copy(
                                            phase = AppUpdatePhase.READY_TO_INSTALL,
                                            integrityVerified = true,
                                            signatureVerified = true,
                                            errorKind = null,
                                            errorDetail = null,
                                        )
                                    }
                                }

                                is ApkVerificationResult.Rejected -> {
                                    // Segurança: apaga imediatamente qualquer APK rejeitado
                                    runCatching { downloadResult.apkFile.delete() }
                                    verifiedApkFile = null
                                    _uiState.update {
                                        it.copy(
                                            phase = AppUpdatePhase.ERROR,
                                            integrityVerified = false,
                                            signatureVerified = false,
                                            errorKind = verification.kind,
                                            errorDetail = verification.detail,
                                        )
                                    }
                                }
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    _uiState.update {
                        it.copy(
                            phase = if (cachedLatestRelease != null) {
                                AppUpdatePhase.UPDATE_AVAILABLE
                            } else {
                                AppUpdatePhase.IDLE
                            },
                            downloadedBytes = 0L,
                            integrityVerified = false,
                            signatureVerified = false,
                            errorKind = null,
                            errorDetail = null,
                        )
                    }
                }
            }
        }
    }

    override fun cancelDownload() {
        downloader.cancelActiveDownload()
        activeDownloadJob?.cancel()
        activeDownloadJob = null
        _uiState.update { current ->
            if (current.phase == AppUpdatePhase.DOWNLOADING || current.phase == AppUpdatePhase.VERIFYING) {
                current.copy(
                    phase = if (cachedLatestRelease != null) AppUpdatePhase.UPDATE_AVAILABLE else AppUpdatePhase.IDLE,
                    downloadedBytes = 0L,
                    integrityVerified = false,
                    signatureVerified = false,
                    errorKind = null,
                    errorDetail = null,
                )
            } else {
                current
            }
        }
    }

    override fun requestInstall(context: Context): InstallLaunchOutcome {
        val apkFile = verifiedApkFile
        val currentState = _uiState.value
        if (apkFile == null ||
            !apkFile.exists() ||
            currentState.phase != AppUpdatePhase.READY_TO_INSTALL ||
            !currentState.integrityVerified ||
            !currentState.signatureVerified
        ) {
            return InstallLaunchOutcome.NOT_READY
        }

        if (!context.packageManager.canRequestPackageInstalls()) {
            val openedSettings = runCatching {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}"),
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            }.getOrDefault(false)

            _uiState.update {
                it.copy(
                    errorKind = AppUpdateErrorKind.INSTALL_PERMISSION_REQUIRED,
                    errorDetail = null,
                )
            }
            return if (openedSettings) {
                InstallLaunchOutcome.PERMISSION_SETTINGS_OPENED
            } else {
                InstallLaunchOutcome.FAILED
            }
        }

        return runCatching {
            val contentUri = FileProvider.getUriForFile(context, fileProviderAuthority, apkFile)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            _uiState.update { it.copy(errorKind = null, errorDetail = null) }
            InstallLaunchOutcome.LAUNCHED
        }.getOrElse {
            _uiState.update {
                it.copy(
                    errorKind = AppUpdateErrorKind.INSTALL_LAUNCH_FAILED,
                    errorDetail = "Não foi possível abrir o instalador do Android",
                )
            }
            InstallLaunchOutcome.FAILED
        }
    }

    override fun clearError() {
        _uiState.update { current ->
            val nextPhase = when {
                verifiedApkFile?.exists() == true && current.integrityVerified && current.signatureVerified ->
                    AppUpdatePhase.READY_TO_INSTALL
                cachedLatestRelease != null -> AppUpdatePhase.UPDATE_AVAILABLE
                else -> AppUpdatePhase.IDLE
            }
            current.copy(
                phase = nextPhase,
                errorKind = null,
                errorDetail = null,
            )
        }
    }
}
