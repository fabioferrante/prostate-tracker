package com.prostatetracker.app

import android.app.ActivityManager
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.security.keystore.KeyPermanentlyInvalidatedException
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

    private val googleAuthLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { activityResult ->
        when (activityResult.resultCode) {
            RESULT_OK -> {
                runCatching {
                    Identity.getAuthorizationClient(this)
                        .getAuthorizationResultFromIntent(activityResult.data)
                }.onSuccess { authResult ->
                    if (!authResult.accessToken.isNullOrBlank()) {
                        mainViewModel.onGoogleAccountAuthorized(
                            accountLabel = authResult.toGoogleSignInAccount()?.email,
                            accessToken = authResult.accessToken,
                        )
                    } else {
                        mainViewModel.onGoogleAuthorizationFailed(
                            getString(R.string.sync_auth_error_no_token),
                        )
                    }
                }.onFailure { error ->
                    mainViewModel.onGoogleAuthorizationFailed(formatGoogleAuthError(error))
                }
            }
            RESULT_CANCELED -> {
                mainViewModel.onGoogleAuthorizationCancelled()
            }
            else -> {
                mainViewModel.onGoogleAuthorizationFailed(
                    getString(R.string.sync_auth_error_generic, "resultCode=${activityResult.resultCode}"),
                )
            }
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

    private fun launchGoogleDriveAuthorization() {
        runCatching {
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(DriveAuthorizationProvider.DRIVE_APPDATA_SCOPE)))
                .build()

            Identity.getAuthorizationClient(this)
                .authorize(request)
                .addOnSuccessListener { result ->
                    val pendingIntent = result.pendingIntent
                    when {
                        result.hasResolution() && pendingIntent != null -> {
                            runCatching {
                                googleAuthLauncher.launch(
                                    IntentSenderRequest.Builder(pendingIntent.intentSender).build(),
                                )
                            }.onFailure { launchErr ->
                                mainViewModel.onGoogleAuthorizationFailed(formatGoogleAuthError(launchErr))
                            }
                        }
                        !result.accessToken.isNullOrBlank() -> {
                            mainViewModel.onGoogleAccountAuthorized(
                                accountLabel = result.toGoogleSignInAccount()?.email,
                                accessToken = result.accessToken,
                            )
                        }
                        else -> {
                            mainViewModel.onGoogleAuthorizationFailed(
                                getString(R.string.sync_auth_error_no_token),
                            )
                        }
                    }
                }
                .addOnFailureListener { error ->
                    mainViewModel.onGoogleAuthorizationFailed(formatGoogleAuthError(error))
                }
        }.onFailure { error ->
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
                    getString(R.string.sync_auth_error_generic, "$statusText (${error.statusCode})")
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

        // A2-04: Vincula criptograficamente o BiometricPrompt ao Android Keystore via CryptoObject
        val cryptoObject = try {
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
        private val processObserverRegistered = AtomicBoolean(false)
    }
}

internal fun SecurityThemeMode.toDesignThemeMode(): DesignThemeMode = when (this) {
    SecurityThemeMode.SYSTEM -> DesignThemeMode.SYSTEM
    SecurityThemeMode.LIGHT -> DesignThemeMode.LIGHT
    SecurityThemeMode.DARK -> DesignThemeMode.DARK
}
