package com.prostatetracker.core.guidelines

import com.prostatetracker.core.model.GuidelineDefaults
import com.prostatetracker.core.model.GuidelineProfile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("RuleCatalogProvider & GuidelineDefaults — Integridade do Catálogo v1")
class RuleCatalogTest {

    private val provider = RuleCatalogProvider()

    @Test
    @DisplayName("Catálogo possui exatamente 8 perfis de diretriz suportados")
    fun shouldExposeAllEightGuidelineProfiles() {
        assertEquals(8, provider.profileSpecs.size)
        assertEquals(GuidelineProfile.entries.toSet(), provider.profileSpecs.map { it.profile }.toSet())
        GuidelineProfile.entries.forEach { profile ->
            val spec = provider.getProfileSpec(profile)
            assertEquals(profile, spec.profile)
            assertTrue(spec.referenceIds.isNotEmpty(), "Perfil $profile deve possuir referências")
            spec.referenceIds.forEach { refId ->
                assertEquals(refId, provider.getReference(refId).id)
            }
        }
    }

    @Test
    @DisplayName("Catálogo possui exatamente 33 referências bibliográficas auditáveis (REF-01 a REF-33)")
    fun shouldExposeAllThirtyThreeReferences() {
        assertEquals(33, provider.references.size)
        val expectedIds = (1..33).map { "REF-%02d".format(it) }
        assertEquals(expectedIds, provider.references.map { it.id })
        provider.references.forEach { ref ->
            assertFalse(ref.title.isBlank())
            assertFalse(ref.institutionOrAuthors.isBlank())
            assertFalse(ref.urlOrDoi.isBlank())
        }
    }

    @Test
    @DisplayName("Catálogo possui todas as 29 regras + subcondição RULE-PRE-003B com referências válidas")
    fun shouldExposeAllThirtyRuleEntries() {
        assertEquals(30, provider.rules.size)
        assertEquals("1.0.0-v1-2026.12", provider.catalogVersion)
        provider.rules.forEach { rule ->
            assertTrue(rule.referenceIds.isNotEmpty(), "Regra ${rule.ruleId} sem referências")
            rule.referenceIds.forEach { refId ->
                assertEquals(refId, provider.getReference(refId).id)
            }
        }
    }

    @Test
    @DisplayName("rulesetSha256 é determinístico e possui formato hexadecimal SHA-256 (64 chars)")
    fun shouldComputeDeterministicRulesetSha256() {
        val hash1 = provider.rulesetSha256
        val hash2 = RuleCatalogProvider().rulesetSha256
        assertEquals(64, hash1.length)
        assertTrue(hash1.all { it in '0'..'9' || it in 'a'..'f' })
        assertEquals(hash1, hash2)
    }

    @Test
    @DisplayName("GuidelineDefaults seleciona BR_CONJUNTAS_2026 para pt/pt-BR e EAU_2026 para en/demais")
    fun shouldSelectDefaultGuidelineByLanguageTag() {
        assertEquals(GuidelineProfile.BR_CONJUNTAS_2026, GuidelineDefaults.defaultForLanguageTag("pt"))
        assertEquals(GuidelineProfile.BR_CONJUNTAS_2026, GuidelineDefaults.defaultForLanguageTag("pt-BR"))
        assertEquals(GuidelineProfile.BR_CONJUNTAS_2026, GuidelineDefaults.defaultForLanguageTag("pt_BR"))
        assertEquals(GuidelineProfile.BR_CONJUNTAS_2026, GuidelineDefaults.defaultForLanguageTag("PT-PT"))
        assertEquals(GuidelineProfile.EAU_2026, GuidelineDefaults.defaultForLanguageTag("en"))
        assertEquals(GuidelineProfile.EAU_2026, GuidelineDefaults.defaultForLanguageTag("en-US"))
        assertEquals(GuidelineProfile.EAU_2026, GuidelineDefaults.defaultForLanguageTag("es-ES"))
        assertEquals(GuidelineProfile.EAU_2026, GuidelineDefaults.defaultForLanguageTag(""))
    }
}
