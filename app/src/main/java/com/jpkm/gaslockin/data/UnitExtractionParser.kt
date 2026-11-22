package com.jpkm.gaslockin.data

import org.json.JSONArray
import org.json.JSONObject

data class ExtractedUnitDraft(
    val code: String,
    val name: String,
    val sourceReference: String,
    val pastPaperWeight: Int?,
    val weightBasis: String?
)

data class PastPaperWeightMatch(
    val code: String,
    val weight: Int,
    val basis: String?
)

object UnitExtractionParser {

    fun parseExtractedUnitsJson(
        rawText: String,
        hasPastPapers: Boolean
    ): List<ExtractedUnitDraft> {
        val cleaned = stripMarkdownFences(rawText)
        if (cleaned.isEmpty()) {
            throw IllegalArgumentException("Gemini returned an empty response. Please tap Retry.")
        }

        val jsonArray = extractUnitsArray(cleaned)
        val result = mutableListOf<ExtractedUnitDraft>()

        for (i in 0 until jsonArray.length()) {
            val item = jsonArray.optJSONObject(i) ?: continue
            val name = item.optString("name", "").trim()
            if (name.isEmpty()) continue

            val rawCode = item.optString("code", "").trim()
            val code = if (rawCode.isNotEmpty()) rawCode.take(20) else "U${result.size + 1}"

            val sourceRef = item.optString("source_reference", "")
                .ifBlank { item.optString("sourceReference", "") }
                .trim()
                .ifEmpty { "Uploaded course materials" }
                .take(250)

            var parsedWeight: Int? = null
            var parsedBasis: String? = null
            if (hasPastPapers) {
                if (!item.isNull("past_paper_weight")) {
                    val w = item.optInt("past_paper_weight", -1)
                    if (w > 0) parsedWeight = w
                } else if (!item.isNull("pastPaperWeight")) {
                    val w = item.optInt("pastPaperWeight", -1)
                    if (w > 0) parsedWeight = w
                }
                if (parsedWeight != null) {
                    val rawBasis = item.optString("weight_basis", "")
                        .ifBlank { item.optString("weightBasis", "") }
                        .trim()
                    if (rawBasis.isNotEmpty() && rawBasis != "null") {
                        parsedBasis = rawBasis.take(300)
                    }
                }
            }

            result.add(
                ExtractedUnitDraft(
                    code = code,
                    name = name.take(250),
                    sourceReference = sourceRef,
                    pastPaperWeight = parsedWeight,
                    weightBasis = parsedBasis
                )
            )
        }

        if (result.isEmpty()) {
            throw IllegalArgumentException(
                "No syllabus units could be extracted from those files. Check that the slides are readable and try again."
            )
        }

        return result
    }

    fun parsePastPaperWeightsJson(rawText: String): List<PastPaperWeightMatch> {
        val cleaned = stripMarkdownFences(rawText)
        if (cleaned.isEmpty()) return emptyList()

        val jsonArray = extractNamedOrBareArray(cleaned, "weights") ?: return emptyList()
        val matches = mutableListOf<PastPaperWeightMatch>()

        for (i in 0 until jsonArray.length()) {
            val item = jsonArray.optJSONObject(i) ?: continue
            val code = item.optString("code", "").trim()
            if (code.isEmpty()) continue

            val weight = when {
                !item.isNull("past_paper_weight") -> item.optInt("past_paper_weight", -1)
                !item.isNull("pastPaperWeight") -> item.optInt("pastPaperWeight", -1)
                else -> -1
            }
            if (weight <= 0) continue

            val rawBasis = item.optString("weight_basis", "")
                .ifBlank { item.optString("weightBasis", "") }
                .trim()
            val basis = rawBasis.takeIf { it.isNotEmpty() && it != "null" }?.take(300)

            matches.add(
                PastPaperWeightMatch(
                    code = code.take(20),
                    weight = weight,
                    basis = basis
                )
            )
        }

        return matches
    }

    private fun extractNamedOrBareArray(cleaned: String, fieldName: String): JSONArray? {
        return try {
            when {
                cleaned.startsWith("{") -> JSONObject(cleaned).optJSONArray(fieldName)
                cleaned.startsWith("[") -> JSONArray(cleaned)
                else -> {
                    val objStart = cleaned.indexOf('{')
                    val objEnd = cleaned.lastIndexOf('}')
                    if (objStart >= 0 && objEnd > objStart) {
                        JSONObject(cleaned.substring(objStart, objEnd + 1)).optJSONArray(fieldName)
                    } else {
                        val arrStart = cleaned.indexOf('[')
                        val arrEnd = cleaned.lastIndexOf(']')
                        if (arrStart >= 0 && arrEnd > arrStart) {
                            JSONArray(cleaned.substring(arrStart, arrEnd + 1))
                        } else {
                            null
                        }
                    }
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun extractUnitsArray(cleaned: String): JSONArray {
        return when {
            cleaned.startsWith("{") -> {
                val obj = JSONObject(cleaned)
                obj.optJSONArray("units")
                    ?: throw IllegalArgumentException("Expected a 'units' list in Gemini's response.")
            }
            cleaned.startsWith("[") -> JSONArray(cleaned)
            else -> {
                val objStart = cleaned.indexOf('{')
                val objEnd = cleaned.lastIndexOf('}')
                if (objStart >= 0 && objEnd > objStart) {
                    val obj = JSONObject(cleaned.substring(objStart, objEnd + 1))
                    obj.optJSONArray("units")
                        ?: throw IllegalArgumentException("Expected a 'units' list in Gemini's response.")
                } else {
                    val arrStart = cleaned.indexOf('[')
                    val arrEnd = cleaned.lastIndexOf(']')
                    if (arrStart >= 0 && arrEnd > arrStart) {
                        JSONArray(cleaned.substring(arrStart, arrEnd + 1))
                    } else {
                        throw IllegalArgumentException("Could not read JSON units from Gemini's response.")
                    }
                }
            }
        }
    }

    private fun stripMarkdownFences(raw: String): String {
        var text = raw.trim()
        if (text.startsWith("```")) {
            val firstNewline = text.indexOf('\n')
            if (firstNewline >= 0) {
                text = text.substring(firstNewline + 1)
            }
            if (text.endsWith("```")) {
                text = text.substring(0, text.length - 3)
            }
        }
        return text.trim()
    }
}
