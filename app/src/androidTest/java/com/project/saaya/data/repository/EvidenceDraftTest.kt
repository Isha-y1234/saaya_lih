package com.project.saaya.data.repository

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.project.saaya.data.auth.SessionManager
import com.project.saaya.data.local.EncryptedAuthSessionStore
import com.project.saaya.data.remote.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class EvidenceDraftTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun api(): ActivityEvidenceApi {
        val store = EncryptedAuthSessionStore(context)
        val session = requireNotNull(store.read()) { "Normal test-account sign-in required" }
        val sessions = SessionManager(store).apply { activate(session) }
        return TrustedCircleDependencies.createRetrofit(sessions).create(ActivityEvidenceApi::class.java)
    }
    private fun photo(repository: ActivityEvidenceRepository, id: String): ActivityCapture {
        val file = repository.media(id, "photo")
        val bitmap = Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.rgb(120, 170, 180))
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bitmap.recycle()
        return ActivityCapture(id, "photo", "2026-12-04T12:01:00Z", fileSize = file.length())
    }

    @Test fun autosaveReopenAndRemovePreserveOtherAttachments() = kotlinx.coroutines.runBlocking {
        val id = UUID.randomUUID().toString()
        val owner = "synthetic-draft-$id"
        val api = api()
        val repository = ActivityEvidenceRepository(context, owner, api)
        val note = ActivityCapture(id, "note", "2026-12-04T12:00:00Z", "Synthetic draft")
        repository.saveComposer(note)
        val first = photo(repository, UUID.randomUUID().toString())
        val second = photo(repository, UUID.randomUUID().toString())
        repository.attach(id, first)
        repository.attach(id, second)
        repository.saveComposer(note.copy(details = "Synthetic edited note"))
        val restored = ActivityEvidenceRepository(context, owner, api).pending().single()
        assertEquals("Synthetic edited note", restored.capture.details)
        assertEquals(listOf(first, second), restored.attachments)
        assertFalse(restored.queued)
        repository.removeAttachment(id, first)
        assertFalse(repository.media(first.requestId, first.kind).exists())
        assertTrue(repository.media(second.requestId, second.kind).exists())
        assertEquals(listOf(second), repository.pending().single().attachments)
        repository.discard(note)
        assertTrue(repository.pending().isEmpty())
        assertFalse(repository.media(second.requestId, second.kind).exists())
        Unit
    }

    @Test fun liveCombinedDraftKeepsGroundingAndLabelsUnavailableMedia() = kotlinx.coroutines.runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("saayaLiveDraftTest") == "true")
        assertTrue(com.project.saaya.BuildConfig.DEBUG && com.project.saaya.BuildConfig.LOCAL_EMULATOR_BACKEND)
        val session = requireNotNull(EncryptedAuthSessionStore(context).read())
        val repository = ActivityEvidenceRepository(context, session.user.id, api())
        val id = UUID.randomUUID().toString()
        val note = ActivityCapture(id, "note", "2026-12-04T12:00:00Z",
            "Synthetic combined draft test. Ek person mere peeche chal raha tha. Maine kaha please distance maintain karo.")
        repository.saveComposer(note)
        val attachment = photo(repository, UUID.randomUUID().toString())
        repository.attach(id, attachment)
        var result = repository.pending().first { it.capture.requestId == id }.item()
        repository.analyze(result, "adaption", {}) { result = it }
        assertTrue(result.analysis?.state in setOf("COMPLETE", "PARTIAL"))
        assertTrue(repository.media(attachment.requestId, attachment.kind).exists())
        val report = requireNotNull(result.analysis?.report)
        assertEquals("Adaption", report.provider)
        assertEquals("validated_extractive", report.analysisMetadata?.validationStatus)
        assertTrue(report.groundedReport!!.claims.filter { it.sourceId == "note" }.all {
            it.category == "reported" && note.details.contains(it.quote) && it.text == it.quote
        })
        assertTrue(report.sourceManifest!!.any { it.sourceId == "source-01" && it.captureId == attachment.requestId && it.capturedAt == attachment.capturedAt })
        val mediaOk = result.analysis!!.stages.any { it.status == "ok" }
        if (!mediaOk) {
            assertEquals("PARTIAL", result.analysis!!.state)
            assertTrue(report.uncertainties.any { it.contains("media coverage is unavailable") })
            assertTrue(report.groundedReport.claims.all { it.sourceId == "note" })
        }
        repository.publish(id)
        assertEquals(listOf(attachment), repository.pending().first { it.capture.requestId == id }.item().attachments)
        val file = java.io.File(context.cacheDir, "combined-draft-test.pdf")
        file.outputStream().use { ActivityAiReport.write(result, it) }
        assertTrue(file.length() > 1000)
        android.util.Log.i("SaayaDraftTest", "Live combined draft passed; mediaProcessed=$mediaOk; validation=${report.analysisMetadata?.validationStatus}; retrieval=${report.analysisMetadata?.retrievalUsed}")
        Unit
    }
}
