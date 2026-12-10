package com.prostatetracker.core.ui

import com.prostatetracker.core.model.CalibrationStandard
import com.prostatetracker.core.model.FindingSeverity
import com.prostatetracker.core.model.FiveAriDosage
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.ImagingModality
import com.prostatetracker.core.model.InterferenceType
import com.prostatetracker.core.model.MedicationType
import com.prostatetracker.core.model.MissingField
import com.prostatetracker.core.model.OncologyTrigger
import com.prostatetracker.core.model.PsaUnit
import com.prostatetracker.core.model.RuleMessageKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Testes de Internacionalização e Resolução Clínica (`TC-078` a `TC-081`):
 * - `TC-078`: Cobertura 100% exaustiva de `RuleMessageKey.entries` e todos os enums clínicos.
 * - `TC-079`: Paridade completa entre `values/strings.xml` (EN) e `values-pt-rBR/strings.xml` (PT-BR).
 * - `TC-080`: Formatação numérica e temporal PT-BR (`,`) vs EN (`.`) e interpolação de parâmetros.
 * - `TC-081`: `parseLocalizedDecimal` aceitando vírgula, ponto, espaços e rejeitando inválidos.
 */
class ClinicalMessageResolverTest {

    private val ptBr = Locale.forLanguageTag("pt-BR")
    private val enUs = Locale.US

    @Test
    fun `TC-078 all RuleMessageKey entries map to unique valid string resources`() {
        val mapped = RuleMessageKey.entries.associateWith { ClinicalMessageResolver.stringResFor(it) }
        assertEquals(RuleMessageKey.entries.size, mapped.size)
        mapped.values.forEach { resId ->
            assertNotEquals("Resource ID inválido (0)", 0, resId)
        }
        assertEquals(
            "Cada RuleMessageKey deve mapear para um @StringRes distinto",
            RuleMessageKey.entries.size,
            mapped.values.toSet().size,
        )
    }

    @Test
    fun `TC-078 all clinical enums have exhaustive non-zero string resource mappings`() {
        assertEquals(8, GuidelineProfile.entries.map { ClinicalMessageResolver.stringResFor(it) }.toSet().size)
        assertEquals(FindingSeverity.entries.size, FindingSeverity.entries.map { ClinicalMessageResolver.stringResFor(it) }.toSet().size)
        assertEquals(PsaUnit.entries.size, PsaUnit.entries.map { ClinicalMessageResolver.stringResFor(it) }.toSet().size)
        assertEquals(CalibrationStandard.entries.size, CalibrationStandard.entries.map { ClinicalMessageResolver.stringResFor(it) }.toSet().size)
        assertEquals(InterferenceType.entries.size, InterferenceType.entries.map { ClinicalMessageResolver.stringResFor(it) }.toSet().size)
        assertEquals(MedicationType.entries.size, MedicationType.entries.map { ClinicalMessageResolver.stringResFor(it) }.toSet().size)
        assertEquals(FiveAriDosage.entries.size, FiveAriDosage.entries.map { ClinicalMessageResolver.stringResFor(it) }.toSet().size)
        assertEquals(ImagingModality.entries.size, ImagingModality.entries.map { ClinicalMessageResolver.stringResFor(it) }.toSet().size)
        assertEquals(MissingField.entries.size, MissingField.entries.map { ClinicalMessageResolver.stringResFor(it) }.toSet().size)
        assertEquals(OncologyTrigger.entries.size, OncologyTrigger.entries.map { ClinicalMessageResolver.stringResFor(it) }.toSet().size)
    }

    @Test
    fun `TC-079 EN and PT-BR strings xml files contain 100 percent parity and all RuleMessageKey entries`() {
        val enFile = File("src/main/res/values/strings.xml")
        val ptFile = File("src/main/res/values-pt-rBR/strings.xml")
        assertTrue("Arquivo EN não encontrado: ${enFile.absolutePath}", enFile.exists())
        assertTrue("Arquivo PT-BR não encontrado: ${ptFile.absolutePath}", ptFile.exists())

        val enStrings = parseStringNames(enFile)
        val ptStrings = parseStringNames(ptFile)

        assertEquals("Chaves em EN e PT-BR devem ter paridade exata", enStrings.keys, ptStrings.keys)

        RuleMessageKey.entries.forEach { key ->
            val expectedXmlName = ClinicalMessageResolver.resourceNameFor(key)
            assertTrue("Chave ausente em EN: $expectedXmlName", enStrings.containsKey(expectedXmlName))
            assertTrue("Chave ausente em PT-BR: $expectedXmlName", ptStrings.containsKey(expectedXmlName))
            assertTrue("Texto vazio em EN: $expectedXmlName", enStrings[expectedXmlName]!!.isNotBlank())
            assertTrue("Texto vazio em PT-BR: $expectedXmlName", ptStrings[expectedXmlName]!!.isNotBlank())
        }
    }

    @Test
    fun `TC-080 locale formatting differs properly between PT-BR and EN`() {
        val psa = BigDecimal("3.42")
        assertEquals("3,42", LocaleFormatters.formatPsaValue(psa, ptBr))
        assertEquals("3.42", LocaleFormatters.formatPsaValue(psa, enUs))

        assertEquals("+0,26", LocaleFormatters.formatSignedPsaDelta(BigDecimal("0.26"), ptBr))
        assertEquals("+0.26", LocaleFormatters.formatSignedPsaDelta(BigDecimal("0.26"), enUs))
        assertEquals("-0,15", LocaleFormatters.formatSignedPsaDelta(BigDecimal("-0.15"), ptBr))

        assertEquals("21,1%", LocaleFormatters.formatPercent(BigDecimal("21.14"), ptBr))
        assertEquals("21.1%", LocaleFormatters.formatPercent(BigDecimal("21.14"), enUs))

        val date = LocalDate.of(2026, 11, 14)
        assertEquals("14/11/2026", LocaleFormatters.formatDate(date, ptBr, PtDateStyle.SHORT_NUMERIC))
        assertEquals("11/14/2026", LocaleFormatters.formatDate(date, enUs, PtDateStyle.SHORT_NUMERIC))

        val template = "PSA: {psa} ng/mL ({ratio}%)"
        val params = mapOf("psa" to "3.42", "ratio" to "21.1")
        assertEquals(
            "PSA: 3,42 ng/mL (21,1%)",
            ClinicalMessageResolver.interpolateLocalizedParams(template, params, ptBr),
        )
        assertEquals(
            "PSA: 3.42 ng/mL (21.1%)",
            ClinicalMessageResolver.interpolateLocalizedParams(template, params, enUs),
        )
    }

    @Test
    fun `TC-081 parseLocalizedDecimal accepts comma, dot, whitespace and rejects invalid strings`() {
        assertEquals(BigDecimal("3.42"), LocaleFormatters.parseLocalizedDecimal("3,42"))
        assertEquals(BigDecimal("3.42"), LocaleFormatters.parseLocalizedDecimal("3.42"))
        assertEquals(BigDecimal("0.05"), LocaleFormatters.parseLocalizedDecimal("  0,05  "))
        assertEquals(BigDecimal("12"), LocaleFormatters.parseLocalizedDecimal("12"))
        assertEquals(BigDecimal("1234.56"), LocaleFormatters.parseLocalizedDecimal("1.234,56"))
        assertEquals(BigDecimal("1234.56"), LocaleFormatters.parseLocalizedDecimal("1,234.56"))
        assertEquals(BigDecimal("-0.40"), LocaleFormatters.parseLocalizedDecimal("-0,40"))

        assertNotNull(LocaleFormatters.parseLocalizedDecimal("0"))
        assertNull(LocaleFormatters.parseLocalizedDecimal(""))
        assertNull(LocaleFormatters.parseLocalizedDecimal("   "))
        assertNull(LocaleFormatters.parseLocalizedDecimal("abc"))
        assertNull(LocaleFormatters.parseLocalizedDecimal("3,4,2"))
        assertNull(LocaleFormatters.parseLocalizedDecimal("3.4.2"))
        assertNull(LocaleFormatters.parseLocalizedDecimal("3 42"))
        assertNull(LocaleFormatters.parseLocalizedDecimal("NaN"))
        assertNull(LocaleFormatters.parseLocalizedDecimal("1e5"))
    }

    private fun parseStringNames(file: File): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        val map = mutableMapOf<String, String>()
        for (i in 0 until nodes.length) {
            val node = nodes.item(i)
            val name = node.attributes.getNamedItem("name")?.nodeValue ?: continue
            map[name] = node.textContent
        }
        return map
    }
}
