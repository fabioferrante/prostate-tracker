package com.prostatetracker.app.export

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.prostatetracker.app.R
import com.prostatetracker.core.model.ClinicalInterpretationSnapshot
import com.prostatetracker.core.model.EngineStatus
import com.prostatetracker.core.model.MetricStatus
import com.prostatetracker.core.model.PatientProfile
import com.prostatetracker.core.model.PsaExam
import com.prostatetracker.core.model.PsaUnit
import com.prostatetracker.core.model.personal.PersonalAttentionEvaluation
import com.prostatetracker.core.ui.LocaleFormatters
import com.prostatetracker.core.ui.PtDateStyle
import java.io.File
import java.io.FileOutputStream
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class PdfExamRow(
    val dateLabel: String,
    val psaTotalLabel: String,
    val psaFreeLabel: String,
    val laboratoryLabel: String,
    val calibrationLabel: String,
    val interferencesLabel: String,
)

data class PdfReportDocumentContent(
    val title: String,
    val generatedAtLabel: String,
    val modeLabel: String,
    val patientSummaryLines: List<String>,
    val examRows: List<PdfExamRow>,
    val calculatedIndicatorLines: List<String>,
    val personalAttentionHeader: String? = null,
    val personalAttentionLines: List<String> = emptyList(),
    val guidelineAppliedLine: String,
    val limitationsDisclaimer: String,
)

/**
 * Construtor puro (JVM-testável) do conteúdo estruturado do relatório PDF vetorial.
 * Separa rigorosamente Camada 1 (Observado) e Camada 2 (Calculado) e respeita o modo
 * documental neutro (`storeNeutral` ou `ONCOLOGY_BLOCKED`).
 */
object PdfReportContentBuilder {

    fun build(
        profile: PatientProfile?,
        exams: List<PsaExam>,
        snapshot: ClinicalInterpretationSnapshot?,
        isClinicalInterpretationEnabled: Boolean,
        ruleCatalogVersion: String,
        locale: Locale,
        generatedAt: Instant = Instant.now(),
        personalAttentionEvaluation: PersonalAttentionEvaluation? = null,
    ): PdfReportDocumentContent {
        val isPt = locale.language.equals("pt", ignoreCase = true)
        val isOncologyBlocked = profile?.hasAnyOncologyTrigger == true ||
            snapshot?.engineStatus == EngineStatus.ONCOLOGY_BLOCKED

        val title = if (isPt) {
            "Prostate Tracker — Relatório Longitudinal de PSA"
        } else {
            "Prostate Tracker — Longitudinal PSA Report"
        }

        val generatedFormatter = DateTimeFormatter.ofPattern(
            if (isPt) "dd/MM/yyyy HH:mm" else "yyyy-MM-dd HH:mm",
            locale,
        ).withZone(ZoneId.systemDefault())
        val generatedAtLabel = if (isPt) {
            "Gerado em: ${generatedFormatter.format(generatedAt)}"
        } else {
            "Generated at: ${generatedFormatter.format(generatedAt)}"
        }

        val modeLabel = when {
            isOncologyBlocked -> if (isPt) {
                "Modo: Documental Neutro (Bloqueio Oncológico Ativo — RULE-GATE-001)"
            } else {
                "Mode: Neutral Documentary (Oncology Gate Active — RULE-GATE-001)"
            }
            !isClinicalInterpretationEnabled -> if (isPt) {
                "Modo: Documental Neutro (Variante Store Neutral)"
            } else {
                "Mode: Neutral Documentary (Store Neutral Flavor)"
            }
            else -> if (isPt) {
                "Modo: Acompanhamento Preventivo (Uso Pessoal)"
            } else {
                "Mode: Preventive Tracking (Personal Use)"
            }
        }

        val patientSummaryLines = buildList {
            if (profile == null) {
                add(if (isPt) "Perfil clínico não cadastrado." else "Clinical profile not configured.")
            } else {
                val age = Period.between(profile.birthDate, LocalDate.now()).years.coerceAtLeast(0)
                add(
                    if (isPt) {
                        "Idade atual: $age anos (Nascimento: ${LocaleFormatters.formatDate(profile.birthDate, locale, PtDateStyle.SHORT_NUMERIC)})"
                    } else {
                        "Current age: $age years (DOB: ${LocaleFormatters.formatDate(profile.birthDate, locale, PtDateStyle.SHORT_NUMERIC)})"
                    },
                )
                add(
                    if (isPt) {
                        "Estrato de risco declarado: ${profile.riskTier.name} | Uso de 5-ARI: ${formatNullableBool(profile.uses5AriStatus, isPt)}"
                    } else {
                        "Declared risk tier: ${profile.riskTier.name} | 5-ARI use: ${formatNullableBool(profile.uses5AriStatus, isPt)}"
                    },
                )
                if (isOncologyBlocked) {
                    add(
                        if (isPt) {
                            "Condição oncológica declarada: Sim (motor preventivo bloqueado; apenas registros observados)."
                        } else {
                            "Oncology history declared: Yes (preventive engine blocked; observed records only)."
                        },
                    )
                }
            }
            add(
                if (isPt) {
                    "Total de exames registrados: ${exams.size}"
                } else {
                    "Total exams recorded: ${exams.size}"
                },
            )
        }

        val chronologicalExams = exams.sortedBy { it.collectionDate }
        val examRows = chronologicalExams.map { exam ->
            val unitLabel = formatUnit(exam.originalUnit)
            val totalLabel = when {
                exam.isUndetectable -> {
                    val limit = exam.detectionLimitNgMl?.let {
                        LocaleFormatters.formatPsaValue(it, locale, 2)
                    } ?: LocaleFormatters.formatPsaValue(BigDecimal("0.01"), locale, 2)
                    "< $limit ng/mL"
                }
                exam.psaTotalOriginal != null -> {
                    "${LocaleFormatters.formatPsaValue(exam.psaTotalOriginal!!, locale, 2)} $unitLabel"
                }
                else -> "—"
            }
            val freeLabel = exam.psaFreeOriginal?.let {
                val fUnit = formatUnit(exam.psaFreeUnit ?: exam.originalUnit)
                "${LocaleFormatters.formatPsaValue(it, locale, 2)} $fUnit"
            } ?: "—"

            PdfExamRow(
                dateLabel = LocaleFormatters.formatDate(exam.collectionDate, locale, PtDateStyle.SHORT_NUMERIC),
                psaTotalLabel = totalLabel,
                psaFreeLabel = freeLabel,
                laboratoryLabel = exam.laboratoryName?.takeIf { it.isNotBlank() } ?: "—",
                calibrationLabel = exam.calibrationStandard.name,
                interferencesLabel = if (exam.interferences.isEmpty()) {
                    if (isPt) "Nenhuma" else "None"
                } else {
                    exam.interferences.joinToString(", ") { it.name }
                },
            )
        }

        val calculatedIndicatorLines = buildList {
            if (!isClinicalInterpretationEnabled || isOncologyBlocked) {
                add(
                    if (isPt) {
                        "Indicadores clínicos interpretativos suprimidos neste modo documental neutro."
                    } else {
                        "Interpretive clinical indicators are suppressed in neutral documentary mode."
                    },
                )
            } else {
                val calc = snapshot?.layer2Calculated
                if (calc == null) {
                    add(if (isPt) "Nenhum indicador calculado disponível." else "No calculated indicators available.")
                } else {
                    if (calc.freeToTotalRatioPct.status == MetricStatus.APPLICABLE && calc.freeToTotalRatioPct.displayValue != null) {
                        val ratio = LocaleFormatters.formatPercent(calc.freeToTotalRatioPct.displayValue!!, locale, 1)
                        add(if (isPt) "Relação PSA Livre/Total (%fPSA): $ratio [Calculado]" else "Free/Total PSA Ratio (%fPSA): $ratio [Calculated]")
                    }
                    if (calc.psav.status == MetricStatus.APPLICABLE && calc.psav.displayValue != null) {
                        val psav = LocaleFormatters.formatPsaValue(calc.psav.displayValue!!, locale, 2)
                        add(
                            if (isPt) {
                                "Velocidade do PSA (PSAV OLS, n=${calc.psavMeasurementCount}): $psav ng/mL/ano [Calculado]"
                            } else {
                                "PSA Velocity (PSAV OLS, n=${calc.psavMeasurementCount}): $psav ng/mL/year [Calculated]"
                            },
                        )
                    }
                    if (calc.psad.status == MetricStatus.APPLICABLE && calc.psad.displayValue != null) {
                        val psad = LocaleFormatters.formatPsaValue(calc.psad.displayValue!!, locale, 2)
                        add(if (isPt) "Densidade do PSA (PSAD): $psad ng/mL/cm³ [Calculado]" else "PSA Density (PSAD): $psad ng/mL/cm³ [Calculated]")
                    }
                    if (calc.fiveAriNadir.status == MetricStatus.APPLICABLE && calc.fiveAriNadir.displayValue != null) {
                        val nadir = LocaleFormatters.formatPsaValue(calc.fiveAriNadir.displayValue!!, locale, 2)
                        add(if (isPt) "Nadir sob 5-ARI: $nadir ng/mL [Calculado]" else "5-ARI Nadir: $nadir ng/mL [Calculated]")
                    }
                    if (isEmpty()) {
                        add(
                            if (isPt) {
                                "Dados longitudinais ou complementares insuficientes para indicadores derivados."
                            } else {
                                "Insufficient longitudinal or complementary data for derived indicators."
                            },
                        )
                    }
                }
            }
        }

        val guidelineName = (snapshot?.guidelineProfile ?: profile?.guidelineProfile)?.name ?: "BR_CONJUNTAS_2026"
        val guidelineAppliedLine = if (isPt) {
            "Diretriz de referência: $guidelineName | Catálogo de regras: $ruleCatalogVersion"
        } else {
            "Reference guideline: $guidelineName | Rule catalog: $ruleCatalogVersion"
        }

        val limitationsDisclaimer = if (isPt) {
            "AVISO DE LIMITAÇÕES CLÍNICAS: Este documento tem caráter estritamente informativo e de apoio à organização pessoal de exames. Não constitui diagnóstico médico, estratificação definitiva de risco oncológico ou prescrição terapêutica. Leve sempre os laudos laboratoriais originais ao seu médico."
        } else {
            "CLINICAL LIMITATIONS NOTICE: This document is strictly informational for personal exam organization. It does not constitute medical diagnosis, definitive cancer risk stratification, or treatment prescription. Always present original laboratory reports to your physician."
        }

        val latestPersonalMatch = personalAttentionEvaluation
            ?.takeIf { it.isActive }
            ?.latestMatch

        val personalAttentionHeader = if (latestPersonalMatch != null) {
            if (isPt) {
                "Indicador pessoal — critério configurado pelo usuário"
            } else {
                "Personal indicator — user-configured criterion"
            }
        } else {
            null
        }

        val personalAttentionLines = if (latestPersonalMatch != null) {
            val deltaStr = LocaleFormatters.formatSignedPsaDelta(latestPersonalMatch.deltaNgMl, locale, 2)
            val thresholdStr = LocaleFormatters.formatPsaValue(latestPersonalMatch.configuredThresholdNgMl, locale, 2)
            val prevDateStr = LocaleFormatters.formatDate(latestPersonalMatch.previousExamDate, locale, PtDateStyle.SHORT_NUMERIC)
            val examDateStr = LocaleFormatters.formatDate(latestPersonalMatch.examDate, locale, PtDateStyle.SHORT_NUMERIC)
            if (isPt) {
                listOf(
                    "Indicador pessoal (${personalAttentionEvaluation.indicatorId}) — critério configurado pelo usuário, independente das diretrizes oficiais.",
                    "Elevação absoluta observada de $deltaStr ng/mL entre $prevDateStr e $examDateStr (limite pessoal configurado: $thresholdStr ng/mL).",
                    "Este marcador pessoal não constitui diagnóstico nem substitui avaliação médica; discuta a variação com seu urologista.",
                )
            } else {
                listOf(
                    "Personal indicator (${personalAttentionEvaluation.indicatorId}) — user-configured criterion, independent of official clinical guidelines.",
                    "Observed absolute increase of $deltaStr ng/mL between $prevDateStr and $examDateStr (configured personal threshold: $thresholdStr ng/mL).",
                    "This personal marker is non-diagnostic and does not replace medical evaluation; discuss the change with your urologist.",
                )
            }
        } else {
            emptyList()
        }

        return PdfReportDocumentContent(
            title = title,
            generatedAtLabel = generatedAtLabel,
            modeLabel = modeLabel,
            patientSummaryLines = patientSummaryLines,
            examRows = examRows,
            calculatedIndicatorLines = calculatedIndicatorLines,
            personalAttentionHeader = personalAttentionHeader,
            personalAttentionLines = personalAttentionLines,
            guidelineAppliedLine = guidelineAppliedLine,
            limitationsDisclaimer = limitationsDisclaimer,
        )
    }

    private fun formatNullableBool(value: Boolean?, isPt: Boolean): String = when (value) {
        true -> if (isPt) "Sim" else "Yes"
        false -> if (isPt) "Não" else "No"
        null -> if (isPt) "Não informado" else "Not reported"
    }

    private fun formatUnit(unit: PsaUnit): String = when (unit) {
        PsaUnit.NG_ML -> "ng/mL"
        PsaUnit.UG_L -> "µg/L"
        PsaUnit.NG_DL -> "ng/dL"
        PsaUnit.PG_ML -> "pg/mL"
    }
}

/**
 * Gerador offline de PDF vetorial usando `android.graphics.pdf.PdfDocument`.
 * Grava exclusivamente em `cacheDir/exports/` e limpa exportações antigas.
 */
object PdfReportGenerator {

    private const val PAGE_WIDTH = 595 // A4 em pontos (72 dpi)
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 40f
    private const val EXPORTS_DIR_NAME = "exports"
    private const val MAX_RETAINED_EXPORTS = 5

    fun generateVectorPdf(
        context: Context,
        content: PdfReportDocumentContent,
    ): File {
        val exportsDir = File(context.cacheDir, EXPORTS_DIR_NAME).apply { mkdirs() }
        cleanupOldExports(exportsDir)

        val fileName = "prostate_tracker_report_${System.currentTimeMillis()}.pdf"
        val outputFile = File(exportsDir, fileName)

        val pdfDocument = PdfDocument()
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(16, 17, 21)
            textSize = 16f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(91, 63, 168) // Primary
            textSize = 12f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(34, 36, 44)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(82, 81, 94)
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(213, 212, 220)
            strokeWidth = 1f
        }

        var pageNumber = 1
        var page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
        var canvas = page.canvas
        var y = MARGIN

        fun ensureSpace(neededHeight: Float) {
            if (y + neededHeight > PAGE_HEIGHT - MARGIN) {
                pdfDocument.finishPage(page)
                pageNumber += 1
                page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                canvas = page.canvas
                y = MARGIN
            }
        }

        fun drawWrappedText(text: String, paint: Paint, maxWidth: Float, lineHeight: Float) {
            val words = text.split(" ")
            val line = StringBuilder()
            for (word in words) {
                val candidate = if (line.isEmpty()) word else "$line $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    line.clear()
                    line.append(candidate)
                } else {
                    ensureSpace(lineHeight)
                    canvas.drawText(line.toString(), MARGIN, y, paint)
                    y += lineHeight
                    line.clear()
                    line.append(word)
                }
            }
            if (line.isNotEmpty()) {
                ensureSpace(lineHeight)
                canvas.drawText(line.toString(), MARGIN, y, paint)
                y += lineHeight
            }
        }

        val maxWidth = PAGE_WIDTH - MARGIN * 2

        // Cabeçalho
        canvas.drawText(content.title, MARGIN, y, titlePaint)
        y += 18f
        canvas.drawText(content.generatedAtLabel, MARGIN, y, mutedPaint)
        y += 14f
        drawWrappedText(content.modeLabel, mutedPaint, maxWidth, 13f)
        y += 6f
        canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, dividerPaint)
        y += 18f

        // Seção 1: Resumo do Paciente
        canvas.drawText(context.getString(R.string.pdf_section_patient_summary), MARGIN, y, sectionPaint)
        y += 16f
        content.patientSummaryLines.forEach { line ->
            drawWrappedText("• $line", bodyPaint, maxWidth, 14f)
        }
        y += 12f

        // Seção 2: Tabela Cronológica de Exames Observados (Camada 1)
        ensureSpace(40f)
        canvas.drawText(context.getString(R.string.pdf_section_observed_exams), MARGIN, y, sectionPaint)
        y += 16f
        canvas.drawText(context.getString(R.string.pdf_col_date), MARGIN, y, mutedPaint)
        canvas.drawText(context.getString(R.string.pdf_col_psa_total), MARGIN + 75f, y, mutedPaint)
        canvas.drawText(context.getString(R.string.pdf_col_psa_free), MARGIN + 165f, y, mutedPaint)
        canvas.drawText(context.getString(R.string.pdf_col_laboratory), MARGIN + 245f, y, mutedPaint)
        canvas.drawText(context.getString(R.string.pdf_col_calibration_interferences), MARGIN + 365f, y, mutedPaint)
        y += 6f
        canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, dividerPaint)
        y += 14f

        if (content.examRows.isEmpty()) {
            drawWrappedText(context.getString(R.string.pdf_empty_exams), bodyPaint, maxWidth, 14f)
        } else {
            content.examRows.forEach { row ->
                ensureSpace(22f)
                canvas.drawText(row.dateLabel.take(12), MARGIN, y, bodyPaint)
                canvas.drawText(row.psaTotalLabel.take(16), MARGIN + 75f, y, bodyPaint)
                canvas.drawText(row.psaFreeLabel.take(14), MARGIN + 165f, y, bodyPaint)
                canvas.drawText(row.laboratoryLabel.take(20), MARGIN + 245f, y, bodyPaint)
                val meta = "${row.calibrationLabel} | ${row.interferencesLabel}".take(28)
                canvas.drawText(meta, MARGIN + 365f, y, bodyPaint)
                y += 16f
            }
        }
        y += 12f

        // Seção 3: Indicadores Calculados (Camada 2)
        ensureSpace(36f)
        canvas.drawText(context.getString(R.string.pdf_section_calculated_indicators), MARGIN, y, sectionPaint)
        y += 16f
        content.calculatedIndicatorLines.forEach { line ->
            drawWrappedText("• $line", bodyPaint, maxWidth, 14f)
        }
        y += 12f

        // Bloco opcional: Indicador pessoal (USER-INDICATOR-001)
        if (!content.personalAttentionHeader.isNullOrBlank() && content.personalAttentionLines.isNotEmpty()) {
            ensureSpace(44f)
            canvas.drawText(content.personalAttentionHeader.uppercase(Locale.getDefault()), MARGIN, y, sectionPaint)
            y += 16f
            content.personalAttentionLines.forEach { line ->
                drawWrappedText("• $line", bodyPaint, maxWidth, 14f)
            }
            y += 12f
        }

        // Seção 4: Diretriz e Limitações Clínicas
        ensureSpace(64f)
        canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, dividerPaint)
        y += 16f
        drawWrappedText(content.guidelineAppliedLine, mutedPaint, maxWidth, 13f)
        y += 6f
        drawWrappedText(content.limitationsDisclaimer, mutedPaint, maxWidth, 13f)

        pdfDocument.finishPage(page)

        FileOutputStream(outputFile).use { fos ->
            pdfDocument.writeTo(fos)
        }
        pdfDocument.close()

        return outputFile
    }

    fun createShareIntent(context: Context, pdfFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile,
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, context.getString(R.string.app_pdf_share_chooser))
    }

    fun cleanupOldExports(exportsDir: File, maxRetained: Int = MAX_RETAINED_EXPORTS) {
        val files = exportsDir.listFiles()?.filter { it.isFile && it.name.endsWith(".pdf") }
            ?.sortedByDescending { it.lastModified() }
            ?: return
        files.drop(maxRetained).forEach { runCatching { it.delete() } }
    }
}
