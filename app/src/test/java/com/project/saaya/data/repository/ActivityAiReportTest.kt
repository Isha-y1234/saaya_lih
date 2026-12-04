package com.project.saaya.data.repository

import com.google.gson.Gson
import com.project.saaya.data.remote.*
import org.junit.Assert.*
import org.junit.Test

class ActivityAiReportTest {
    private fun item(retrieved: Boolean = true): ActivityItem {
        val report = Gson().fromJson("""{
            "observations":[],"interpretations":["UNSUPPORTED OLD PROSE"],"uncertainties":["Intent is unknown"],
            "provider":"Adaption","groundedReport":{"claims":[
              {"category":"reported","text":"Please stop following me.","sourceId":"note","quote":"Please stop following me.","offsetMs":null},
              {"category":"observed","text":"A door opens.","sourceId":"source-01","quote":"A door opens.","offsetMs":1200}
            ],"abstain":true},
            "analysisMetadata":{"provider":"Adaption","retrievalUsed":$retrieved,"retrievedExampleCount":2,
            "fallbackUsed":false,"hostedModelId":"gemma-4-26b-a4b-it","validationStatus":"validated_extractive"}
        }""", ActivityReport::class.java)
        return ActivityItem("synthetic-id", "request", "video", "2026-12-04T12:00:00Z", "Original note",
            null, null, 0, null, ActivityAnalysis("COMPLETE", emptyList(), emptyList(), null, report))
    }

    @Test fun interpretationUsesOnlyValidatedClaimsAndLinksEveryFinding() {
        val view = activityReportPresentation(item())
        assertTrue(view.overview.contains("reported statement"))
        assertTrue(view.overview.contains("[1 · note]"))
        assertFalse(view.overview.contains("UNSUPPORTED"))
        (view.findings + view.concerns).forEach { insight ->
            assertTrue(insight.claimIndices.isNotEmpty())
            assertTrue(insight.claimIndices.all { it in view.claims.indices })
        }
        assertTrue(view.concerns.all { it.text.startsWith("Possible concern:") })
        assertTrue(view.gaps.any { it.contains("This does not mean you are safe") })
        assertEquals("Time not supplied", view.claims[0].reportTime())
        assertEquals("Recording offset 1200 ms", view.claims[1].reportTime())
    }

    @Test fun reportHasStructuredSectionsAndTruthfulRetrievalMetadata() {
        for (retrieved in listOf(false, true)) {
            val text = ActivityAiReport.content(item(retrieved)).joinToString("\n") { it.text }
            for (section in listOf("Incident overview", "Timeline", "Key findings", "Potential concerns",
                "Supporting evidence", "Uncertainties", "Suggested documentation", "Powered by Adaption AI")) assertTrue(text.contains(section))
            assertEquals(retrieved, text.contains("Retrieval-assisted analysis"))
            assertTrue(text.contains("Please stop following me."))
            assertFalse(text.contains("UNSUPPORTED OLD PROSE"))
        }
    }

    @Test fun legacyProseIsNotPromotedToValidatedEvidence() {
        val old = item().let { it.copy(analysis = it.analysis!!.copy(report = it.analysis.report!!.copy(groundedReport = null))) }
        assertTrue(activityReportPresentation(old).claims.isEmpty())
        assertFalse(activityReportPresentation(old).overview.contains("UNSUPPORTED"))
    }
    @Test fun busStopAndNegatedFollowingDoNotGenerateConcernTopics() {
        val fixture = item()
        for (text in listOf("I was at a bus stop.", "Nobody was following me.")) {
        val claim = ActivityGroundedClaim("reported", text, "note", text, null)
        val report = fixture.analysis!!.report!!.copy(groundedReport = ActivityGroundedReport(listOf(claim), true))
        val view = activityReportPresentation(fixture.copy(analysis = fixture.analysis.copy(report = report)))
        assertTrue(view.concerns.isEmpty())
        assertFalse(view.overview.contains("centres on"))
        }
    }

}
