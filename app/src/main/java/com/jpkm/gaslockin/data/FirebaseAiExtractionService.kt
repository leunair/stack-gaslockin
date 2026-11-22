package com.jpkm.gaslockin.data

import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.RequestOptions
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class FirebaseAiExtractionService {

    private val model by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                temperature = 0.2f
                responseMimeType = "application/json"
            },
            requestOptions = RequestOptions(timeoutInMillis = REQUEST_TIMEOUT_MILLIS)
        )
    }

    suspend fun extractUnits(
        courseTitle: String,
        materials: List<MaterialEntity>,
        onProgress: (String) -> Unit = {}
    ): List<ExtractedUnitDraft> = withContext(Dispatchers.IO) {
        if (materials.isEmpty()) {
            throw IllegalArgumentException("Please add at least one slide deck or course file first.")
        }

        val slides = materials.filter { it.kind == MaterialKind.SLIDE }
        val pastPapers = materials.filter { it.kind == MaterialKind.PAST_PAPER }
        val sourceFiles = if (slides.isNotEmpty()) slides else materials
        val runPastPaperPass = slides.isNotEmpty() && pastPapers.isNotEmpty()
        val totalSteps = sourceFiles.size + if (runPastPaperPass) pastPapers.size else 0

        val collected = mutableListOf<ExtractedUnitDraft>()
        sourceFiles.forEachIndexed { idx, material ->
            onProgress("Reading file ${idx + 1} of $totalSteps: ${material.displayName}...")
            val prepared = DocumentExtractor.prepareMaterial(material)
            val promptContent = content {
                text(buildSingleFileExtractionPrompt(courseTitle, material, slides.isEmpty()))
                attachPreparedMaterial(prepared)
            }

            val response = generateWithSingleRetry { model.generateContent(promptContent) }
            val rawText = response.text
                ?: throw IllegalStateException("Gemini returned no text for '${material.displayName}'. Please tap Retry.")
            val fileUnits = UnitExtractionParser.parseExtractedUnitsJson(
                rawText = rawText,
                hasPastPapers = slides.isEmpty()
            )
            collected.addAll(fileUnits)

            val hasMoreSteps = idx < sourceFiles.lastIndex || runPastPaperPass
            if (hasMoreSteps) {
                delay(INTER_REQUEST_DELAY_MILLIS)
            }
        }

        val renumbered = collected.mapIndexed { index, draft ->
            draft.copy(code = "U${index + 1}")
        }.toMutableList()

        if (runPastPaperPass && renumbered.isNotEmpty()) {
            pastPapers.forEachIndexed { pIdx, paper ->
                val stepNum = sourceFiles.size + pIdx + 1
                onProgress("Checking past paper $stepNum of $totalSteps: ${paper.displayName}...")
                val preparedPaper = DocumentExtractor.prepareMaterial(paper)
                val unitListText = renumbered.joinToString("\n") { "${it.code}: ${it.name}" }
                val paperPrompt = content {
                    text(buildPastPaperWeightPrompt(courseTitle, paper.displayName, unitListText))
                    attachPreparedMaterial(preparedPaper)
                }

                val response = generateWithSingleRetry { model.generateContent(paperPrompt) }
                val rawText = response.text.orEmpty()
                val matches = UnitExtractionParser.parsePastPaperWeightsJson(rawText)

                for (match in matches) {
                    val idx = renumbered.indexOfFirst { it.code.equals(match.code, ignoreCase = true) }
                    if (idx >= 0) {
                        val existing = renumbered[idx]
                        val combinedWeight = (existing.pastPaperWeight ?: 0) + match.weight
                        val newBasis = match.basis ?: paper.displayName
                        val combinedBasis = listOfNotNull(existing.weightBasis, newBasis)
                            .distinct()
                            .joinToString("; ")
                            .take(300)
                        renumbered[idx] = existing.copy(
                            pastPaperWeight = combinedWeight,
                            weightBasis = combinedBasis.ifEmpty { null }
                        )
                    }
                }

                if (pIdx < pastPapers.lastIndex) {
                    delay(INTER_REQUEST_DELAY_MILLIS)
                }
            }
        }

        renumbered
    }

    private fun com.google.firebase.ai.type.Content.Builder.attachPreparedMaterial(
        item: PreparedMaterial
    ) {
        val kindLabel = if (item.kind == MaterialKind.SLIDE) "SLIDE DECK" else "PAST PAPER"
        text("\n=== $kindLabel: ${item.displayName} ===")
        when (item) {
            is PreparedMaterial.BinaryInline -> inlineData(item.bytes, item.mimeType)
            is PreparedMaterial.ExtractedText -> text(item.text)
        }
    }

    private suspend fun generateWithSingleRetry(
        block: suspend () -> GenerateContentResponse
    ): GenerateContentResponse {
        try {
            return block()
        } catch (firstError: Exception) {
            val msg = (firstError.localizedMessage ?: firstError.javaClass.simpleName).lowercase()
            val shouldRetry = msg.contains("429") ||
                msg.contains("quota") ||
                msg.contains("rate") ||
                msg.contains("timeout") ||
                msg.contains("allotted time") ||
                msg.contains("high demand") ||
                msg.contains("overloaded") ||
                msg.contains("503") ||
                msg.contains("unavailable")
            if (!shouldRetry) throw firstError
            delay(RETRY_DELAY_MILLIS)
            return block()
        }
    }

    private fun buildSingleFileExtractionPrompt(
        courseTitle: String,
        material: MaterialEntity,
        extractWeightsHere: Boolean
    ): String {
        val weightRule = if (extractWeightsHere) {
            """
            4. Past paper weighting: This file is a past paper. If questions show marks/points for a topic unit, set "past_paper_weight" to that integer point total and cite the question in "weight_basis". Otherwise set both to null. NEVER guess or invent weights.
            """.trimIndent()
        } else {
            """
            4. Past paper weighting: Set "past_paper_weight": null and "weight_basis": null for EVERY unit in this pass (past papers are checked separately).
            """.trimIndent()
        }

        return """
            You are an academic syllabus extractor for the university course "$courseTitle".
            Extract the examinable syllabus units from this single uploaded file: "${material.displayName}".
            Rules:
            1. Exhaustive inventory: List EVERY distinct examinable concept/topic unit in this file. Do NOT drop minor topics. Ignore purely administrative slides (cover pages, attendance rules, course schedules). Keep units concise and cohesive (typically 2 to 8 units per slide deck, depending on content).
            2. Language fidelity: Keep the original language and technical terminology of the slides (for example, keep Indonesian terms and untranslated English technical terms as written).
            3. Source traceability: Cite "${material.displayName}" plus exact slide/page numbers in "source_reference" (e.g., "${material.displayName}, slides 4-11").
            $weightRule

            Return ONLY a single valid JSON object with this exact structure:
            {
              "units": [
                {
                  "code": "U1",
                  "name": "Short clear topic name",
                  "source_reference": "${material.displayName}, slides 1-6",
                  "past_paper_weight": null,
                  "weight_basis": null
                }
              ]
            }
        """.trimIndent()
    }

    private fun buildPastPaperWeightPrompt(
        courseTitle: String,
        paperName: String,
        unitListText: String
    ): String {
        return """
            You are matching a past exam paper ("$paperName") for "$courseTitle" to the extracted syllabus units below.
            Syllabus units:
            $unitListText

            Look ONLY at the attached past paper "$paperName".
            For each syllabus unit code that is clearly tested in this past paper, return an integer "past_paper_weight" based on the paper's stated marks/points (or estimated equal split if points are unstated, citing the question number).
            If a unit is NOT tested in "$paperName", do NOT include it. NEVER invent weights not supported by "$paperName".

            Return ONLY a single valid JSON object:
            {
              "weights": [
                {
                  "code": "U1",
                  "past_paper_weight": 20,
                  "weight_basis": "$paperName, Soal 1 (20 poin)"
                }
              ]
            }
        """.trimIndent()
    }

    companion object {
        // Use Gemini 3.6 Flash for better free-tier availability under high demand.
        const val MODEL_NAME = "gemini-3.6-flash"
        private const val REQUEST_TIMEOUT_MILLIS = 240_000L
        private const val INTER_REQUEST_DELAY_MILLIS = 1_500L
        private const val RETRY_DELAY_MILLIS = 5_000L
    }
}
