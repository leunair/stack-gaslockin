package com.jpkm.gaslockin.data

import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class FirebaseCloudSync {

    private val auth by lazy { Firebase.auth }
    private val firestore by lazy { Firebase.firestore }

    suspend fun ensureSignedInUid(): String {
        auth.currentUser?.let { return it.uid }
        val result = auth.signInAnonymously().awaitResult()
        return result.user?.uid
            ?: throw IllegalStateException("Firebase sign-in succeeded without a user ID.")
    }

    suspend fun syncCourseAndUnits(
        course: CourseEntity,
        materials: List<MaterialEntity>,
        units: List<UnitEntity>
    ): String = withContext(Dispatchers.IO) {
        val uid = ensureSignedInUid()
        val courseDocRef = firestore
            .collection("users")
            .document(uid)
            .collection("courses")
            .document("course_1")

        val coursePayload = mapOf(
            "title" to course.title.take(200),
            "examDateUtcMillis" to course.examDateUtcMillis,
            "updatedAtMillis" to System.currentTimeMillis(),
            "materialNames" to materials.map { it.displayName.take(150) }.take(50),
            "unitCount" to units.size,
            "unitsConfirmed" to (units.isNotEmpty() && units.all { it.isConfirmed })
        )
        courseDocRef.set(coursePayload).awaitResult()

        val unitsCollection = courseDocRef.collection("units")
        val existingDocs = unitsCollection.get().awaitResult()
        val desiredDocIds = units.map { "u_${it.id}" }.toSet()

        val batch = firestore.batch()
        for (doc in existingDocs.documents) {
            if (doc.id !in desiredDocIds) {
                batch.delete(doc.reference)
            }
        }
        units.forEachIndexed { index, unit ->
            val unitRef = unitsCollection.document("u_${unit.id}")
            val unitPayload = mapOf(
                "code" to unit.code.take(20),
                "name" to unit.name.take(250),
                "sourceReference" to unit.sourceReference.take(250),
                "pastPaperWeight" to unit.pastPaperWeight,
                "weightBasis" to unit.weightBasis?.take(300),
                "isConfirmed" to unit.isConfirmed,
                "sortOrder" to index
            )
            batch.set(unitRef, unitPayload)
        }
        batch.commit().awaitResult()

        uid
    }

    suspend fun syncDiagnosticAttempts(attempts: List<AttemptEntity>): String = withContext(Dispatchers.IO) {
        val uid = ensureSignedInUid()
        if (attempts.isEmpty()) return@withContext uid

        val attemptsCollection = firestore
            .collection("users")
            .document(uid)
            .collection("courses")
            .document("course_1")
            .collection("attempts")

        val batch = firestore.batch()
        for (attempt in attempts) {
            val attemptRef = attemptsCollection.document("a_${attempt.id}")
            val payload = mapOf(
                "runId" to attempt.runId.take(80),
                "kind" to attempt.kind,
                "unitCode" to attempt.unitCode.take(20),
                "unitName" to attempt.unitName.take(250),
                "orderIndex" to attempt.orderIndex.coerceAtLeast(0),
                "format" to attempt.format,
                "prompt" to attempt.prompt.take(2000),
                "sourceReference" to attempt.sourceReference.take(250),
                "isValidated" to attempt.isValidated,
                "validationNote" to attempt.validationNote.take(400),
                "seed" to attempt.seed.take(100),
                "studentAnswer" to attempt.studentAnswer?.take(2000),
                "confidenceBeforeAnswer" to attempt.confidenceBeforeAnswer?.coerceIn(1, 5),
                "isCorrect" to attempt.isCorrect,
                "scoreFraction" to attempt.scoreFraction?.coerceIn(0.0, 1.0),
                "elapsedSeconds" to attempt.elapsedSeconds.coerceAtLeast(0),
                "status" to attempt.status,
                "createdAtMillis" to attempt.createdAtMillis.coerceAtLeast(0L),
                "completedAtMillis" to attempt.completedAtMillis?.coerceAtLeast(0L)
            )
            batch.set(attemptRef, payload)
        }
        batch.commit().awaitResult()

        uid
    }

    suspend fun syncCalibrationRecord(record: CalibrationRecordEntity): String =
        withContext(Dispatchers.IO) {
            val uid = ensureSignedInUid()
            val safeRunId = record.runId.take(80).ifEmpty { "calibration_1" }
            val calibrationRef = firestore
                .collection("users")
                .document(uid)
                .collection("courses")
                .document("course_1")
                .collection("calibrations")
                .document(safeRunId)

            val payload = mapOf(
                "runId" to safeRunId,
                "predictedScore" to record.predictedScore.coerceIn(0, 100),
                "actualScore" to record.actualScore.coerceIn(0, 100),
                "calibrationGap" to record.calibrationGap.coerceIn(-100, 100),
                "averageConfidence" to record.averageConfidence.coerceIn(0.0, 5.0),
                "createdAtMillis" to record.createdAtMillis.coerceAtLeast(0L)
            )
            calibrationRef.set(payload).awaitResult()

            uid
        }

    suspend fun syncKnowledgeMap(entries: List<KnowledgeMapEntryEntity>): String =
        withContext(Dispatchers.IO) {
            val uid = ensureSignedInUid()
            val collection = firestore
                .collection("users")
                .document(uid)
                .collection("courses")
                .document("course_1")
                .collection("knowledgeMap")

            val docs = entries.associate { entry ->
                val docId = "u_${entry.unitId}"
                val payload = mapOf(
                    "unitId" to entry.unitId.coerceAtLeast(0L),
                    "unitCode" to entry.unitCode.take(20),
                    "unitName" to entry.unitName.trim().ifEmpty { "Unit ${entry.unitId}" }.take(250),
                    "masteryStatus" to entry.masteryStatus,
                    "diagnosticAccuracy" to entry.diagnosticAccuracy?.coerceIn(0.0, 1.0),
                    "mcqAccuracy" to entry.mcqAccuracy?.coerceIn(0.0, 1.0),
                    "fillBlankAccuracy" to entry.fillBlankAccuracy?.coerceIn(0.0, 1.0),
                    "shortAnswerAccuracy" to entry.shortAnswerAccuracy?.coerceIn(0.0, 1.0),
                    "attemptCount" to entry.attemptCount.coerceAtLeast(0),
                    "updatedAtMillis" to entry.updatedAtMillis.coerceAtLeast(0L)
                )
                docId to payload
            }

            replaceCollectionInBatches(collection, docs)
            uid
        }

    suspend fun syncStudyPlan(plan: PlanEntity, days: List<PlanDayEntity>): String =
        withContext(Dispatchers.IO) {
            val uid = ensureSignedInUid()
            val planDocRef = firestore
                .collection("users")
                .document(uid)
                .collection("courses")
                .document("course_1")
                .collection("plans")
                .document("active")

            val planPayload = mapOf(
                "generatedAtMillis" to plan.generatedAtMillis.coerceAtLeast(0L),
                "examDateUtcMillis" to plan.examDateUtcMillis.coerceAtLeast(0L),
                "daysUntilExam" to plan.daysUntilExam,
                "dailyStudyHours" to plan.dailyStudyHours.coerceIn(0.5, 24.0),
                "hoursAvailable" to plan.hoursAvailable.coerceAtLeast(0.0),
                "hoursRequiredFullDepth" to plan.hoursRequiredFullDepth.coerceAtLeast(0.0),
                "compressedBestCaseHours" to plan.compressedBestCaseHours.coerceAtLeast(0.0),
                "compressedUpperHours" to plan.compressedUpperHours.coerceAtLeast(0.0),
                "fitVerdict" to plan.fitVerdict,
                "deliveryMode" to plan.deliveryMode,
                "recommendationNote" to plan.recommendationNote.trim().ifEmpty { "Study plan generated." }.take(500),
                "totalUnits" to plan.totalUnits.coerceAtLeast(0),
                "plannedUnitsCount" to plan.plannedUnitsCount.coerceAtLeast(0),
                "pendingUnitsCount" to plan.pendingUnitsCount.coerceAtLeast(0)
            )
            planDocRef.set(planPayload).awaitResult()

            val daysCollection = planDocRef.collection("days")
            val dayDocs = days.associate { day ->
                val docId = "d_${day.sortOrder}"
                val payload = mapOf(
                    "dayOffsetFromExam" to day.dayOffsetFromExam.coerceAtLeast(0),
                    "studyDateUtcMillis" to day.studyDateUtcMillis.coerceAtLeast(0L),
                    "dayLabel" to day.dayLabel.trim().ifEmpty { "D-0" }.take(30),
                    "unitId" to day.unitId?.coerceAtLeast(0L),
                    "unitCode" to day.unitCode.take(20),
                    "unitName" to day.unitName.trim().ifEmpty { "Study Task" }.take(250),
                    "priorityRank" to day.priorityRank.coerceAtLeast(0),
                    "treatment" to day.treatment,
                    "reason" to day.reason.trim().ifEmpty { "Scheduled from diagnostic profile." }.take(400),
                    "completionTask" to day.completionTask.trim().ifEmpty { "Complete assigned task." }.take(400),
                    "plannedMinutes" to day.plannedMinutes.coerceAtLeast(0),
                    "isCompleted" to day.isCompleted,
                    "sortOrder" to day.sortOrder.coerceAtLeast(0)
                )
                docId to payload
            }

            replaceCollectionInBatches(daysCollection, dayDocs)
            uid
        }

    suspend fun syncSessionContract(session: SessionContractEntity): String =
        withContext(Dispatchers.IO) {
            val uid = ensureSignedInUid()
            val sessionRef = firestore
                .collection("users")
                .document(uid)
                .collection("courses")
                .document("course_1")
                .collection("sessions")
                .document("s_${session.id}")

            val payload = mapOf(
                "unitId" to session.unitId.coerceAtLeast(0L),
                "unitCode" to session.unitCode.take(20),
                "unitName" to session.unitName.trim().ifEmpty { "Syllabus Unit" }.take(250),
                "planDayId" to session.planDayId?.coerceAtLeast(0L),
                "targetSummary" to session.targetSummary.trim().ifEmpty { "Study session target" }.take(400),
                "plannedStartMillis" to session.plannedStartMillis.coerceAtLeast(0L),
                "plannedEndMillis" to session.plannedEndMillis.coerceAtLeast(0L),
                "durationMinutes" to session.durationMinutes.coerceIn(1, 240),
                "examPointCost" to session.examPointCost.coerceIn(0, 100),
                "costBasis" to session.costBasis.take(300),
                "isForceMode" to session.isForceMode,
                "status" to session.status,
                "exitReason" to session.exitReason?.take(400),
                "endedAtMillis" to session.endedAtMillis?.coerceAtLeast(0L),
                "createdAtMillis" to session.createdAtMillis.coerceAtLeast(0L)
            )
            sessionRef.set(payload).awaitResult()
            uid
        }

    private suspend fun replaceCollectionInBatches(
        collection: CollectionReference,
        desiredDocs: Map<String, Map<String, Any?>>
    ) {
        val existingDocs = collection.get().awaitResult()

        // Keep each batch safely below Firestore's 500-operation ceiling.
        val desiredKeys = desiredDocs.keys
        val staleDocs = existingDocs.documents.filter { it.id !in desiredKeys }

        val chunkOps = mutableListOf<Pair<String, Map<String, Any?>?>>()
        for (doc in staleDocs) {
            chunkOps.add(doc.id to null)
        }
        for ((docId, payload) in desiredDocs) {
            chunkOps.add(docId to payload)
        }

        chunkOps.chunked(400).forEach { chunk ->
            val batch = firestore.batch()
            for ((docId, payload) in chunk) {
                val ref = collection.document(docId)
                if (payload == null) {
                    batch.delete(ref)
                } else {
                    batch.set(ref, payload)
                }
            }
            batch.commit().awaitResult()
        }
    }

    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }
        addOnFailureListener { exception ->
            if (cont.isActive) cont.resumeWithException(exception)
        }
        addOnCanceledListener {
            cont.cancel()
        }
    }
}
