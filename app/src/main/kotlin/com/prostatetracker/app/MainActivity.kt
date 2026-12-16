package com.prostatetracker.app

import android.app.ActivityManager
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.util.Log
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.prostatetracker.app.agenda.AgendaNotificationContentPolicy
import com.prostatetracker.app.state.MainViewModel
import com.prostatetracker.app.ui.ProstateTrackerRoot
import com.prostatetracker.core.designsystem.theme.PtTheme
import com.prostatetracker.core.designsystem.theme.ThemeMode as DesignThemeMode
import com.prostatetracker.core.security.AppProcessLifecycleObserver
import com.prostatetracker.core.security.BiometricCapability
import com.prostatetracker.core.security.BiometricPromptCoordinator
import com.prostatetracker.core.security.KeystoreManager
import com.prostatetracker.core.security.LockState
import com.prostatetracker.core.security.SessionLockManager
import com.prostatetracker.core.security.ThemeMode as SecurityThemeMode
import com.prostatetracker.core.sync.DriveAuthorizationProvider
import com.prostatetracker.core.ui.R as CoreUiR
import dagger.hilt.android.AndroidEntryPoint
import java.security.GeneralSecurityException
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

/**
 * Activity única (Single-Activity Compose) do Prostate Tracker.
 * - Herda de `AppCompatActivity` para suporte completo a `AppCompatDelegate.setApplicationLocales`
 *   (Android 11–12+) e `BiometricPrompt`.
 * - Aplica `FLAG_SECURE` contra capturas de tela e prévia em Recents.
 * - Registra `AppProcessLifecycleObserver` no `ProcessLifecycleOwner` sem duplicação.
 * - Integra `BiometricPromptCoordinator` respeitando a máquina de estados anti-loop de `SessionLockManager`.
 */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    @Inject
    lateinit var sessionLockManager: SessionLockManager

    @Inject
    lateinit var biometricPromptCoordinator: BiometricPromptCoordinator

    @Inject
    lateinit var keystoreManager: KeystoreManager

    private val mainViewModel: MainViewModel by viewModels()

    private val oauthResolutionInFlight = AtomicBoolean(false)
    private var oauthResolutionDepth: Int = 0

    private val googleAuthLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { activityResult ->
        val hasData = activityResult.data != null
        Log.i(
            TAG_SYNC_AUTH,
            "step=5_activity_result resultCode=${activityResult.resultCode} hasData=$hasData depth=$oauthResolutionDepth",
        )
        oauthResolutionInFlight.set(false)

        if (activityResult.resultCode == RESULT_OK) {
            runCatching {
                Identity.getAuthorizationClient(this)
                    .getAuthorizationResultFromIntent(activityResult.data)
            }.onSuccess { authResult ->
                val hasToken = !authResult.accessToken.isNullOrBlank()
                val hasNextResolution = authResult.hasResolution() && authResult.pendingIntent != null
                Log.i(
                    TAG_SYNC_AUTH,
                    "step=6_auth_result_parsed hasToken=$hasToken hasNextResolution=$hasNextResolution hasEmail=${!authResult.toGoogleSignInAccount()?.email.isNullOrBlank()}",
                )
                when {
                    hasToken -> {
                        oauthResolutionDepth = 0
                        mainViewModel.onGoogleAccountAuthorized(
                            accountLabel = authResult.toGoogleSignInAccount()?.email,
                            accessToken = authResult.accessToken,
                        )
                    }
                    hasNextResolution && oauthResolutionDepth < MAX_OAUTH_RESOLUTIONS -> {
                        launchResolutionPendingIntent(authResult.pendingIntent!!)
                    }
                    hasNextResolution -> {
                        oauthResolutionDepth = 0
                        mainViewModel.onGoogleAuthorizationFailed(
                            getString(R.string.sync_oauth_resolution_required),
                        )
                    }
                    else -> {
                        oauthResolutionDepth = 0
                        mainViewModel.onGoogleAuthorizationFailed(
                            getString(R.string.sync_auth_error_no_token),
                        )
                    }
                }
            }.onFailure { error ->
                oauthResolutionDepth = 0
                val code = (error as? ApiException)?.statusCode
                Log.w(TAG_SYNC_AUTH, "step=6_auth_result_exception apiCode=$code type=${error.javaClass.simpleName}")
                mainViewModel.onGoogleAuthorizationFailed(formatGoogleAuthError(error))
            }
            return@registerForActivityResult
        }

        // Google Play Services pode devolver RESULT_CANCELED contendo um ApiException real em data
        // (ex.: DEVELOPER_ERROR / SIGN_IN_REQUIRED / NETWORK_ERROR). Inspecionar data antes de assumir cancelamento.
        oauthResolutionDepth = 0
        if (activityResult.data != null) {
            val extractedError = runCatching {
                Identity.getAuthorizationClient(this)
                    .getAuthorizationResultFromIntent(activityResult.data)
            }.exceptionOrNull()
            if (extractedError is ApiException && extractedError.statusCode != CommonStatusCodes.CANCELED) {
                Log.w(
                    TAG_SYNC_AUTH,
                    "step=5_non_ok_extracted_api_error resultCode=${activityResult.resultCode} apiCode=${extractedError.statusCode}",
                )
                mainViewModel.onGoogleAuthorizationFailed(formatGoogleAuthError(extractedError))
                return@registerForActivityResult
            }
        }

        if (activityResult.resultCode == RESULT_CANCELED) {
            Log.i(TAG_SYNC_AUTH, "step=5_user_cancelled")
            mainViewModel.onGoogleAuthorizationCancelled()
        } else {
            Log.w(TAG_SYNC_AUTH, "step=5_unexpected_result_code resultCode=${activityResult.resultCode}")
            mainViewModel.onGoogleAuthorizationFailed(
                getString(R.string.sync_auth_error_generic, "resultCode=${activityResult.resultCode}"),
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Proteção contra screenshots e thumbnails no switcher de apps (Recents)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE,
        )

        enableEdgeToEdge()

        // Registra o observador de processo uma única vez para timeout monotônico de background
        if (processObserverRegistered.compareAndSet(false, true)) {
            ProcessLifecycleOwner.get().lifecycle.addObserver(
                AppProcessLifecycleObserver(sessionLockManager),
            )
        }

        handleDeepLinkIntent(intent)

        setContent {
            val uiState by mainViewModel.uiState.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val isDarkTheme = when (uiState.preferences.themeMode) {
                SecurityThemeMode.LIGHT -> false
                SecurityThemeMode.DARK -> true
                SecurityThemeMode.SYSTEM -> systemDark
            }

            SideEffect {
                val barStyle = if (isDarkTheme) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle,
                )

                val recentsPrimaryColor = if (isDarkTheme) {
                    0xFF141822.toInt()
                } else {
                    0xFFF5F6FA.toInt()
                }
                val taskDescription = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ActivityManager.TaskDescription.Builder()
                        .setPrimaryColor(recentsPrimaryColor)
                        .build()
                } else {
                    @Suppress("DEPRECATION")
                    ActivityManager.TaskDescription(null, 0, recentsPrimaryColor)
                }
                setTaskDescription(taskDescription)
            }

            // Auto-disparo seguro do BiometricPrompt (sem loops: respeita autoPromptConsumed)
            LaunchedEffect(
                uiState.preferencesLoaded,
                uiState.preferences.biometricEnabled,
                uiState.lockSnapshot.state,
                uiState.lockSnapshot.autoPromptConsumed,
            ) {
                if (uiState.preferencesLoaded &&
                    uiState.preferences.biometricEnabled &&
                    uiState.lockSnapshot.state == LockState.LOCKED &&
                    !uiState.lockSnapshot.autoPromptConsumed
                ) {
                    launchBiometricPrompt(isUserInitiated = false)
                }
            }

            // Auto-disparo da resolução OAuth quando GIS exige seleção de conta ou reconfirmação
            LaunchedEffect(uiState.pendingGoogleAuthResolution) {
                val pendingIntent = uiState.pendingGoogleAuthResolution ?: return@LaunchedEffect
                mainViewModel.consumePendingGoogleAuthResolution()
                oauthResolutionDepth = 0
                launchResolutionPendingIntent(pendingIntent)
            }

            PtTheme(themeMode = uiState.preferences.themeMode.toDesignThemeMode()) {
                ProstateTrackerRoot(
                    uiState = uiState,
                    viewModel = mainViewModel,
                    onRequestBiometricAuth = { launchBiometricPrompt(isUserInitiated = true) },
                    onConnectGoogleAccount = { launchGoogleDriveAuthorization() },
                    onApplyLanguageTag = { tag ->
                        AppCompatDelegate.setApplicationLocales(
                            LocaleListCompat.forLanguageTags(tag),
                        )
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLinkIntent(intent)
    }

    private fun handleDeepLinkIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(AgendaNotificationContentPolicy.EXTRA_OPEN_AGENDA, false) == true) {
            intent.removeExtra(AgendaNotificationContentPolicy.EXTRA_OPEN_AGENDA)
            mainViewModel.requestOpenAgendaFromNotification()
        }
    }

    private fun launchResolutionPendingIntent(pendingIntent: android.app.PendingIntent) {
        if (!oauthResolutionInFlight.compareAndSet(false, true)) {
            Log.i(TAG_SYNC_AUTH, "step=4_launch_skipped_already_in_flight")
            return
        }
        oauthResolutionDepth += 1
        Log.i(TAG_SYNC_AUTH, "step=4_launch_resolution depth=$oauthResolutionDepth")
        runCatching {
            googleAuthLauncher.launch(
                IntentSenderRequest.Builder(pendingIntent.intentSender).build(),
            )
        }.onFailure { launchErr ->
            oauthResolutionInFlight.set(false)
            oauthResolutionDepth = 0
            Log.w(TAG_SYNC_AUTH, "step=4_launch_failed type=${launchErr.javaClass.simpleName}")
            mainViewModel.onGoogleAuthorizationFailed(formatGoogleAuthError(launchErr))
        }
    }

    private fun launchGoogleDriveAuthorization() {
        if (oauthResolutionInFlight.get()) {
            Log.i(TAG_SYNC_AUTH, "step=1_connect_skipped_in_flight")
            return
        }
        Log.i(TAG_SYNC_AUTH, "step=1_connect_requested")
        mainViewModel.prepareConnectGoogleAccount()
        runCatching {
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(DriveAuthorizationProvider.DRIVE_APPDATA_SCOPE)))
                .build()

            Identity.getAuthorizationClient(this)
                .authorize(request)
                .addOnSuccessListener { result ->
                    val pendingIntent = result.pendingIntent
                    Log.i(
                        TAG_SYNC_AUTH,
                        "step=2_authorize_success hasResolution=${result.hasResolution()} hasToken=${!result.accessToken.isNullOrBlank()}",
                    )
                    when {
                        result.hasResolution() && pendingIntent != null -> {
                            oauthResolutionDepth = 0
                            launchResolutionPendingIntent(pendingIntent)
                        }
                        !result.accessToken.isNullOrBlank() -> {
                            oauthResolutionDepth = 0
                            mainViewModel.onGoogleAccountAuthorized(
                                accountLabel = result.toGoogleSignInAccount()?.email,
                                accessToken = result.accessToken,
                            )
                        }
                        else -> {
                            oauthResolutionDepth = 0
                            mainViewModel.onGoogleAuthorizationFailed(
                                getString(R.string.sync_auth_error_no_token),
                            )
                        }
                    }
                }
                .addOnFailureListener { error ->
                    oauthResolutionDepth = 0
                    val code = (error as? ApiException)?.statusCode
                    Log.w(TAG_SYNC_AUTH, "step=2_authorize_failure apiCode=$code type=${error.javaClass.simpleName}")
                    mainViewModel.onGoogleAuthorizationFailed(formatGoogleAuthError(error))
                }
        }.onFailure { error ->
            oauthResolutionDepth = 0
            Log.w(TAG_SYNC_AUTH, "step=2_authorize_throw type=${error.javaClass.simpleName}")
            mainViewModel.onGoogleAuthorizationFailed(formatGoogleAuthError(error))
        }
    }

    private fun formatGoogleAuthError(error: Throwable): String {
        if (error is ApiException) {
            return when (error.statusCode) {
                CommonStatusCodes.DEVELOPER_ERROR -> getString(R.string.sync_auth_error_developer)
                CommonStatusCodes.SIGN_IN_REQUIRED -> getString(R.string.sync_auth_error_sign_in_required)
                CommonStatusCodes.NETWORK_ERROR -> getString(R.string.sync_auth_error_network)
                else -> {
                    val statusText = CommonStatusCodes.getStatusCodeString(error.statusCode)
                    val extraMsg = error.status.statusMessage
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() && !it.equals(statusText, ignoreCase = true) && !it.contains("@") }
                    val detail = if (extraMsg != null) {
                        "$statusText (${error.statusCode}): $extraMsg"
                    } else {
                        "$statusText (${error.statusCode})"
                    }
                    getString(R.string.sync_auth_error_generic, detail)
                }
            }
        }
        val detail = error.localizedMessage?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
        return getString(R.string.sync_auth_error_generic, detail)
    }

    private fun launchBiometricPrompt(isUserInitiated: Boolean) {
        val capability = biometricPromptCoordinator.checkCapability(this)
        if (capability != BiometricCapability.AVAILABLE) {
            // A2-04: Nunca desbloquear silenciosamente quando biometria/PIN estiver indisponível ou não cadastrado.
            val errorCode = when (capability) {
                BiometricCapability.NONE_ENROLLED -> BiometricPrompt.ERROR_NO_BIOMETRICS
                BiometricCapability.NO_HARDWARE -> BiometricPrompt.ERROR_HW_NOT_PRESENT
                BiometricCapability.UNAVAILABLE -> BiometricPrompt.ERROR_HW_UNAVAILABLE
                BiometricCapability.AVAILABLE -> BiometricPrompt.ERROR_HW_UNAVAILABLE
            }
            if (sessionLockManager.requestAuthentication(isUserInitiated = isUserInitiated)) {
                sessionLockManager.onAuthError(errorCode)
            }
            return
        }

        if (!sessionLockManager.requestAuthentication(isUserInitiated = isUserInitiated)) {
            return
        }

        // A2-04: Na API 30+ (Android 11+), vincula criptograficamente o BiometricPrompt ao Keystore via CryptoObject.
        // Na API 28–29 (Android 9–10), AndroidX Biometric não suporta CryptoObject com DEVICE_CREDENTIAL.
        val cryptoObject = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val cipher = keystoreManager.createEncryptCipher(
                    alias = KeystoreManager.LOCAL_BIOMETRIC_KEK_ALIAS,
                    requireUserAuthentication = true,
                )
                BiometricPrompt.CryptoObject(cipher)
            } catch (_: KeyPermanentlyInvalidatedException) {
                sessionLockManager.onKeyPermanentlyInvalidated()
                return
            } catch (_: GeneralSecurityException) {
                sessionLockManager.onAuthError(BiometricPrompt.ERROR_HW_UNAVAILABLE)
                return
            }
        } else {
            null
        }

        biometricPromptCoordinator.authenticate(
            activity = this,
            title = getString(CoreUiR.string.screen_t03_biometric_title),
            subtitle = getString(CoreUiR.string.screen_t03_biometric_footer),
            cryptoObject = cryptoObject,
            onSuccess = { sessionLockManager.onAuthSuccess() },
            onCancelled = { sessionLockManager.onAuthCancelled() },
            onError = { errorCode, _ -> sessionLockManager.onAuthError(errorCode) },
        )
    }

    companion object {
        private const val TAG_SYNC_AUTH = "PtSyncAuth"
        private const val MAX_OAUTH_RESOLUTIONS = 2
        private val processObserverRegistered = AtomicBoolean(false)
    }
}

internal fun SecurityThemeMode.toDesignThemeMode(): DesignThemeMode = when (this) {
    SecurityThemeMode.SYSTEM -> DesignThemeMode.SYSTEM
    SecurityThemeMode.LIGHT -> DesignThemeMode.LIGHT
    SecurityThemeMode.DARK -> DesignThemeMode.DARK
}
