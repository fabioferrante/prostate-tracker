package com.prostatetracker.core.security

import android.os.SystemClock
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.TimeUnit

/**
 * Estados da máquina de estados finita de bloqueio de sessão (`seguranca.md` §3.3).
 */
enum class LockState {
    LOCKED,
    AUTHENTICATING,
    UNLOCKED,
    BACKGROUND_GRACE,
    RECOVERY_REQUIRED,
    WIPED,
}

/**
 * Estado observável detalhado para a Tela `T03` e Gates da `MainActivity`.
 */
data class SessionLockSnapshot(
    val state: LockState,
    val autoPromptConsumed: Boolean = false,
    val lastAuthErrorCode: Int? = null,
    val isLockout: Boolean = false,
)

/**
 * Relógio monotônico injetável (imune a alterações de horário/fuso no sistema operacional).
 * Em produção utiliza `SystemClock.elapsedRealtime()`.
 */
fun interface MonotonicClock {
    fun elapsedRealtimeMs(): Long
}

class SystemMonotonicClock : MonotonicClock {
    override fun elapsedRealtimeMs(): Long = SystemClock.elapsedRealtime()
}

/**
 * Controlador determinístico da máquina de estados de bloqueio biométrico/sessão (`TC-071` a `TC-077`):
 * - Guarda contra prompts sobrepostos (`AUTHENTICATING` ignora novas chamadas).
 * - Prevenção de loop infinito após cancelamento, Voltar, Recents ou `ERROR_LOCKOUT` (`autoPromptConsumed`).
 * - Timeout de background calculado exclusivamente via [MonotonicClock] (`elapsedRealtime()`).
 * - Transição segura para `RECOVERY_REQUIRED` diante de `KeyPermanentlyInvalidatedException`.
 */
class SessionLockManager(
    private val clock: MonotonicClock = SystemMonotonicClock(),
    initialBiometricEnabled: Boolean = true,
    initialLockTimeoutSeconds: Int = AppPreferences.DEFAULT_LOCK_TIMEOUT_SECONDS,
    private val onSessionLocked: (() -> Unit)? = null,
) {
    private var biometricEnabled: Boolean = initialBiometricEnabled
    private var lockTimeoutMs: Long = TimeUnit.SECONDS.toMillis(initialLockTimeoutSeconds.toLong().coerceAtLeast(0L))
    private var backgroundedAtElapsedMs: Long? = null

    private val _snapshot = MutableStateFlow(
        SessionLockSnapshot(
            state = if (initialBiometricEnabled) LockState.LOCKED else LockState.UNLOCKED,
            autoPromptConsumed = false,
        ),
    )
    val snapshot: StateFlow<SessionLockSnapshot> = _snapshot.asStateFlow()

    private val _lockState = MutableStateFlow(_snapshot.value.state)
    val lockState: StateFlow<LockState> = _lockState.asStateFlow()

    @Synchronized
    fun updateBiometricEnabled(enabled: Boolean) {
        biometricEnabled = enabled
        if (!enabled && _snapshot.value.state in setOf(LockState.LOCKED, LockState.BACKGROUND_GRACE)) {
            backgroundedAtElapsedMs = null
            transitionTo(LockState.UNLOCKED, autoPromptConsumed = false, lastErrorCode = null, isLockout = false)
        }
    }

    @Synchronized
    fun updateLockTimeoutSeconds(seconds: Int) {
        lockTimeoutMs = TimeUnit.SECONDS.toMillis(seconds.toLong().coerceAtLeast(0L))
    }

    /**
     * Solicita entrada em `AUTHENTICATING`.
     * - Retorna `true` apenas se o prompt deve ser disparado agora.
     * - Retorna `false` se já estiver em `AUTHENTICATING` (rotação/evento duplicado),
     *   se estiver `UNLOCKED`/`RECOVERY_REQUIRED`/`WIPED`, ou se for chamada automática
     *   com `autoPromptConsumed == true` (prevenção de loop após cancelamento/Recents).
     */
    @Synchronized
    fun requestAuthentication(isUserInitiated: Boolean = false): Boolean {
        val current = _snapshot.value
        if (!biometricEnabled) {
            if (current.state == LockState.LOCKED || current.state == LockState.BACKGROUND_GRACE) {
                transitionTo(LockState.UNLOCKED, autoPromptConsumed = false, lastErrorCode = null, isLockout = false)
            }
            return false
        }
        if (current.state != LockState.LOCKED) {
            return false
        }
        if (!isUserInitiated && current.autoPromptConsumed) {
            return false
        }
        transitionTo(
            newState = LockState.AUTHENTICATING,
            autoPromptConsumed = current.autoPromptConsumed,
            lastErrorCode = null,
            isLockout = false,
        )
        return true
    }

    /**
     * Chamado quando `BiometricPrompt` (ou `DEVICE_CREDENTIAL`) confirma autenticação com sucesso.
     */
    @Synchronized
    fun onAuthSuccess() {
        val current = _snapshot.value
        if (current.state == LockState.AUTHENTICATING || current.state == LockState.LOCKED) {
            backgroundedAtElapsedMs = null
            transitionTo(
                newState = LockState.UNLOCKED,
                autoPromptConsumed = false,
                lastErrorCode = null,
                isLockout = false,
            )
        }
    }

    /**
     * Chamado quando o usuário cancela o prompt (botão cancelar ou voltar).
     * Marca `autoPromptConsumed = true` para impedir loop ao retornar ao `onResume` / Recents.
     */
    @Synchronized
    fun onAuthCancelled() {
        val current = _snapshot.value
        if (current.state == LockState.AUTHENTICATING) {
            transitionTo(
                newState = LockState.LOCKED,
                autoPromptConsumed = true,
                lastErrorCode = ERROR_USER_CANCELED,
                isLockout = false,
            )
        }
    }

    /**
     * Chamado em erro do `BiometricPrompt` (incluindo `ERROR_LOCKOUT` = 7 e `ERROR_LOCKOUT_PERMANENT` = 9).
     * Retorna para `LOCKED` com `autoPromptConsumed = true`, sem loop.
     */
    @Synchronized
    fun onAuthError(errorCode: Int) {
        val current = _snapshot.value
        if (current.state == LockState.AUTHENTICATING) {
            val lockout = errorCode == ERROR_LOCKOUT || errorCode == ERROR_LOCKOUT_PERMANENT
            transitionTo(
                newState = LockState.LOCKED,
                autoPromptConsumed = true,
                lastErrorCode = errorCode,
                isLockout = lockout,
            )
        }
    }

    /**
     * Chamado quando o Android Keystore lança `KeyPermanentlyInvalidatedException` (`TC-077`).
     * Nunca apaga o banco silenciosamente; entra em `RECOVERY_REQUIRED`.
     */
    @Synchronized
    fun onKeyPermanentlyInvalidated() {
        backgroundedAtElapsedMs = null
        transitionTo(
            newState = LockState.RECOVERY_REQUIRED,
            autoPromptConsumed = true,
            lastErrorCode = null,
            isLockout = false,
        )
        onSessionLocked?.invoke()
    }

    /**
     * Conclui recuperação do cofre via Passphrase / Recovery Key saindo de `RECOVERY_REQUIRED`.
     */
    @Synchronized
    fun onRecoverySucceeded() {
        if (_snapshot.value.state == LockState.RECOVERY_REQUIRED) {
            backgroundedAtElapsedMs = null
            transitionTo(
                newState = LockState.UNLOCKED,
                autoPromptConsumed = false,
                lastErrorCode = null,
                isLockout = false,
            )
        }
    }

    /**
     * Bloqueio manual explícito pelo usuário ("Bloquear agora").
     */
    @Synchronized
    fun lockNow() {
        if (_snapshot.value.state == LockState.WIPED) return
        backgroundedAtElapsedMs = null
        transitionTo(
            newState = LockState.LOCKED,
            autoPromptConsumed = true,
            lastErrorCode = null,
            isLockout = false,
        )
        onSessionLocked?.invoke()
    }

    /**
     * Ciclo de vida `ProcessLifecycleOwner.ON_STOP`: registra instante monotônico de saída.
     */
    @Synchronized
    fun onAppBackgrounded() {
        if (!biometricEnabled) return
        val current = _snapshot.value
        if (current.state == LockState.UNLOCKED) {
            backgroundedAtElapsedMs = clock.elapsedRealtimeMs()
            transitionTo(
                newState = LockState.BACKGROUND_GRACE,
                autoPromptConsumed = false,
                lastErrorCode = null,
                isLockout = false,
            )
        }
    }

    /**
     * Ciclo de vida `ProcessLifecycleOwner.ON_START`: avalia timeout usando relógio monotônico.
     * - Se `delta < lockTimeoutMs`: retorna diretamente a `UNLOCKED`.
     * - Se `delta >= lockTimeoutMs`: transita para `LOCKED`, dispara `onSessionLocked` para
     *   fechar o Room e limpar a `DB_DEK`.
     * - Se já estava em `LOCKED` com `autoPromptConsumed = true`, permanece parado sem reabrir prompt.
     */
    @Synchronized
    fun onAppForegrounded() {
        if (!biometricEnabled) return
        val current = _snapshot.value
        if (current.state == LockState.BACKGROUND_GRACE) {
            val bgStart = backgroundedAtElapsedMs
            backgroundedAtElapsedMs = null
            val now = clock.elapsedRealtimeMs()
            val elapsed = if (bgStart != null && now >= bgStart) now - bgStart else Long.MAX_VALUE
            if (lockTimeoutMs > 0L && elapsed < lockTimeoutMs) {
                transitionTo(
                    newState = LockState.UNLOCKED,
                    autoPromptConsumed = false,
                    lastErrorCode = null,
                    isLockout = false,
                )
            } else {
                transitionTo(
                    newState = LockState.LOCKED,
                    autoPromptConsumed = false,
                    lastErrorCode = null,
                    isLockout = false,
                )
                onSessionLocked?.invoke()
            }
        }
    }

    /**
     * Redefinição explícita do cofre pelo usuário após confirmação dupla.
     */
    @Synchronized
    fun wipeAll() {
        backgroundedAtElapsedMs = null
        transitionTo(
            newState = LockState.WIPED,
            autoPromptConsumed = true,
            lastErrorCode = null,
            isLockout = false,
        )
        onSessionLocked?.invoke()
    }

    private fun transitionTo(
        newState: LockState,
        autoPromptConsumed: Boolean,
        lastErrorCode: Int?,
        isLockout: Boolean,
    ) {
        _snapshot.update {
            SessionLockSnapshot(
                state = newState,
                autoPromptConsumed = autoPromptConsumed,
                lastAuthErrorCode = lastErrorCode,
                isLockout = isLockout,
            )
        }
        _lockState.value = newState
    }

    companion object {
        const val ERROR_LOCKOUT = 7
        const val ERROR_LOCKOUT_PERMANENT = 9
        const val ERROR_USER_CANCELED = 10
        const val ERROR_NEGATIVE_BUTTON = 13
    }
}

/**
 * Conecta `ProcessLifecycleOwner` ao [SessionLockManager].
 */
class AppProcessLifecycleObserver(
    private val sessionLockManager: SessionLockManager,
) : DefaultLifecycleObserver {

    override fun onStart(owner: LifecycleOwner) {
        sessionLockManager.onAppForegrounded()
    }

    override fun onStop(owner: LifecycleOwner) {
        sessionLockManager.onAppBackgrounded()
    }
}
