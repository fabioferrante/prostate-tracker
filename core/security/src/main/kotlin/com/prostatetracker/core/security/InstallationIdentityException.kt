package com.prostatetracker.core.security

/**
 * Exceção explícita (fail-closed) lançada quando a identidade causal da instalação
 * (`localInstallationDeviceId`) está ausente, vazia ou corrompida após já ter sido inicializada.
 *
 * Garantia G1 (Bloco B.3.2): o aplicativo nunca regenera silenciosamente uma identidade corrompida,
 * bloqueando mutações causais da Agenda e a sincronização até recuperação explícita.
 */
class InstallationIdentityCorruptedException(
    message: String,
    cause: Throwable? = null,
) : IllegalStateException(message, cause)
