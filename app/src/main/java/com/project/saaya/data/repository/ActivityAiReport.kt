package com.project.saaya.data.repository

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.StaticLayout
import android.text.TextPaint
import com.project.saaya.data.remote.ActivityItem
import java.io.OutputStream
import java.util.Locale

internal fun activityCoordinates(latitude: Double?, longitude: Double?): String? =
    if (latitude != null && longitude != null)
        String.format(Locale.US, "Latitude %.6f · Longitude %.6f", latitude, longitude)
    else null

internal object ActivityAiReport {
    fun content(item: ActivityItem): List<ReportParagraph> = buildList {
        val view = activityReportPresentation(item)
        fun heading(text: String) { add(ReportParagraph(true, text)) }
        fun line(text: String) { add(ReportParagraph(false, text)) }
        heading("SAAYA · Incident documentation")
        line("Evidence: ${if (item.attachments.isNullOrEmpty()) item.kind else "Combined evidence"} · Capture time (device-reported): ${item.capturedAt}\nReference: ${item.id}")
        activityCoordinates(item.latitude, item.longitude)?.let(::line)
        if (item.analysis?.report?.provider == "Adaption") line("Powered by Adaption AI")
        else item.analysis?.report?.provider?.let { line("Analysis provider: $it") }
        heading("Incident overview · AI-assisted reading")
        line(view.overview)
        heading("Timeline")
        line("Offsets refer to each original recording. Entries without times preserve account order, not verified chronology.")
        view.claims.forEachIndexed { index, claim ->
            line("${index + 1}. ${claim.reportTime()} · ${claim.category} [${claim.sourceId}]\n${claim.text}")
        }
        heading("Key findings")
        view.findings.forEach { line(it.text + " " + it.claimIndices.joinToString { i -> "[${i + 1}]" }) }
        heading("Potential concerns · qualified interpretation")
        if (view.concerns.isEmpty()) line("No specific concern can be reliably inferred from the validated extracts. This is not a safety assessment.")
        view.concerns.forEach { line(it.text + " " + it.claimIndices.joinToString { i -> "[${i + 1}]" }) }
        heading("Supporting evidence · validated extracts")
        view.claims.forEachIndexed { index, claim ->
            val source = item.analysis?.report?.sourceManifest?.firstOrNull { it.sourceId == claim.sourceId }
            val origin = source?.let { "\nOriginal: ${it.kind} ${it.captureId} · Captured: ${it.capturedAt}" }.orEmpty()
            line("[${index + 1}] ${claim.sourceId} · ${claim.category} · ${claim.reportTime()}$origin\n“${claim.quote}”")
        }
        heading("Uncertainties")
        view.gaps.forEach(::line)
        heading("Suggested documentation")
        view.documentation.forEach(::line)
        if (!item.attachments.isNullOrEmpty()) {
            heading("Attached originals")
            item.attachments.forEach { capture -> line("${capture.kind} · ${capture.requestId}\nCaptured (device-reported): ${capture.capturedAt}") }
        }
        heading("About this report")
        line("AI-assisted documentation, not an independently verified legal finding. Source matching validates exact extracts, not the truth of a statement. No guilt, intent or risk score is determined.")
        item.analysis?.report?.analysisMetadata?.let { meta ->
            heading("Analysis details")
            line("Hosted model: ${meta.hostedModelId} · Validation: ${meta.validationStatus}")
            if (meta.retrievalUsed) line("Retrieval-assisted analysis · ${meta.retrievedExampleCount} examples. Training examples are guidance, not incident evidence.")
            meta.latencyMs?.let { line("Inference latency: $it ms") }
            if (meta.fallbackUsed) line("Retrieval fallback used; see retrieval status above.")
        }
    }

    fun write(item: ActivityItem, output: OutputStream) {
        val document = PdfDocument()
        var number = 0
        fun page(): PdfDocument.Page {
            val page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, ++number).create())
            val label = android.graphics.Paint().apply { color = Color.rgb(100, 108, 115); textSize = 9f }
            page.canvas.drawText("SAAYA  /  PRIVATE INCIDENT DOCUMENTATION", 40f, 25f, label)
            page.canvas.drawText("AI-assisted · Unverified     |     Page $number", 40f, 820f, label)
            return page
        }
        var current = page()
        var y = 44f
        val paint = TextPaint().apply { color = Color.rgb(28, 35, 45) }
        try {
            for (paragraph in content(item)) {
                if (paragraph.title && y > 730f) {
                    document.finishPage(current)
                    current = page()
                    y = 44f
                }
                paint.typeface = if (paragraph.title) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                paint.textSize = if (paragraph.title) 14f else 11f
                val layout = StaticLayout.Builder.obtain(paragraph.text, 0, paragraph.text.length, paint, 515)
                    .setLineSpacing(3f, 1f).build()
                for (line in 0 until layout.lineCount) {
                    val top = layout.getLineTop(line)
                    val height = layout.getLineBottom(line) - top
                    if (y + height > 795) {
                        document.finishPage(current)
                        current = page()
                        y = 44f
                    }
                    val canvas = current.canvas
                    canvas.save()
                    canvas.clipRect(40f, y, 555f, y + height)
                    canvas.translate(40f, y - top)
                    layout.draw(canvas)
                    canvas.restore()
                    y += height
                }
                y += 9
            }
        } catch (error: Exception) {
            document.finishPage(current)
            document.close()
            throw error
        }
        document.finishPage(current)
        try { document.writeTo(output) } finally { document.close() }
    }
}
