package com.jpkm.gaslockin.data

import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class FirebaseAiExtractionService {

    private val model by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                temperature = 0.2f
                responseMimeType = "application/json"
            }
        )
    }

    suspend fun extractUnits(
        courseTitle: String,
        materials: List<MaterialEntity>
    ): List<ExtractedUnitDraft> = withContext(Dispatchers.IO) {
        if (materials.isEmpty()) {
            throw IllegalArgumentException("Please add at least one slide deck or course file first.")
        }

        val prepared = materials.map { DocumentExtractor.prepareMaterial(it) }
        val hasPastPapers = materials.any { it.kind == MaterialKind.PAST_PAPER }

        val promptContent = content {
            text(buildExtractionPrompt(courseTitle, hasPastPapers))
            prepared.forEach { item ->
                val kindLabel = if (item.kind == MaterialKind.SLIDE) "SLIDE DECK" else "PAST PAPER"
                text("\n=== $kindLabel: ${item.displayName} ===")
                when (item) {
                    is PreparedMaterial.BinaryInline -> {
                        inlineData(item.bytes, item.mimeType)
                    }
                    is PreparedMaterial.ExtractedText -> {
                        text(item.text)
                    }
                }
            }
        }

        val response = model.generateContent(promptContent)
        val rawText = response.text
            ?: throw IllegalStateException("Gemini did not return text. Please tap Retry.")
        UnitExtractionParser.parseExtractedUnitsJson(rawText, hasPastPapers)
    }

    private fun buildExtractionPrompt(courseTitle: String, hasPastPapers: Boolean): String {
        val pastPaperRule = if (hasPastPapers) {
            """
            4. Past paper weighting: Past paper(s) ARE attached. For each unit, if a past paper tests that unit and shows marks/points or clear question focus, set "past_paper_weight" to an integer point estimate from those papers and cite the exact question/paper in "weight_basis". If a unit is not clearly weighted in the past papers, set "past_paper_weight": null and "weight_basis": null. NEVER guess or invent weights not backed by the past paper.
            """.trimIndent()
        } else {
            """
            4. Past paper weighting: NO past papers were uploaded. You MUST set "past_paper_weight": null and "weight_basis": null for EVERY unit. Do NOT invent or guess exam weights.
            """.trimIndent()
        }

        return """
            You are an academic syllabus extractor for the university course "$courseTitle".
            Follow the EXAM-profile corpus extraction rules strictly:
            1. Exhaustive inventory: List EVERY examinable concept/topic unit present in the uploaded slide decks and course materials. Do NOT drop minor topics or silently skip units. Ignore purely administrative slides (such as cover pages or attendance announcements).
            2. Language fidelity: Keep the original language and technical terminology of the course materials (for example, keep Indonesian terms and untranslated English technical terms exactly as the slides use them).
            3. Source traceability: Every unit MUST cite its exact source file name and slide/page/section in "source_reference" (e.g., "slides_week2.pdf, slides 5-9").
            $pastPaperRule

            Return ONLY a single valid JSON object with this exact structure and no extra commentary:
            {
              "units": [
                {
                  "code": "U1",
                  "name": "Short clear topic name",
                  "source_reference": "file.pdf, slides 1-6",
                  "past_paper_weight": null,
                  "weight_basis": null
                }
              ]
            }
        """.trimIndent()
    }

    companion object {
        // Firebase AI Logic routes gemini-3.7-flash to gemini-3.8-flash on Gemini Developer API.
        const val MODEL_NAME = "gemini-3.8-flash"
    }
}
