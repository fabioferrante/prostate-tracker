package com.prostatetracker.app.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class StoreNeutralUpdaterIsolationTest {

    @Test
    fun `storeNeutral nao suporta atualizador e permanece em UNSUPPORTED`() {
        val controller = StoreNeutralNoOpAppUpdateController()
        assertFalse(controller.isSupported)
        assertFalse(controller.uiState.value.isSupported)
        assertEquals(AppUpdatePhase.UNSUPPORTED, controller.uiState.value.phase)

        // Chamadas No-Op não alteram estado
        controller.checkForUpdates()
        controller.startDownload()
        controller.cancelDownload()
        controller.clearError()
        assertEquals(AppUpdatePhase.UNSUPPORTED, controller.uiState.value.phase)
    }
}
