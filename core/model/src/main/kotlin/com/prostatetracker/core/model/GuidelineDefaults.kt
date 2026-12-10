package com.prostatetracker.core.model

/**
 * Seleção padrão de diretriz por idioma/locale do usuário.
 * - `pt` / `pt-BR` -> `BR_CONJUNTAS_2026`
 * - Demais idiomas / `en` -> `EAU_2026`
 */
object GuidelineDefaults {
    fun defaultForLanguageTag(languageTag: String): GuidelineProfile {
        val normalized = languageTag.trim().lowercase().replace('_', '-')
        return if (normalized == "pt" || normalized.startsWith("pt-")) {
            GuidelineProfile.BR_CONJUNTAS_2026
        } else {
            GuidelineProfile.EAU_2026
        }
    }
}
