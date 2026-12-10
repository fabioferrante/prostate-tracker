package com.prostatetracker.app.navigation

/**
 * Rotas tipadas oficiais correspondentes ao inventário de 21 telas/estados (`T01`–`T21`),
 * incluindo o módulo Agenda e Lembretes (`T18`–`T21`, Decisão `D-B1` Opção A).
 */
object Routes {
    // Gates (sem Dock)
    const val T01_ONBOARDING = "gate/onboarding"
    const val T02_ONCOLOGY_BLOCKED = "gate/oncology_blocked"
    const val T03_BIOMETRIC_LOCK = "gate/biometric_lock"

    // Destinos Principais (com PtArchitecturalDock — 4 abas: Resumo | Histórico | Agenda | Ajustes)
    const val T04_DASHBOARD = "main/dashboard" // inclui estados T05 (Vazio) e T06 (Skeleton/Erro Sync)
    const val T07_HISTORY = "main/history"
    const val T18_AGENDA = "main/agenda"
    const val T15_SETTINGS = "main/settings"

    // Fluxos de Exame (sem Dock)
    const val T08_EXAM_FORM_PATTERN = "exam/form?examId={examId}"
    const val T09_EXAM_DETAIL_PATTERN = "exam/detail/{examId}"
    const val T10_EXAM_COMPARE_PATTERN = "exam/compare?a={examAId}&b={examBId}"

    // Fluxos da Agenda (sem Dock)
    const val T19_AGENDA_DETAIL_PATTERN = "agenda/detail/{eventId}"
    const val T20_AGENDA_FORM_PATTERN = "agenda/form?mode={mode}"
    const val T21_AGENDA_HISTORY = "agenda/history"

    // Fluxos Clínicos e Exportação (sem Dock)
    const val T11_INTERPRETATION = "clinical/interpretation"
    const val T12_PROFILE_EDIT = "profile/edit"
    const val T13_FACTORS_GUIDE = "clinical/factors"
    const val T14_EXPORT_REPORT = "export/report"
    const val T16_REFERENCES = "clinical/references"
    const val T17_ABOUT_TRANSPARENCY = "about/transparency"

    const val ARG_EXAM_ID = "examId"
    const val ARG_EXAM_A_ID = "examAId"
    const val ARG_EXAM_B_ID = "examBId"
    const val ARG_EVENT_ID = "eventId"
    const val ARG_AGENDA_FORM_MODE = "mode"

    const val AGENDA_MODE_MANUAL = "MANUAL"
    const val AGENDA_MODE_PHYSICIAN = "PHYSICIAN"

    val dockRoutes: Set<String> = setOf(
        T04_DASHBOARD,
        T07_HISTORY,
        T18_AGENDA,
        T15_SETTINGS,
    )

    val allScreenIds: List<String> = listOf(
        "T01", "T02", "T03", "T04", "T05", "T06", "T07", "T08",
        "T09", "T10", "T11", "T12", "T13", "T14", "T15", "T16", "T17",
        "T18", "T19", "T20", "T21",
    )

    fun examForm(examId: String? = null): String =
        if (examId.isNullOrBlank()) "exam/form" else "exam/form?examId=$examId"

    fun examDetail(examId: String): String = "exam/detail/$examId"

    fun examCompare(examAId: String? = null, examBId: String? = null): String {
        val params = buildList {
            if (!examAId.isNullOrBlank()) add("a=$examAId")
            if (!examBId.isNullOrBlank()) add("b=$examBId")
        }
        return if (params.isEmpty()) "exam/compare" else "exam/compare?${params.joinToString("&")}"
    }

    fun agendaDetail(eventId: String): String = "agenda/detail/$eventId"

    fun agendaForm(mode: String = AGENDA_MODE_MANUAL): String = "agenda/form?mode=$mode"
}
