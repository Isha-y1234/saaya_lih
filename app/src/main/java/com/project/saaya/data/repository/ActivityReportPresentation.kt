package com.project.saaya.data.repository

import com.project.saaya.data.remote.ActivityItem
import com.project.saaya.data.remote.ActivityGroundedClaim

/** Presentation only: never promotes model prose or retrieval examples into validated facts. */
internal data class EvidenceInsight(val text: String, val claimIndices: List<Int>)
internal data class ActivityReportPresentation(
    val overview: String,
    val claims: List<ActivityGroundedClaim>,
    val findings: List<EvidenceInsight>,
    val concerns: List<EvidenceInsight>,
    val gaps: List<String>,
    val documentation: List<String>
)

internal fun activityReportPresentation(item: ActivityItem): ActivityReportPresentation {
    val report = item.analysis?.report
    val claims = report?.groundedReport?.claims.orEmpty()
    val reported = claims.count { it.category == "reported" }
    val observed = claims.count { it.category == "observed" }
    val findings = mutableListOf<EvidenceInsight>()
    val concerns = mutableListOf<EvidenceInsight>()
    val mentionedTopics = mutableListOf<String>()
    val topics = listOf(
        Regex("(?i)follow|peecha|peeche|pichha|pichhe|पीछा|पीछे") to "following",
        Regex("(?i)threat|dhamki|धमकी") to "threats",
        Regex("(?i)please stop|stop following|stop calling|stop contacting|stop texting|asked.{0,25}stop|told.{0,25}stop|band karo|distance maintain|stay away|leave me alone|दूर रह|रुको|बंद करो|मत करो") to "a stated boundary",
        Regex("(?i)block|raasta|rasta|रास्ता") to "movement or access",
        Regex("(?i)repeated|baar baar|bar bar|बार.?बार") to "repeated contact"
    )
    val uncertainOrNegated = Regex("(?i)\\b(?:no|not|never|nobody|nahi|nahin|unknown|unclear)\\b|नहीं|नही|अस्पष्ट")
    for ((pattern, topic) in topics) {
        val indices = claims.indices.filter {
            pattern.containsMatchIn(claims[it].quote) && !uncertainOrNegated.containsMatchIn(claims[it].quote)
        }
        if (indices.isNotEmpty()) {
            mentionedTopics += topic
            val reading = if (indices.all { claims[it].category == "observed" }) "The supplied visual observations refer to $topic."
                else "According to the description, $topic is relevant to this account."
            findings += EvidenceInsight("$reading See the supporting evidence below.", indices)
            val concern = when (topic) {
                "following" -> "Possible concern: the account may describe unwanted following. The extracts alone do not establish whether movement was intentional or directed at the reporting person."
                "threats" -> "Possible concern: threat-related wording may be relevant to the interaction. Consider the speaker, exact words and surrounding context before drawing a conclusion."
                "a stated boundary" -> "Possible concern: a request to stop or keep distance may document a stated boundary. Review any available response alongside this request; the request alone does not establish intent."
                "movement or access" -> "Possible concern: wording about movement or access may need clarification. It does not by itself establish that anyone was prevented from leaving."
                else -> "Possible concern: references to repeated contact may provide context. Frequency and whether contact was unwanted should be documented only when supported."
            }
            concerns += EvidenceInsight(concern, indices)
        }
    }
    if (findings.isEmpty() && claims.isNotEmpty()) findings += EvidenceInsight(
        "The report draws on the supporting statements and observations below. Reported details have not been independently verified.", claims.indices.toList())
    val excerpts = claims.take(2).mapIndexed { index, claim ->
        val attribution = if (claim.category == "observed") "The supplied AI visual observation describes" else "The user reports"
        "$attribution: “${claim.quote}” [${index + 1} · ${claim.sourceId}]."
    }.joinToString(" ")
    val gaps = buildList {
        addAll(report?.uncertainties.orEmpty())
        if (claims.any { it.offsetMs == null }) add("Event times are not supplied for all claims. Account order does not establish chronology.")
        if (reported > 0) add("Reported statements have not been independently corroborated by this analysis.")
        if (observed > 0) add("Visual observations are AI-generated and unverified; sampled frames can miss events.")
        if (item.kind == "video" && item.analysis?.stages.orEmpty().none { it.kind == "audio" && it.status == "ok" }) add("Video speech was unavailable or omitted.")
        if (report?.groundedReport?.abstain == true) add("The report did not establish a safety event. This does not mean you are safe.")
        if (claims.isEmpty()) add("No validated claims are available. Earlier unvalidated report text is not promoted into evidence.")
    }.distinct()
    val overview = if (mentionedTopics.isNotEmpty()) {
        val references = findings.flatMap { it.claimIndices }.distinct().joinToString { "[${it + 1} · ${claims[it].sourceId}]" }
        (if (reported > 0 && observed == 0) "The user’s description refers to "
             else if (observed > 0 && reported == 0) "The supplied visual observations refer to "
             else "The statements and visual observations refer to ") +
            "${mentionedTopics.joinToString(" and ")}. $references " +
            (if (reported > 0 && observed == 0) "These details come from the user’s account and have not been independently verified. "
             else if (observed > 0 && reported == 0) "These details come from unverified AI visual observations. "
             else "The account combines reported statements and unverified AI visual observations. ") +
            "The available evidence does not establish intent or the full context."
    } else excerpts
    return ActivityReportPresentation(
        if (overview.isBlank()) "The available material does not support a source-grounded incident overview." else overview,
        claims, findings, concerns, gaps,
        listOf("If already available and safe to retain, preserve the original note or recording without editing it.",
            "You may document approximate timing, context and which details you personally observed versus learned from others. Mark unknown details as unknown.",
            "Do not approach anyone, recreate events or put yourself at risk to gather more evidence."))
}

internal fun ActivityGroundedClaim.reportTime(): String = offsetMs?.let { "Recording offset $it ms" }
    ?: "Time not supplied"
