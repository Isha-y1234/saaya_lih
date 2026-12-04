package com.project.saaya.data.repository

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.project.saaya.data.remote.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ActivityReportPdfTest {
    @Test fun authenticatedProviderSettingsDiagnosis() = kotlinx.coroutines.runBlocking {
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("saayaSettingsDiagnosis") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = com.project.saaya.data.local.EncryptedAuthSessionStore(context)
        val saved = requireNotNull(store.read()) { "Normal Google sign-in is required" }
        val sessions = com.project.saaya.data.auth.SessionManager(store).apply { activate(saved) }
        val retrofit = com.project.saaya.data.remote.TrustedCircleDependencies.createRetrofit(sessions)
        val config = retrofit.create(ActivityEvidenceApi::class.java).config()
        android.util.Log.i("SaayaSettingsDiagnosis", "Authenticated settings: origin=${retrofit.baseUrl()}; provider=${config.synthesisProvider}")
        assertEquals("adaption", config.synthesisProvider)
        assertEquals("http://10.0.2.2:8000/", retrofit.baseUrl().toString())
        Unit
    }

    @Test fun liveAuthenticatedNoteToAdaptionReportAndPdf() = kotlinx.coroutines.runBlocking {
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("saayaLiveAdaptionTest") == "true")
        assertTrue(com.project.saaya.BuildConfig.DEBUG && com.project.saaya.BuildConfig.LOCAL_EMULATOR_BACKEND)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = com.project.saaya.data.local.EncryptedAuthSessionStore(context)
        val saved = requireNotNull(store.read()) { "Sign in normally with the emulator test account first" }
        val sessions = com.project.saaya.data.auth.SessionManager(store).apply { activate(saved) }
        val api = com.project.saaya.data.remote.TrustedCircleDependencies.createRetrofit(sessions)
            .create(ActivityEvidenceApi::class.java)
        assertEquals("adaption", api.config().synthesisProvider)
        val repository = ActivityEvidenceRepository(context, saved.user.id, api)
        val id = java.util.UUID.randomUUID().toString()
        val capture = ActivityCapture(id, "note", "2026-12-04T12:00:00Z",
            "Synthetic test only. Ek person mere peeche chal raha tha. Maine kaha please mera peecha karna band karo. Intent is unknown.")
        repository.save(capture, queued = true)
        val item = repository.pending().first { it.capture.requestId == id }.item()
        var completed = item
        repository.analyze(item, "adaption", {}) { completed = it }
        assertEquals("COMPLETE", completed.analysis?.state)
        val report = requireNotNull(completed.analysis?.report)
        assertEquals("Adaption", report.provider)
        assertEquals("validated_extractive", report.analysisMetadata?.validationStatus)
        assertTrue(report.groundedReport!!.claims.all { it.category == "reported" && it.sourceId == "note" && capture.details.contains(it.quote) })
        assertTrue(report.groundedReport.claims.isNotEmpty())
        assertTrue(completed.analysis!!.stages.isEmpty())
        val file = File(context.cacheDir, "activity-live-report.pdf")
        file.outputStream().use { ActivityAiReport.write(completed, it) }
        PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { renderer ->
            assertTrue(renderer.pageCount > 0)
            renderer.openPage(0).use { page ->
                val bitmap = Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(android.graphics.Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                File(context.cacheDir, "activity-live-report.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bitmap.recycle()
            }
        }
        android.util.Log.i("SaayaSyntheticTest", "Live note passed; retrieval=${report.analysisMetadata?.retrievalUsed}; examples=${report.analysisMetadata?.retrievedExampleCount}; validation=${report.analysisMetadata?.validationStatus}")
        Unit
    }

    @Test fun rendersHindiHinglishAndPaginatesWithoutDroppingFinalSection() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val text = "कृपया मेरा पीछा करना बंद करें। Please mera peecha karna band karo."
        val claims = (1..16).map { ActivityGroundedClaim("reported", "$text Synthetic statement $it.",
            "note", "$text Synthetic statement $it.", null) }
        val report = ActivityReport(emptyList(), emptyList(), listOf("इरादा स्पष्ट नहीं है। Intent is unknown."),
            provider = "Adaption", groundedReport = ActivityGroundedReport(claims, true))
        val item = ActivityItem("synthetic-pdf-test", "request", "note", "2026-12-04T12:00:00Z", "Synthetic only",
            null, null, 0, null, ActivityAnalysis("COMPLETE", emptyList(), emptyList(), null, report))
        val file = File(context.cacheDir, "activity-report-preview.pdf")
        file.outputStream().use { ActivityAiReport.write(item, it) }
        assertTrue(file.length() > 1000)
        assertTrue(ActivityAiReport.content(item).any { it.text.contains("not an independently verified legal finding") })
        PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { renderer ->
            assertTrue(renderer.pageCount > 1)
            for (index in listOf(0, renderer.pageCount - 1)) {
                renderer.openPage(index).use { page ->
                    val bitmap = Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(android.graphics.Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    File(context.cacheDir, "activity-report-page-$index.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    bitmap.recycle()
                }
            }
        }
    }
}
