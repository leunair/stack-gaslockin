package com.jpkm.gaslockin.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseAiModelRouterTest {

    @Test
    fun stickyFallback_succeedsOnPrimaryWithZeroFailovers() = runBlocking {
        val statusUpdates = mutableListOf<String>()
        val triedModels = mutableListOf<String>()
        val session = StickyModelFallback<String>(
            initialModels = FirebaseAiModelRouter.PRIMARY_MODELS,
            cooldownMillis = 15_000L,
            delayFn = {}
        )

        val (usedModel, result) = session.execute(onStatus = { statusUpdates.add(it) }) { model ->
            triedModels.add(model)
            "ok-from-$model"
        }

        assertEquals("gemini-3.8-flash", usedModel)
        assertEquals("ok-from-gemini-3.8-flash", result)
        assertEquals(listOf("gemini-3.8-flash"), triedModels)
        assertTrue(statusUpdates.isEmpty())
    }

    @Test
    fun stickyFallback_demotesBusyPrimaryAndSticksToWorkingModelOnNextCall() = runBlocking {
        val statusUpdates = mutableListOf<String>()
        val triedCall1 = mutableListOf<String>()
        val triedCall2 = mutableListOf<String>()
        val session = StickyModelFallback<String>(
            initialModels = FirebaseAiModelRouter.PRIMARY_MODELS,
            cooldownMillis = 15_000L,
            delayFn = {}
        )

        val (used1, _) = session.execute(onStatus = { statusUpdates.add(it) }) { model ->
            triedCall1.add(model)
            if (model == "gemini-3.8-flash") {
                throw IllegalStateException("503: Model is in high demand")
            }
            "response-1"
        }

        assertEquals("gemini-3.6-flash", used1)
        assertEquals(listOf("gemini-3.8-flash", "gemini-3.6-flash"), triedCall1)
        assertEquals("gemini-3.6-flash", session.currentPreferredModel)
        assertTrue(statusUpdates.any { it.contains("gemini-3.8-flash") && it.contains("gemini-3.6-flash") })

        val (used2, _) = session.execute { model ->
            triedCall2.add(model)
            "response-2"
        }

        assertEquals("gemini-3.6-flash", used2)
        assertEquals(listOf("gemini-3.6-flash"), triedCall2)
    }

    @Test
    fun stickyFallback_fallsOverOn429RateLimitToFlashLite() = runBlocking {
        val statusUpdates = mutableListOf<String>()
        val session = StickyModelFallback<String>(
            initialModels = FirebaseAiModelRouter.PRIMARY_MODELS,
            cooldownMillis = 15_000L,
            delayFn = {}
        )

        val (usedModel, result) = session.execute(onStatus = { statusUpdates.add(it) }) { model ->
            when (model) {
                "gemini-3.8-flash", "gemini-3.6-flash" ->
                    throw IllegalStateException("HTTP 429 RESOURCE_EXHAUSTED: rate limit")
                else -> "ok-$model"
            }
        }

        assertEquals("gemini-3.5-flash-lite", usedModel)
        assertEquals("ok-gemini-3.5-flash-lite", result)
        assertEquals(2, statusUpdates.size)
        assertEquals("gemini-3.5-flash-lite", session.currentPreferredModel)
    }

    @Test
    fun stickyFallback_rethrowsNonTransientPermissionDeniedImmediately() = runBlocking {
        val triedModels = mutableListOf<String>()
        val session = StickyModelFallback<String>(
            initialModels = FirebaseAiModelRouter.PRIMARY_MODELS,
            cooldownMillis = 15_000L,
            delayFn = {}
        )

        var caught: Throwable? = null
        try {
            session.execute { model ->
                triedModels.add(model)
                throw SecurityException("PERMISSION_DENIED: Missing Firebase AI permission")
            }
        } catch (t: Throwable) {
            caught = t
        }

        assertTrue(caught is SecurityException)
        assertEquals(listOf("gemini-3.8-flash"), triedModels)
    }

    @Test
    fun stickyFallback_waitsCooldownAfterRound1AndPrefersLiteModelsInRound2() = runBlocking {
        val delays = mutableListOf<Long>()
        val statusUpdates = mutableListOf<String>()
        val attempts = mutableListOf<Pair<Int, String>>()
        var round = 1

        val session = StickyModelFallback<String>(
            initialModels = FirebaseAiModelRouter.PRIMARY_MODELS,
            cooldownMillis = 15_000L,
            delayFn = { ms ->
                delays.add(ms)
                round = 2
            }
        )

        val (usedModel, result) = session.execute(onStatus = { statusUpdates.add(it) }) { model ->
            attempts.add(round to model)
            if (round == 1) {
                throw IllegalStateException("429 quota exceeded")
            }
            "recovered-$model"
        }

        assertEquals(listOf(15_000L), delays)
        assertEquals("gemini-3.5-flash-lite", usedModel)
        assertEquals("recovered-gemini-3.5-flash-lite", result)
        assertEquals(
            listOf(
                1 to "gemini-3.8-flash",
                1 to "gemini-3.6-flash",
                1 to "gemini-3.5-flash-lite",
                1 to "gemini-3.1-flash-lite",
                2 to "gemini-3.5-flash-lite"
            ),
            attempts
        )
        assertTrue(statusUpdates.any { it.contains("waiting 15s") })
    }
}
