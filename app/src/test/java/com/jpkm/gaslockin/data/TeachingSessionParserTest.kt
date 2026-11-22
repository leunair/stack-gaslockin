package com.jpkm.gaslockin.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TeachingSessionParserTest {

    @Test
    fun parseTeachingSessionJson_stripsFencesAndParsesMcqLesson() {
        val raw = """
            ```json
            {
              "lesson": {
                "concept_summary": "Hukum Boyle menyatakan bahwa pada suhu tetap, tekanan berbanding terbalik dengan volume gas ideal.",
                "worked_example_title": "Worked Example: Kompresi Gas pada Suhu Tetap",
                "worked_example_steps": [
                  "Step 1: Identifikasi P1 = 2 atm, V1 = 6 L, V2 = 3 L.",
                  "Step 2: Gunakan P1 * V1 = P2 * V2.",
                  "Step 3: Hitung P2 = (2 * 6) / 3 = 4 atm."
                ],
                "common_mistake_tip": "Pastikan suhu dalam satuan Kelvin konstan sebelum memakai P1V1 = P2V2.",
                "source_reference": "Bab1_Gas.pdf, slide 5"
              },
              "practice_task": {
                "unit_code": "U1",
                "format": "MULTIPLE_CHOICE",
                "prompt": "Jika 4 L gas pada 1.5 atm ditekan menjadi 2 L pada suhu tetap, berapa tekanan akhirnya?",
                "options": ["0.75 atm", "2.0 atm", "3.0 atm", "6.0 atm"],
                "correct_answer": "C",
                "acceptable_answers": [],
                "rubric": "P2 = (1.5 * 4) / 2 = 3.0 atm",
                "source_reference": "Bab1_Gas.pdf, slide 5"
              }
            }
            ```
        """.trimIndent()

        val parsed = TeachingSessionParser.parseTeachingSessionJson(
            rawText = raw,
            fallbackUnitCode = "U1",
            fallbackSourceReference = "Bab1_Gas.pdf, slide 1"
        )

        assertNotNull(parsed)
        val result = parsed!!
        assertEquals("Worked Example: Kompresi Gas pada Suhu Tetap", result.lesson.workedExampleTitle)
        assertEquals(3, result.lesson.workedExampleSteps.size)
        assertEquals("Bab1_Gas.pdf, slide 5", result.lesson.sourceReference)
        assertEquals(QuestionFormat.MULTIPLE_CHOICE, result.task.format)
        assertEquals("C", result.task.correctAnswer)
        assertEquals(4, result.task.options.size)
    }

    @Test
    fun parseTeachingSessionJson_handlesNewlineStepsAndFallbackUnitAndSource() {
        val raw = """
            {
              "lesson": {
                "concept_summary": "Fraksi mol adalah perbandingan mol komponen terhadap total mol campuran.",
                "worked_example_title": "Fraksi Mol Campuran N2 dan O2",
                "worked_example_steps": "1. Hitung total mol = 2 + 3 = 5 mol.\n2. X_N2 = 2 / 5 = 0.4.",
                "common_mistake_tip": "Jumlah semua fraksi mol harus sama dengan 1."
              },
              "practice_task": {
                "format": "FILL_BLANK",
                "prompt": "Campuran terdiri atas 1 mol He dan 3 mol Ne. Fraksi mol He adalah ___.",
                "options": [],
                "correct_answer": "0.25",
                "acceptable_answers": ["1/4", "0,25"],
                "rubric": "X_He = 1 / (1 + 3) = 0.25"
              }
            }
        """.trimIndent()

        val parsed = TeachingSessionParser.parseTeachingSessionJson(
            rawText = raw,
            fallbackUnitCode = "U4",
            fallbackSourceReference = "Bab2_Campuran.pdf, slide 8"
        )

        assertNotNull(parsed)
        val result = parsed!!
        assertEquals(2, result.lesson.workedExampleSteps.size)
        assertEquals("Bab2_Campuran.pdf, slide 8", result.lesson.sourceReference)
        assertEquals("U4", result.task.unitCode)
        assertEquals("Bab2_Campuran.pdf, slide 8", result.task.sourceReference)
        assertEquals(QuestionFormat.FILL_BLANK, result.task.format)
        assertEquals("0.25", result.task.correctAnswer)
        assertEquals(listOf("1/4", "0,25"), result.task.acceptableAnswers)
    }

    @Test
    fun parseTeachingSessionJson_returnsNullOnInvalidInputs() {
        val missingSummary = """
            {
              "lesson": {
                "concept_summary": "",
                "worked_example_steps": ["Step 1"]
              },
              "practice_task": {
                "format": "SHORT_ANSWER",
                "prompt": "Jelaskan hukum Dalton.",
                "correct_answer": "Tekanan total adalah jumlah tekanan parsial."
              }
            }
        """.trimIndent()

        val badMcq = """
            {
              "lesson": {
                "concept_summary": "Ringkasan materi.",
                "worked_example_steps": ["Step 1"]
              },
              "practice_task": {
                "format": "MULTIPLE_CHOICE",
                "prompt": "Pilih jawaban yang benar.",
                "options": ["Hanya 1", "Hanya 2"],
                "correct_answer": "A"
              }
            }
        """.trimIndent()

        assertNull(TeachingSessionParser.parseTeachingSessionJson("not json", "U1", "Ref"))
        assertNull(TeachingSessionParser.parseTeachingSessionJson(missingSummary, "U1", "Ref"))
        assertNull(TeachingSessionParser.parseTeachingSessionJson(badMcq, "U1", "Ref"))
    }

    @Test
    fun chooseAdaptiveFormat_mapsMasteryAndRotatesOnRetries() {
        assertEquals(
            QuestionFormat.MULTIPLE_CHOICE,
            TeachingSessionParser.chooseAdaptiveFormat(MasteryStatus.NONE, attemptNumber = 1)
        )
        assertEquals(
            QuestionFormat.MULTIPLE_CHOICE,
            TeachingSessionParser.chooseAdaptiveFormat(MasteryStatus.UNTESTED, attemptNumber = 1)
        )
        assertEquals(
            QuestionFormat.FILL_BLANK,
            TeachingSessionParser.chooseAdaptiveFormat(MasteryStatus.SHAKY, attemptNumber = 1)
        )
        assertEquals(
            QuestionFormat.SHORT_ANSWER,
            TeachingSessionParser.chooseAdaptiveFormat(MasteryStatus.SOLID, attemptNumber = 1)
        )

        // Retries rotate format so re-teaching varies the check.
        assertEquals(
            QuestionFormat.FILL_BLANK,
            TeachingSessionParser.chooseAdaptiveFormat(MasteryStatus.NONE, attemptNumber = 2)
        )
        assertEquals(
            QuestionFormat.SHORT_ANSWER,
            TeachingSessionParser.chooseAdaptiveFormat(MasteryStatus.NONE, attemptNumber = 3)
        )
        assertEquals(
            QuestionFormat.MULTIPLE_CHOICE,
            TeachingSessionParser.chooseAdaptiveFormat(MasteryStatus.SOLID, attemptNumber = 2)
        )
    }

    @Test
    fun recomputeUnitKnowledgeMapEntry_updatesMasteryAcrossDiagnosticAndSessionAttempts() {
        val unit = UnitEntity(
            id = 7L,
            code = "U7",
            name = "Persamaan Gas Ideal",
            sourceReference = "Bab1.pdf, slide 10",
            isConfirmed = true,
            sortOrder = 6
        )

        val failedDiagnostic = AttemptEntity(
            id = 1L,
            runId = "diag_1",
            kind = AttemptKind.DIAGNOSTIC,
            unitId = 7L,
            unitCode = "U7",
            unitName = "Persamaan Gas Ideal",
            orderIndex = 0,
            format = QuestionFormat.MULTIPLE_CHOICE,
            prompt = "Q1",
            correctAnswer = "A",
            rubric = "R",
            sourceReference = "Bab1.pdf",
            validationNote = "OK",
            seed = "s1",
            timeLimitSeconds = 540,
            studentAnswer = "B",
            isCorrect = false,
            scoreFraction = 0.0,
            status = AttemptStatus.GRADED,
            createdAtMillis = 1000L
        )
        val passedSession1 = failedDiagnostic.copy(
            id = 2L,
            runId = "teach_1",
            kind = AttemptKind.SESSION_TASK,
            format = QuestionFormat.FILL_BLANK,
            correctAnswer = "0.082",
            studentAnswer = "0.082",
            isCorrect = true,
            scoreFraction = 1.0,
            createdAtMillis = 2000L
        )
        val passedSession2 = failedDiagnostic.copy(
            id = 3L,
            runId = "teach_2",
            kind = AttemptKind.SESSION_TASK,
            format = QuestionFormat.SHORT_ANSWER,
            correctAnswer = "PV = nRT",
            studentAnswer = "PV = nRT",
            isCorrect = true,
            scoreFraction = 1.0,
            createdAtMillis = 3000L
        )

        // 1 failed + 1 passed -> 0.50 average -> SHAKY
        val shakyEntry = TeachingSessionParser.recomputeUnitKnowledgeMapEntry(
            unit = unit,
            gradedAttemptsForUnit = listOf(failedDiagnostic, passedSession1),
            nowMillis = 5000L
        )
        assertEquals(MasteryStatus.SHAKY, shakyEntry.masteryStatus)
        assertEquals(2, shakyEntry.attemptCount)
        assertEquals(0.5, shakyEntry.diagnosticAccuracy!!, 0.001)
        assertEquals(0.0, shakyEntry.mcqAccuracy!!, 0.001)
        assertEquals(1.0, shakyEntry.fillBlankAccuracy!!, 0.001)
        assertNull(shakyEntry.shortAnswerAccuracy)

        // 1 failed + 2 passed -> 0.667 -> still SHAKY; add 1 more passed -> 0.75 -> SOLID
        val passedSession3 = passedSession1.copy(id = 4L, format = QuestionFormat.MULTIPLE_CHOICE)
        val solidEntry = TeachingSessionParser.recomputeUnitKnowledgeMapEntry(
            unit = unit,
            gradedAttemptsForUnit = listOf(failedDiagnostic, passedSession1, passedSession2, passedSession3),
            nowMillis = 6000L
        )
        assertEquals(MasteryStatus.SOLID, solidEntry.masteryStatus)
        assertEquals(4, solidEntry.attemptCount)
        assertEquals(0.75, solidEntry.diagnosticAccuracy!!, 0.001)
        assertEquals(0.5, solidEntry.mcqAccuracy!!, 0.001)
    }

    @Test
    fun selectDefaultTeachingUnitId_prefersTopRankedIncompleteScheduledUnit() {
        val units = listOf(
            UnitEntity(id = 1L, code = "U1", name = "Unit 1", sourceReference = "f1", pastPaperWeight = 10, isConfirmed = true, sortOrder = 0),
            UnitEntity(id = 2L, code = "U2", name = "Unit 2", sourceReference = "f1", pastPaperWeight = 30, isConfirmed = true, sortOrder = 1),
            UnitEntity(id = 3L, code = "U3", name = "Unit 3", sourceReference = "f1", pastPaperWeight = 20, isConfirmed = true, sortOrder = 2)
        )
        val planDays = listOf(
            PlanDayEntity(
                id = 10L,
                planId = 1L,
                dayOffsetFromExam = 0,
                studyDateUtcMillis = 0L,
                dayLabel = "Pending",
                unitId = 3L,
                unitCode = "U3",
                unitName = "Unit 3",
                priorityRank = 0,
                treatment = PlanTreatment.PENDING_TIME_LIMIT,
                reason = "Deferred",
                completionTask = "Task",
                plannedMinutes = 0,
                isCompleted = false,
                sortOrder = 0
            ),
            PlanDayEntity(
                id = 11L,
                planId = 1L,
                dayOffsetFromExam = 3,
                studyDateUtcMillis = 1000L,
                dayLabel = "D-3",
                unitId = 2L,
                unitCode = "U2",
                unitName = "Unit 2",
                priorityRank = 1,
                treatment = PlanTreatment.TEACH,
                reason = "Weakest",
                completionTask = "Task 2",
                plannedMinutes = 30,
                isCompleted = true,
                sortOrder = 1
            ),
            PlanDayEntity(
                id = 12L,
                planId = 1L,
                dayOffsetFromExam = 2,
                studyDateUtcMillis = 2000L,
                dayLabel = "D-2",
                unitId = 1L,
                unitCode = "U1",
                unitName = "Unit 1",
                priorityRank = 2,
                treatment = PlanTreatment.TEACH,
                reason = "Next",
                completionTask = "Task 1",
                plannedMinutes = 30,
                isCompleted = false,
                sortOrder = 2
            )
        )

        val selected = TeachingSessionParser.selectDefaultTeachingUnitId(
            planDays = planDays,
            units = units,
            knowledgeMap = emptyMap()
        )
        assertEquals(1L, selected)
    }
}
