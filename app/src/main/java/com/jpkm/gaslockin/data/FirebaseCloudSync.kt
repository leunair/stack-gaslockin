package com.jpkm.gaslockin.data

import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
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
