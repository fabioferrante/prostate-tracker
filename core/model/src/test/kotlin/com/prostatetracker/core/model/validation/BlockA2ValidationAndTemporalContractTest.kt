package com.prostatetracker.core.model.validation

import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.RuleMessageKey
import com.prostatetracker.core.model.TemporalAnchorType
import com.prostatetracker.core.model.TemporalBlockReason
import com.prostatetracker.core.model.TemporalFollowUpGuidance
import com.prostatetracker.core.model.TemporalGuidanceKind
import com.prostatetracker.core.model.TemporalPriority
import com.prostatetracker.core.model.TemporalUnit
import com.prostatetracker.core.model.TemporalWindowSpec
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

class BlockA2ValidationAndTemporalContractTest {

    @Test
    fun resolvedDateValidationAcceptsNullAndValidRejectsFutureAndBeforeEvent() {
        val today = LocalDate.of(2026, 12, 9)
        val eventDate = LocalDate.of(2026, 11, 10)

        assertTrue(DomainInputValidator.validateInterferenceResolutionDate(eventDate, null, today) is ValidationResult.Valid)
        assertTrue(DomainInputValidator.validateInterferenceResolutionDate(eventDate, LocalDate.of(2026, 11, 20), today) is ValidationResult.Valid)

        val future = DomainInputValidator.validateInterferenceResolutionDate(eventDate, LocalDate.of(2026, 12, 10), today)
        assertEquals(ValidationErrorCode.FUTURE_DATE, (future as ValidationResult.Invalid).code)

        val beforeEvent = DomainInputValidator.validateInterferenceResolutionDate(eventDate, LocalDate.of(2026, 11, 5), today)
        assertEquals(ValidationErrorCode.RESOLVED_BEFORE_EVENT, (beforeEvent as ValidationResult.Invalid).code)
    }

    @Test
    fun temporalContractEnforcesNoFictitiousWindowAndOptInInvariants() {
        assertThrows(IllegalArgumentException::class.java) {
            TemporalWindowSpec(minAmount = null, maxAmount = null, unit = TemporalUnit.WEEKS, anchorType = TemporalAnchorType.NONE)
        }
        assertThrows(IllegalArgumentException::class.java) {
            TemporalWindowSpec(minAmount = 0, maxAmount = 4, unit = TemporalUnit.WEEKS, anchorType = TemporalAnchorType.NONE)
        }
        assertThrows(IllegalArgumentException::class.java) {
            TemporalFollowUpGuidance(
                priority = TemporalPriority.P5_INFORMATIONAL,
                kind = TemporalGuidanceKind.INFORMATIONAL_ONLY,
                window = TemporalWindowSpec(minAmount = 2, maxAmount = 4, unit = TemporalUnit.YEARS, anchorType = TemporalAnchorType.EXAM_COLLECTION_DATE),
                sourceRuleId = "RULE-FREQ-001",
                guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
                guidelineVersion = "2026",
                ruleCatalogVersion = "1.0.0-v1-2026.12",
                referenceIds = listOf("REF-04"),
                justificationKey = RuleMessageKey.FREQ_GUIDELINE_FOLLOWUP_INTERVAL,
                evaluationSnapshotId = "snap-1",
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            TemporalFollowUpGuidance(
                priority = TemporalPriority.P4_PERIODIC_PREVENTIVE,
                kind = TemporalGuidanceKind.CONDITIONAL_WINDOW_SUGGESTION,
                window = TemporalWindowSpec(minAmount = 2, maxAmount = 2, unit = TemporalUnit.YEARS, anchorType = TemporalAnchorType.EXAM_COLLECTION_DATE),
                requiresUserConfirmation = false,
                sourceRuleId = "RULE-FREQ-001",
                guidelineProfile = GuidelineProfile.EAU_2026,
                guidelineVersion = "2026",
                ruleCatalogVersion = "1.0.0-v1-2026.12",
                referenceIds = listOf("REF-08"),
                justificationKey = RuleMessageKey.FREQ_GUIDELINE_FOLLOWUP_INTERVAL,
                evaluationSnapshotId = "snap-1",
            )
        }
        val blocked = TemporalFollowUpGuidance(
            priority = TemporalPriority.P0_BLOCKED,
            kind = TemporalGuidanceKind.BLOCKED,
            window = null,
            allowsManualPhysicianDate = false,
            blockReason = TemporalBlockReason.ONCOLOGY_BLOCKED,
            sourceRuleId = "RULE-GATE-001",
            guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
            guidelineVersion = "2026",
            ruleCatalogVersion = "1.0.0-v1-2026.12",
            referenceIds = listOf("REF-04"),
            justificationKey = RuleMessageKey.GATE_ONCOLOGY_BLOCKED,
            evaluationSnapshotId = "snap-1",
        )
        assertTrue(blocked.isPersonalIndicatorExcluded)
    }
}
