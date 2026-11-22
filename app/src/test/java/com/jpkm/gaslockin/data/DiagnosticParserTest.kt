package com.jpkm.gaslockin.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticParserTest {

    @Test
    fun selectDiagnosticItems_spreadsAcrossEightFilesAndPrioritizesWeightedUnits() {
        val materials = (1..8).map { i ->
            MaterialEntity(
                id = i.toLong(),
                kind = MaterialKind.SLIDE,
                displayName = "Kimia_Bab$i.pdf",
                mimeType = "application/pdf",
                localFilePath = "/tmp/Kimia_Bab$i.pdf",
                sizeBytes = 1024L,
                addedAtMillis = 1000L + i
            )
        }

        val units = (1..52).map { idx ->
            val fileNum = ((idx - 1) % 8) + 1
            val weight = when (idx) {
                15 -> 30
                30 -> 20
                else -> null
            }
            UnitEntity(
                id = idx.toLong(),
                code = "U$idx",
                name = "Topik Kimia $idx",
                sourceReference = "Kimia_Bab$fileNum.pdf, slides 1-5",
                pastPaperWeight = weight,
                isConfirmed = true,
                sortOrder = idx - 1
            )
        }

        val selected = DiagnosticSelectionUtils.selectDiagnosticItems(
            units = units,
            materials = materials,
            targetCount = 8
        )

        assertEquals(8, selected.size)
        val distinctMaterials = selected.map { it.material.id }.toSet()
        assertEquals(8, distinctMaterials.size)

        val selectedCodes = selected.map { it.unit.code }.toSet()
        assertTrue("U15" in selectedCodes)
        assertTrue("U30" in selectedCodes)

        val countsByFormat = selected.groupingBy { it.format }.eachCount()
        assertEquals(4, countsByFormat[QuestionFormat.MULTIPLE_CHOICE])
        assertEquals(2, countsByFormat[QuestionFormat.FILL_BLANK])
        assertEquals(2, countsByFormat[QuestionFormat.SHORT_ANSWER])
    }

    @Test
    fun selectDiagnosticItems_handlesSmallCountsAndQuickPresetSixQuestions() {
        val materials = listOf(
            MaterialEntity(
                id = 1L,
                kind = MaterialKind.SLIDE,
                displayName = "Bab1.pdf",
                mimeType = "application/pdf",
                localFilePath = "/tmp/Bab1.pdf",
                sizeBytes = 500L,
                addedAtMillis = 1000L
            )
        )
        val sixUnits = (1..6).map { idx ->
            UnitEntity(
                id = idx.toLong(),
                code = "U$idx",
                name = "Unit $idx",
                sourceReference = "Bab1.pdf, slide $idx",
                isConfirmed = true,
                sortOrder = idx - 1
            )
        }

        assertEquals(
            listOf(QuestionFormat.MULTIPLE_CHOICE, QuestionFormat.FILL_BLANK),
            DiagnosticSelectionUtils.selectDiagnosticItems(sixUnits, materials, 2).map { it.format }
        )
        assertEquals(
            listOf(
                QuestionFormat.MULTIPLE_CHOICE,
                QuestionFormat.FILL_BLANK,
                QuestionFormat.SHORT_ANSWER
            ),
            DiagnosticSelectionUtils.selectDiagnosticItems(sixUnits, materials, 3).map { it.format }
        )

        val sixSelected = DiagnosticSelectionUtils.selectDiagnosticItems(sixUnits, materials, 6)
        val sixFormats = sixSelected.groupingBy { it.format }.eachCount()
        assertEquals(3, sixFormats[QuestionFormat.MULTIPLE_CHOICE])
        assertEquals(2, sixFormats[QuestionFormat.FILL_BLANK])
        assertEquals(1, sixFormats[QuestionFormat.SHORT_ANSWER])
    }

    @Test
    fun parseGeneratedQuestionsJson_stripsFencesNormalizesMcqAndRejectsInvalid() {
        val raw = """
            ```json
            {
              "questions": [
                {
                  "unit_code": "U1",
                  "format": "MULTIPLE_CHOICE",
                  "prompt": "Hukum yang menyatakan P berbanding terbalik dengan V pada T tetap adalah...",
                  "options": ["A. Charles", "B. Boyle's Law", "C. Avogadro", "D. Dalton"],
                  "correct_answer": "B. Boyle's Law",
                  "acceptable_answers": [],
                  "rubric": "Slide 4",
                  "source_reference": "Gas.pdf, slide 4"
                },
                {
                  "unit_code": "U2",
                  "format": "MULTIPLE_CHOICE",
                  "prompt": "Model atom dengan lintasan energi tetap dikemukakan oleh...",
                  "options": ["Dalton", "Thomson", "Bohr model", "Rutherford"],
                  "correct_answer": "Bohr model",
                  "source_reference": "Atom.pdf, slide 7"
                },
                {
                  "unit_code": "U3",
                  "format": "FILL_BLANK",
                  "prompt": "Tetapan gas ideal bernilai ___ L.atm/(mol.K).",
                  "options": [],
                  "correct_answer": "0.082",
                  "acceptable_answers": ["0,082", "0.0821"],
                  "source_reference": "Gas.pdf, slide 9"
                },
                {
                  "unit_code": "U4",
                  "format": "SHORT_ANSWER",
                  "prompt": "Jelaskan mengapa entropi meningkat saat es mencair.",
                  "correct_answer": "Partikel air cair lebih bebas bergerak dibandingkan kisi es padat.",
                  "rubric": "Menyebutkan peningkatan ketidakteraturan atau kebebasan gerak partikel.",
                  "source_reference": "Termo.pdf, slide 11"
                },
                {
                  "unit_code": "U5",
                  "format": "MULTIPLE_CHOICE",
                  "prompt": "Pertanyaan kurang opsi",
                  "options": ["Satu", "Dua", "Tiga"],
                  "correct_answer": "A",
                  "source_reference": "Gas.pdf, slide 12"
                },
                {
                  "unit_code": "U6",
                  "format": "SHORT_ANSWER",
                  "prompt": "Pertanyaan tanpa sumber",
                  "correct_answer": "Jawab",
                  "source_reference": ""
                }
              ]
            }
            ```
        """.trimIndent()

        val parsed = DiagnosticParser.parseGeneratedQuestionsJson(raw)

        assertEquals(4, parsed.size)
        assertEquals("B", parsed[0].correctAnswer)
        assertEquals(listOf("Charles", "Boyle's Law", "Avogadro", "Dalton"), parsed[0].options)
        assertEquals("C", parsed[1].correctAnswer)
        assertEquals(listOf("0,082", "0.0821"), parsed[2].acceptableAnswers)
        assertEquals(QuestionFormat.SHORT_ANSWER, parsed[3].format)
    }

    @Test
    fun parseValidationResultsJson_and_parseShortAnswerGradesJson_workProperly() {
        val validationRaw = """
            {
              "validations": [
                { "unit_code": "U1", "is_valid": true, "reason": "Found on slide 4" },
                { "unit_code": "U2", "is_valid": false, "reason": "Value missing in deck" }
              ]
            }
        """.trimIndent()
        val validations = DiagnosticParser.parseValidationResultsJson(validationRaw)
        assertEquals(2, validations.size)
        assertTrue(validations[0].isValid)
        assertFalse(validations[1].isValid)
        assertEquals("Value missing in deck", validations[1].reason)

        val gradesRaw = """
            ```json
            {
              "grades": [
                { "attempt_id": 10, "is_correct": true, "score_fraction": 1.4, "feedback": "Tepat" },
                { "attempt_id": 11, "is_correct": false, "score_fraction": 0.5, "feedback": "Kurang lengkap" }
              ]
            }
            ```
        """.trimIndent()
        val grades = DiagnosticParser.parseShortAnswerGradesJson(gradesRaw)
        assertEquals(2, grades.size)
        assertEquals(1.0, grades[0].scoreFraction, 0.001)
        assertFalse(grades[1].isCorrect)
        assertEquals(0.5, grades[1].scoreFraction, 0.001)
    }

    @Test
    fun gradingHelpers_handleMcqAndFillBlankNormalizationAndFallback() {
        assertEquals(true to 1.0, DiagnosticParser.gradeMultipleChoice(" b ", "B"))
        assertEquals(false to 0.0, DiagnosticParser.gradeMultipleChoice("A", "B"))
        assertEquals(false to 0.0, DiagnosticParser.gradeMultipleChoice("", "B"))

        val acceptableJson = DiagnosticParser.stringListToJson(listOf("sodium chloride", "garam dapur"))
        assertEquals(
            true to 1.0,
            DiagnosticParser.gradeFillBlankDeterministic("  Sodium   Chloride ", "NaCl", acceptableJson)
        )
        assertEquals(
            true to 1.0,
            DiagnosticParser.gradeFillBlankDeterministic("0,5", "0.5", null)
        )
        assertEquals(
            false to 0.0,
            DiagnosticParser.gradeFillBlankDeterministic("   ", "0.5", null)
        )
        assertNull(
            DiagnosticParser.gradeFillBlankDeterministic("natrium klorida", "NaCl", acceptableJson)
        )
    }

    @Test
    fun formatSecondsAsClock_formatsMinutesAndSeconds() {
        assertEquals("09:00", DiagnosticSelectionUtils.formatSecondsAsClock(540))
        assertEquals("00:05", DiagnosticSelectionUtils.formatSecondsAsClock(5))
        assertEquals("00:00", DiagnosticSelectionUtils.formatSecondsAsClock(0))
        assertEquals("00:00", DiagnosticSelectionUtils.formatSecondsAsClock(-12))
    }
}
