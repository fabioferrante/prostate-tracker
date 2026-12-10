package com.prostatetracker.core.security

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Testes unitários da máquina de estados de sessão `SessionLockManager` (`TC-071`–`TC-077`).
 */
class SessionLockManagerTest {

    private class FakeMonotonicClock(var nowMs: Long = 100_000L) : MonotonicClock {
        override fun elapsedRealtimeMs(): Long = nowMs
    }

    @Test
    fun `TC-071 cold start transitions LOCKED to AUTHENTICATING to UNLOCKED`() {
        val clock = FakeMonotonicClock()
        val manager = SessionLockManager(clock = clock, initialBiometricEnabled = true)

        assertEquals(LockState.LOCKED, manager.lockState.value)
        assertTrue(manager.requestAuthentication(isUserInitiated = false))
        assertEquals(LockState.AUTHENTICATING, manager.lockState.value)

        manager.onAuthSuccess()
        assertEquals(LockState.UNLOCKED, manager.lockState.value)
        assertFalse(manager.snapshot.value.autoPromptConsumed)
    }

    @Test
    fun `TC-072 user cancellation prevents automatic re-prompt loop on Recents resume`() {
        val clock = FakeMonotonicClock()
        val manager = SessionLockManager(clock = clock, initialBiometricEnabled = true)

        assertTrue(manager.requestAuthentication(isUserInitiated = false))
        manager.onAuthCancelled()

        assertEquals(LockState.LOCKED, manager.lockState.value)
        assertTrue(manager.snapshot.value.autoPromptConsumed)

        // Simula ida ao Recents e retorno ao foreground: auto-prompt NÃO deve reabrir
        manager.onAppBackgrounded()
        manager.onAppForegrounded()
        assertFalse(manager.requestAuthentication(isUserInitiated = false))
        assertEquals(LockState.LOCKED, manager.lockState.value)

        // Botão manual "Desbloquear" funciona explicitamente
        assertTrue(manager.requestAuthentication(isUserInitiated = true))
        assertEquals(LockState.AUTHENTICATING, manager.lockState.value)
    }

    @Test
    fun `TC-073 screen rotation during AUTHENTICATING ignores duplicate prompt requests`() {
        val clock = FakeMonotonicClock()
        val manager = SessionLockManager(clock = clock, initialBiometricEnabled = true)

        assertTrue(manager.requestAuthentication(isUserInitiated = false))
        assertEquals(LockState.AUTHENTICATING, manager.lockState.value)

        // Chamada duplicada por rotação de tela / recomposição
        assertFalse(manager.requestAuthentication(isUserInitiated = false))
        assertFalse(manager.requestAuthentication(isUserInitiated = true))
        assertEquals(LockState.AUTHENTICATING, manager.lockState.value)
    }

    @Test
    fun `TC-074 background grace uses monotonic clock and locks after timeout`() {
        val clock = FakeMonotonicClock(nowMs = 500_000L)
        var lockCallbackCount = 0
        val manager = SessionLockManager(
            clock = clock,
            initialBiometricEnabled = true,
            initialLockTimeoutSeconds = 60,
            onSessionLocked = { lockCallbackCount++ },
        )

        manager.requestAuthentication(isUserInitiated = false)
        manager.onAuthSuccess()
        assertEquals(LockState.UNLOCKED, manager.lockState.value)

        // Vai para background e volta em 30s (< 60s): permanece UNLOCKED
        manager.onAppBackgrounded()
        assertEquals(LockState.BACKGROUND_GRACE, manager.lockState.value)
        clock.nowMs += 30_000L
        manager.onAppForegrounded()
        assertEquals(LockState.UNLOCKED, manager.lockState.value)
        assertEquals(0, lockCallbackCount)

        // Vai para background e volta após 65s (>= 60s): bloqueia e dispara callback de limpeza DB_DEK
        manager.onAppBackgrounded()
        clock.nowMs += 65_000L
        manager.onAppForegrounded()
        assertEquals(LockState.LOCKED, manager.lockState.value)
        assertEquals(1, lockCallbackCount)

        // Regressão anômala do relógio (now < bgStart) falha de forma segura para LOCKED
        manager.requestAuthentication(isUserInitiated = true)
        manager.onAuthSuccess()
        manager.onAppBackgrounded()
        clock.nowMs -= 10_000L
        manager.onAppForegrounded()
        assertEquals(LockState.LOCKED, manager.lockState.value)
        assertEquals(2, lockCallbackCount)
    }

    @Test
    fun `TC-075 device credential fallback unlocks cleanly from LOCKED`() {
        val manager = SessionLockManager(clock = FakeMonotonicClock(), initialBiometricEnabled = true)

        assertTrue(manager.requestAuthentication(isUserInitiated = true))
        manager.onAuthSuccess()
        assertEquals(LockState.UNLOCKED, manager.lockState.value)
    }

    @Test
    fun `TC-076 ERROR_LOCKOUT returns to LOCKED with lockout flag and no auto-loop`() {
        val manager = SessionLockManager(clock = FakeMonotonicClock(), initialBiometricEnabled = true)

        assertTrue(manager.requestAuthentication(isUserInitiated = false))
        manager.onAuthError(SessionLockManager.ERROR_LOCKOUT)

        val snap = manager.snapshot.value
        assertEquals(LockState.LOCKED, snap.state)
        assertTrue(snap.isLockout)
        assertEquals(SessionLockManager.ERROR_LOCKOUT, snap.lastAuthErrorCode)
        assertTrue(snap.autoPromptConsumed)
        assertFalse(manager.requestAuthentication(isUserInitiated = false))
    }

    @Test
    fun `TC-077 KeyPermanentlyInvalidatedException transitions to RECOVERY_REQUIRED and supports recovery or wipe`() {
        var lockCallbackCount = 0
        val manager = SessionLockManager(
            clock = FakeMonotonicClock(),
            initialBiometricEnabled = true,
            onSessionLocked = { lockCallbackCount++ },
        )

        manager.requestAuthentication(isUserInitiated = false)
        manager.onKeyPermanentlyInvalidated()

        assertEquals(LockState.RECOVERY_REQUIRED, manager.lockState.value)
        assertEquals(1, lockCallbackCount)
        // Não abre prompt biométrico enquanto em RECOVERY_REQUIRED
        assertFalse(manager.requestAuthentication(isUserInitiated = true))

        // Caminho 1: recuperação via Passphrase / Recovery Key
        manager.onRecoverySucceeded()
        assertEquals(LockState.UNLOCKED, manager.lockState.value)

        // Caminho 2: nova invalidação seguida de wipe explícito
        manager.onKeyPermanentlyInvalidated()
        assertEquals(LockState.RECOVERY_REQUIRED, manager.lockState.value)
        manager.wipeAll()
        assertEquals(LockState.WIPED, manager.lockState.value)
    }
}
