package com.project.saaya.data.repository

import com.project.saaya.data.remote.ActivityCapture

internal data class EvidenceMediaPlan(val capture: ActivityCapture, val frames: Int, val audio: Boolean)

/** Fit every attachment within the existing five-media-source API contract. */
internal fun combinedEvidencePlan(captures: List<ActivityCapture>, audioVerified: Boolean): List<EvidenceMediaPlan> {
    require(captures.size in 1..4 && captures.all { it.kind in setOf("photo", "video", "audio") })
    var spare = 5 - captures.size
    val plans = captures.map { capture ->
        val audio = capture.kind == "video" && audioVerified && spare > 0
        if (audio) spare--
        EvidenceMediaPlan(capture, 1, audio)
    }.toMutableList()
    for (index in plans.indices) {
        val plan = plans[index]
        if (plan.capture.kind == "video") {
            val extra = minOf(spare, 2)
            plans[index] = plan.copy(frames = plan.frames + extra)
            spare -= extra
        }
    }
    return plans
}
