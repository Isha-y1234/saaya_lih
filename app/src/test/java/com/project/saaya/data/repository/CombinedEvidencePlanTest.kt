package com.project.saaya.data.repository

import com.project.saaya.data.remote.ActivityCapture
import org.junit.Assert.*
import org.junit.Test

class CombinedEvidencePlanTest {
    @Test fun everyCombinationKeepsAllAttachmentsWithinTheExistingSourceLimit() {
        for (count in 1..4) {
            fun check(kinds: List<String>) {
                val captures = kinds.mapIndexed { index, kind -> ActivityCapture("item-$index", kind, "2026-12-04T12:00:00Z") }
                for (verified in listOf(false, true)) {
                    val plan = combinedEvidencePlan(captures, verified)
                    assertEquals(captures, plan.map { it.capture })
                    assertTrue(plan.sumOf { if (it.capture.kind == "video") it.frames + if (it.audio) 1 else 0 else 1 } <= 5)
                    assertTrue(plan.all { it.frames in 1..3 })
                    assertTrue(verified || plan.none { it.audio })
                }
            }
            fun combinations(prefix: List<String>) {
                if (prefix.size == count) check(prefix)
                else for (kind in listOf("photo", "video", "audio")) combinations(prefix + kind)
            }
            combinations(emptyList())
        }
    }

    @Test fun oneVideoPreservesThreeFrameSamplingAndOptionalAudio() {
        val video = ActivityCapture("video", "video", "2026-12-04T12:00:00Z")
        val plan = combinedEvidencePlan(listOf(video), true).single()
        assertEquals(3, plan.frames)
        assertTrue(plan.audio)
    }

    @Test(expected = IllegalArgumentException::class) fun rejectsTooManyAttachmentsBeforeExtraction() {
        combinedEvidencePlan((1..5).map { ActivityCapture("$it", "photo", "2026-12-04T12:00:00Z") }, true)
    }
}
