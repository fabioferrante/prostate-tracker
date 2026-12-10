package com.prostatetracker.core.guidelines

import com.prostatetracker.core.model.GuidelineProfile
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.LocalDate

/**
 * Provedor imutável e determinístico do catálogo versionado de diretrizes, regras e referências.
 */
class RuleCatalogProvider {
    val catalogVersion: String = RuleCatalogVersion
    val contractVersion: String = EngineContractVersion
    val effectiveDate: LocalDate = RuleCatalogEffectiveDate

    val references: List<GuidelineReference> = GuidelineReferencesData.all
    val rules: List<GuidelineRuleMetadata> = GuidelineRulesData.all
    val profileSpecs: List<GuidelineProfileSpec> = GuidelineProfilesData.all

    private val referencesById: Map<String, GuidelineReference> = references.associateBy { it.id }
    private val rulesById: Map<String, GuidelineRuleMetadata> = rules.associateBy { it.ruleId }
    private val profilesByEnum: Map<GuidelineProfile, GuidelineProfileSpec> = profileSpecs.associateBy { it.profile }

    /**
     * SHA-256 determinístico sobre a serialização canônica do catálogo de regras, perfis e referências.
     */
    val rulesetSha256: String by lazy { computeDeterministicSha256() }

    fun getProfileSpec(profile: GuidelineProfile): GuidelineProfileSpec =
        profilesByEnum[profile] ?: error("Unsupported GuidelineProfile: $profile")

    fun getRule(ruleId: String): GuidelineRuleMetadata =
        rulesById[ruleId] ?: error("Unknown ruleId: $ruleId")

    fun getReference(referenceId: String): GuidelineReference =
        referencesById[referenceId] ?: error("Unknown referenceId: $referenceId")

    private fun computeDeterministicSha256(): String {
        val canonical = buildString {
            append("catalog=").append(catalogVersion).append('\n')
            append("effective=").append(effectiveDate).append('\n')
            profileSpecs.sortedBy { it.profile.name }.forEach { spec ->
                append("profile|")
                    .append(spec.profile.name).append('|')
                    .append(spec.version).append('|')
                    .append(spec.standardStartAge).append('|')
                    .append(spec.highRiskStartAge).append('|')
                    .append(spec.veryHighGeneticStartAge).append('|')
                    .append(spec.individualizeAge).append('|')
                    .append(spec.typicalStopAge).append('|')
                    .append(spec.psaThresholdStandard.toPlainString()).append('|')
                    .append(spec.psaThresholdInclusive).append('|')
                    .append(spec.psaThresholdOver75?.toPlainString().orEmpty()).append('|')
                    .append(spec.confirmRepeatWindowCode).append('|')
                    .append(spec.mpMriRecommendationStrength.name).append('|')
                    .append(spec.drePosition.name).append('|')
                    .append(spec.referenceIds.joinToString(","))
                    .append('\n')
            }
            rules.sortedBy { it.ruleId }.forEach { rule ->
                append("rule|")
                    .append(rule.ruleId).append('|')
                    .append(rule.group).append('|')
                    .append(rule.catalogVersion).append('|')
                    .append(rule.defaultMessageKey.key).append('|')
                    .append(rule.referenceIds.joinToString(","))
                    .append('\n')
            }
            references.sortedBy { it.id }.forEach { ref ->
                append("ref|")
                    .append(ref.id).append('|')
                    .append(ref.evidenceLevel).append('|')
                    .append(ref.yearOrVersion).append('|')
                    .append(ref.urlOrDoi)
                    .append('\n')
            }
        }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
