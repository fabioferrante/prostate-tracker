package com.prostatetracker.core.sync

/**
 * Interface neutra em `:core:sync` invocada após sincronização ou restauração E2EE bem-sucedida
 * para reconciliar agendamentos locais da Agenda sem criar dependência circular `:core:sync -> :app`
 * (`ALTO-01`, `03-arquitetura-e-integracao.md` §2).
 */
interface PostSyncAgendaReconciler {
    suspend fun onPostSyncReconcile()
}

object NoOpPostSyncAgendaReconciler : PostSyncAgendaReconciler {
    override suspend fun onPostSyncReconcile() = Unit
}
