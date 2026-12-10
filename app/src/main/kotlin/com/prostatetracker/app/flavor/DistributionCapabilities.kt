package com.prostatetracker.app.flavor

/**
 * Contrato de isolamento por Build Flavor (`personal` vs `storeNeutral`).
 *
 * - `personal`: `isClinicalInterpretationEnabled = true` (uso estritamente pessoal/familiar,
 *   com painel T11 e motor clínico preventivo ativo quando não bloqueado pelo Gate Oncológico).
 * - `storeNeutral`: `isClinicalInterpretationEnabled = false` (modo estritamente documental
 *   neutro exigido para distribuição pública sem enquadramento SaMD ANVISA).
 */
interface DistributionCapabilities {
    val isClinicalInterpretationEnabled: Boolean
    val flavorLabel: String
}

data class DefaultDistributionCapabilities(
    override val isClinicalInterpretationEnabled: Boolean,
    override val flavorLabel: String,
) : DistributionCapabilities
