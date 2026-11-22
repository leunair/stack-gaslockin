package com.jpkm.gaslockin.data

import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.RequestOptions
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.io.IOException
import java.net.SocketTimeoutException

internal fun isFailoverEligible(error: Throwable): Boolean {
    if (error is SocketTimeoutException) return true

    val messages = generateSequence(error) { it.cause }
        .take(5)
        .mapNotNull { t ->
            listOfNotNull(t.localizedMessage, t.message, t.javaClass.simpleName)
                .joinToString(" ")
                .takeIf { it.isNotBlank() }
        }
        .joinToString(" | ")
        .lowercase()

    if (messages.contains("permission_denied") ||
        messages.contains("unauthenticated") ||
        messages.contains("unable to resolve host") ||
        messages.contains("api_key_invalid")
    ) {
        return false
    }

    if (error is IOException &&
        !messages.contains("timeout") &&
        !messages.contains("timed out") &&
        !messages.contains("503") &&
        !messages.contains("429")
    ) {
        return false
    }

    if (messages.contains("invalid_argument") &&
        !messages.contains("not found") &&
        !messages.contains("not supported") &&
        !messages.contains("model")
    ) {
        return false
    }

    return messages.contains("429") ||
        messages.contains("quota") ||
        messages.contains("rate") ||
        messages.contains("resource_exhausted") ||
        messages.contains("503") ||
        messages.contains("high demand") ||
        messages.contains("overloaded") ||
        messages.contains("unavailable") ||
        messages.contains("timeout") ||
        messages.contains("timed out") ||
        messages.contains("allotted time") ||
        messages.contains("deadline") ||
        messages.contains("404") ||
        messages.contains("not found") ||
        messages.contains("not supported")
}

class StickyModelFallback<T>(
    initialModels: List<String>,
    private val cooldownMillis: Long = FirebaseAiModelRouter.COOLDOWN_MILLIS,
    private val delayFn: suspend (Long) -> Unit = { delay(it) }
) {
    private val orderedModels = initialModels.distinct().toMutableList()

    val currentPreferredModel: String
        get() = orderedModels.first()

    suspend fun execute(
        onStatus: (String) -> Unit = {},
        callModel: suspend (String) -> T
    ): Pair<String, T> {
        require(orderedModels.isNotEmpty()) { "At least one Gemini model must be configured." }

        var lastError: Throwable? = null
        val round1Order = orderedModels.toList()

        for (idx in round1Order.indices) {
            val modelName = round1Order[idx]
            try {
                val result = callModel(modelName)
                promote(modelName)
                return modelName to result
            } catch (e: Throwable) {
                if (e is CancellationException) throw e
                if (!isFailoverEligible(e)) throw e
                lastError = e
                demote(modelName)
                val nextModel = round1Order.getOrNull(idx + 1)
                if (nextModel != null) {
                    onStatus("$modelName is busy/limited — switching to $nextModel...")
                }
            }
        }

        val cooldownSeconds = (cooldownMillis / 1000L).coerceAtLeast(1L)
        onStatus("All Gemini models busy or rate-limited — waiting ${cooldownSeconds}s before retrying...")
        delayFn(cooldownMillis)

        val round2Order = orderedModels.sortedByDescending { it.contains("lite") }
        for (idx in round2Order.indices) {
            val modelName = round2Order[idx]
            try {
                val result = callModel(modelName)
                promote(modelName)
                return modelName to result
            } catch (e: Throwable) {
                if (e is CancellationException) throw e
                if (!isFailoverEligible(e)) throw e
                lastError = e
                val nextModel = round2Order.getOrNull(idx + 1)
                if (nextModel != null) {
                    onStatus("$modelName still limited — switching to $nextModel...")
                }
            }
        }

        throw lastError ?: IllegalStateException("All Gemini models failed without a response.")
    }

    private fun promote(modelName: String) {
        orderedModels.remove(modelName)
        orderedModels.add(0, modelName)
    }

    private fun demote(modelName: String) {
        if (orderedModels.remove(modelName)) {
            orderedModels.add(modelName)
        }
    }
}

class FirebaseAiModelRouter(
    private val timeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS
) {
    private val modelCache = mutableMapOf<Pair<String, Float>, GenerativeModel>()

    fun newPrimarySession(): StickyModelFallback<GenerateContentResponse> =
        newRunSession(PRIMARY_MODELS)

    fun newFastSession(): StickyModelFallback<GenerateContentResponse> =
        newRunSession(FAST_MODELS)

    fun newRunSession(models: List<String>): StickyModelFallback<GenerateContentResponse> =
        StickyModelFallback(initialModels = models)

    suspend fun generateJsonWithFallback(
        session: StickyModelFallback<GenerateContentResponse>,
        temperature: Float,
        promptContent: Content,
        onStatus: (String) -> Unit = {}
    ): Pair<String, GenerateContentResponse> {
        return session.execute(onStatus = onStatus) { modelName ->
            getOrCreateJsonModel(modelName, temperature).generateContent(promptContent)
        }
    }

    private fun getOrCreateJsonModel(modelName: String, temperature: Float): GenerativeModel {
        val key = modelName to temperature
        synchronized(modelCache) {
            return modelCache.getOrPut(key) {
                Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                    modelName = modelName,
                    generationConfig = generationConfig {
                        this.temperature = temperature
                        responseMimeType = "application/json"
                    },
                    requestOptions = RequestOptions(timeoutInMillis = timeoutMillis)
                )
            }
        }
    }

    companion object {
        val PRIMARY_MODELS = listOf(
            "gemini-3.8-flash",
            "gemini-3.6-flash",
            "gemini-3.5-flash-lite",
            "gemini-3.1-flash-lite"
        )

        val FAST_MODELS = listOf(
            "gemini-3.5-flash-lite",
            "gemini-3.1-flash-lite",
            "gemini-3.6-flash",
            "gemini-3.8-flash"
        )

        const val DEFAULT_TIMEOUT_MILLIS = 75_000L
        const val COOLDOWN_MILLIS = 15_000L
        const val INTER_REQUEST_DELAY_MILLIS = 3_000L
    }
}

internal fun Content.Builder.attachPreparedMaterial(item: PreparedMaterial) {
    val kindLabel = if (item.kind == MaterialKind.SLIDE) "SLIDE DECK" else "PAST PAPER"
    text("\n=== $kindLabel: ${item.displayName} ===")
    when (item) {
        is PreparedMaterial.BinaryInline -> inlineData(item.bytes, item.mimeType)
        is PreparedMaterial.ExtractedText -> text(item.text)
    }
}
