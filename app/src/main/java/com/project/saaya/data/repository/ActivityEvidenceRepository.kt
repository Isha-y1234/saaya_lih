package com.project.saaya.data.repository

import android.content.Context
import androidx.core.util.AtomicFile
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.project.saaya.data.remote.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import android.util.Base64
import retrofit2.HttpException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal fun activityExtension(kind: String): String = when (kind) {
    "photo" -> "jpg"
    "video" -> "mp4"
    "audio" -> "wav"
    else -> error("Unsupported media")
}

internal class ActivityEvidenceRepository(context: Context, owner: String, val api: ActivityEvidenceApi) {
    private val local = File(context.noBackupFilesDir, "activity/$owner").apply { mkdirs() }
    private val cache = File(context.cacheDir, "activity-view/$owner").apply { mkdirs() }
    private val gson = Gson()
    private val transfer = EvidenceTransfer()
    private val draftMutex = Mutex()

    fun media(id: String, kind: String) = File(local, "$id.${activityExtension(kind)}")
    private fun journal(id: String) = AtomicFile(File(local, "$id.json"))
    private fun attempt(id: String) = File(local, "$id.upload")
    // Legacy journals used queued to distinguish saved evidence from an unfinished details dialog.
    data class Entry(val capture: ActivityCapture, val queued: Boolean, val analysis: ActivityAnalysis? = null,
        val attachments: List<ActivityCapture>? = null) {
        fun item(): ActivityItem = capture.run {
            ActivityItem(requestId, requestId, kind, capturedAt, details, latitude, longitude, fileSize,
                when (kind) { "photo" -> "image/jpeg"; "audio" -> "audio/wav"; "video" -> "video/mp4"; else -> null },
                analysis, attachments = attachments)
        }
    }

    private fun read(id: String): Entry? = try {
        decodeActivityJournal(journal(id).readFully().decodeToString(), gson)
    } catch (_: Exception) { null }

    suspend fun pending(): List<Entry> = withContext(Dispatchers.IO) {
        local.listFiles().orEmpty().filter { it.extension == "json" }.mapNotNull { read(it.nameWithoutExtension) }
            .sortedByDescending { it.capture.capturedAt }
    }

    suspend fun save(capture: ActivityCapture, queued: Boolean = false) = withContext(Dispatchers.IO) {
        draftMutex.withLock {
            val previous = read(capture.requestId)
            write(previous?.copy(capture = capture, queued = queued) ?: Entry(capture, queued))
        }
    }

    suspend fun saveComposer(capture: ActivityCapture) = withContext(Dispatchers.IO) {
        draftMutex.withLock {
            val previous = read(capture.requestId)
            // Once analysis begins, retain its frozen input and source references.
            val analysis = previous?.analysis
            if (analysis == null || analysis.state == "PAUSED" && analysis.report == null)
                write(previous?.copy(capture = capture) ?: Entry(capture, false))
        }
    }

    suspend fun attach(rootId: String, capture: ActivityCapture) = withContext(Dispatchers.IO) {
        draftMutex.withLock {
            val entry = requireNotNull(read(rootId))
            check(entry.analysis == null && entry.attachments.orEmpty().size < 4)
            check(entry.attachments.orEmpty().none { it.requestId == capture.requestId })
            write(entry.copy(attachments = entry.attachments.orEmpty() + capture))
        }
    }

    suspend fun removeAttachment(rootId: String, capture: ActivityCapture) = withContext(Dispatchers.IO) {
        draftMutex.withLock {
            val entry = requireNotNull(read(rootId))
            check(entry.analysis == null)
            write(entry.copy(attachments = entry.attachments.orEmpty().filterNot { it.requestId == capture.requestId }))
            media(capture.requestId, capture.kind).delete()
        }
    }

    suspend fun publish(id: String) = withContext(Dispatchers.IO) {
        draftMutex.withLock { write(requireNotNull(read(id)).copy(queued = true)) }
    }

    private fun write(entry: Entry) {
        val target = journal(entry.capture.requestId)
        val stream = target.startWrite()
        try {
            stream.write(gson.toJson(entry).encodeToByteArray())
            target.finishWrite(stream)
        } catch (error: Exception) {
            target.failWrite(stream)
            throw error
        }
    }

    suspend fun discard(capture: ActivityCapture) = withContext(Dispatchers.IO) {
        read(capture.requestId)?.attachments.orEmpty().forEach { media(it.requestId, it.kind).delete() }
        journal(capture.requestId).delete()
        attempt(capture.requestId).delete()
        if (capture.kind != "note") media(capture.requestId, capture.kind).delete()
    }

    suspend fun preview(item: ActivityItem): File = withContext(Dispatchers.IO) {
        if (item.id == item.requestId) {
            val original = media(item.requestId, item.kind)
            check(original.isFile && original.length() == item.fileSize) { "Local original unavailable" }
            return@withContext original
        }
        val grant = api.download(item.id)
        val target = File(cache, "${item.id}.${activityExtension(item.kind)}")
        if (!target.exists() || target.length() != item.fileSize) {
            transfer.download(grant.downloadUrl, target, item.fileSize)
            check(target.length() == item.fileSize)
        }
        target
    }

    suspend fun clearPreview(item: ActivityItem) = withContext(Dispatchers.IO) {
        if (item.kind != "note") File(cache, "${item.id}.${activityExtension(item.kind)}").delete()
    }

    suspend fun analyze(item: ActivityItem, provider: String, progress: (String) -> Unit, updated: suspend (ActivityItem) -> Unit) {
        val entry = withContext(Dispatchers.IO) { read(item.requestId) } ?: importLegacy(item)
        if (!entry.attachments.isNullOrEmpty()) {
            analyzeCombined(entry, progress, updated)
            return
        }
        var job = entry.analysis?.takeUnless { it.state == "FAILED" }
            ?: ActivityAnalysis("READY", emptyList(), emptyList(), null, null)
        val reuseFindings = job.report != null
        var phase = "Cloudflare media preparation"
        suspend fun checkpoint(state: String, reason: String? = null, report: ActivityReport? = job.report) {
            job = job.copy(state = state, reason = reason, report = report)
            val next = entry.copy(analysis = job)
            withContext(Dispatchers.IO) { write(next) }
            updated(next.item())
        }
        val directory = File(cache, "derived-${entry.capture.requestId}")
        checkpoint("READY")
        try {
            val assets = if (item.kind == "note" || reuseFindings) emptyList() else {
                progress("Preparing media on this phone…")
                val audio = api.config().audioEnabled
                if (item.kind == "audio" && !audio) {
                    checkpoint("PAUSED", "Cloudflare WAV transcription is awaiting verification.")
                    return
                }
                val original = preview(entry.item())
                withContext(Dispatchers.IO) {
                    if (item.kind == "audio") listOf(DerivedAsset(original, "audio", 0))
                    else AnalysisPreprocessor().prepare(original, directory, 3, audio)
                }
            }
            for ((index, asset) in assets.withIndex()) {
                val previous = job.stages.indexOfFirst { it.kind == asset.kind && it.offsetMs == asset.offsetMs }
                if (previous >= 0 && job.stages[previous].status != "unavailable") continue
                progress("Analysing media ${index + 1} of ${assets.size}…")
                val encoded = withContext(Dispatchers.IO) {
                    check(asset.file.length() in 1..1_000_000)
                    Base64.encodeToString(asset.file.readBytes(), Base64.NO_WRAP)
                }
                phase = if (asset.kind == "audio") "Cloudflare Whisper" else "Cloudflare Vision"
                val result = api.analyzeLocal(LocalActivityTask(asset.kind, consent = true, media = encoded))
                if (result.status in setOf("retry", "quota")) {
                    checkpoint("PAUSED", "$phase: ${result.reason ?: "Retry later."}")
                    return
                }
                val stage = ActivityStage(asset.kind, result.status, result.reason, asset.offsetMs, null,
                    result.result?.let { gson.fromJson(it, ActivityStageResult::class.java) })
                val stages = job.stages.toMutableList()
                if (previous >= 0) stages[previous] = stage else stages.add(stage)
                job = job.copy(stages = stages)
                checkpoint("READY")
            }
            if (item.kind != "note" && job.stages.none { it.status == "ok" }) {
                val last = job.stages.lastOrNull { it.reason != null }
                val uncertain = job.stages.any { it.status == "uncertain" }
                checkpoint(if (uncertain) "UNCERTAIN" else "FAILED",
                    last?.reason ?: "Cloudflare returned no usable media findings.")
                return
            }
            phase = when (provider) {
                "checkpoint" -> "Adaption-trained SAAYA report synthesis"
                "adaption" -> "Adaption hosted report synthesis"
                else -> "Cloudflare report synthesis"
            }
            progress("Preparing your AI report…")
            fun reportContext(limit: Int) = gson.toJson(mapOf(
                "evidenceId" to entry.capture.requestId, "kind" to item.kind, "capturedAt" to item.capturedAt,
                "userDescription" to item.details.take(limit), "descriptionTruncated" to (item.details.length > limit),
                "sources" to job.stages.map { stage -> mapOf("kind" to stage.kind, "offsetMs" to stage.offsetMs,
                    "status" to stage.status, "transcript" to stage.result?.text?.take(minOf(800, limit)),
                    "observations" to stage.result?.observations.orEmpty().take(3).map { it.take(minOf(180, limit)) }) }))
            val context = reportContext(2000).takeIf { it.length <= 10000 } ?: reportContext(110)
            val result = api.analyzeLocal(LocalActivityTask("report", consent = true, context = context,
                synthesisProvider = provider, synthesisConsent = provider))
            val partial = job.stages.any { it.status != "ok" } ||
                (item.kind == "video" && job.stages.none { it.kind == "audio" && it.status == "ok" })
            val report = result.result?.takeIf { result.status == "ok" }?.let { gson.fromJson(it, ActivityReport::class.java) }
            val state = when {
                result.status == "uncertain" -> "UNCERTAIN"
                report == null -> "PAUSED"
                partial -> "PARTIAL"
                else -> "COMPLETE"
            }
            checkpoint(state, if (report != null) result.reason else "$phase: ${result.reason ?: "No valid report was returned."}",
                report ?: job.report)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: HttpException) {
            val reason = when (error.code()) {
                401 -> "Sign in again to analyse this capture."
                403 -> "Confirm consent for the selected analysis provider."
                409 -> "The selected provider is disabled or changed. Reopen Activity for the current provider settings."
                413 -> "The prepared analysis input exceeds the server limit."
                422 -> "The prepared analysis input was rejected. Your original is saved."
                429 -> "Activity analysis is busy or its daily allowance is exhausted. Try again later."
                503 -> activityUnavailableReason(gson, error)
                else -> "The server could not complete analysis. Your original is saved."
            }
            checkpoint("PAUSED", "$phase: $reason")
        } catch (error: Exception) {
            checkpoint("PAUSED", "$phase could not continue. The original is still saved. Try again when the service is reachable.")
        } finally {
            withContext(Dispatchers.IO + kotlinx.coroutines.NonCancellable) { directory.deleteRecursively() }
        }
    }

    private suspend fun analyzeCombined(entry: Entry, progress: (String) -> Unit, updated: suspend (ActivityItem) -> Unit) {
        var job = entry.analysis ?: ActivityAnalysis("READY", emptyList(), emptyList(), null, null)
        if (job.state == "UNCERTAIN") return
        suspend fun checkpoint(state: String, reason: String? = null, report: ActivityReport? = job.report) {
            job = job.copy(state = state, reason = reason, report = report)
            val next = entry.copy(analysis = job)
            withContext(Dispatchers.IO) { write(next) }
            updated(next.item())
        }
        checkpoint("READY")
        val directory = File(cache, "combined-${entry.capture.requestId}")
        try {
            val config = api.config()
            check(config.synthesisProvider == "adaption")
            for (plan in combinedEvidencePlan(entry.attachments.orEmpty(), config.audioEnabled)) {
                val capture = plan.capture
                val existing = job.stages.filter { it.captureId == capture.requestId }
                if (existing.isNotEmpty() && existing.none { it.status in setOf("unavailable", "retry", "quota") }) continue
                progress("Preparing ${capture.kind}…")
                val stages = mutableListOf<ActivityStage>()
                try {
                    if (capture.kind == "audio" && !config.audioEnabled) error("Audio transcription is not enabled")
                    val original = media(capture.requestId, capture.kind)
                    val assets = withContext(Dispatchers.IO) {
                        if (capture.kind == "audio") listOf(DerivedAsset(original, "audio", 0))
                        else AnalysisPreprocessor().prepare(original, File(directory, capture.requestId), plan.frames, plan.audio)
                    }
                    for (asset in assets) {
                        val prior = existing.firstOrNull { it.kind == asset.kind && it.offsetMs == asset.offsetMs }
                        if (prior != null && prior.status !in setOf("unavailable", "retry", "quota")) { stages += prior; continue }
                        progress("Reading ${capture.kind} evidence…")
                        val encoded = withContext(Dispatchers.IO) { Base64.encodeToString(asset.file.readBytes(), Base64.NO_WRAP) }
                        val result = try {
                            api.analyzeLocal(LocalActivityTask(asset.kind, consent = true, media = encoded))
                        } catch (_: java.io.IOException) {
                            LocalActivityResult("uncertain", "The media request could not be confirmed. It will not be repeated automatically.", null)
                        }
                        stages += ActivityStage(asset.kind, result.status, result.reason, asset.offsetMs, null,
                            result.result?.let { gson.fromJson(it, ActivityStageResult::class.java) }, capture.requestId)
                        // Persist each completed call before moving on; never replay uncertain calls.
                        job = job.copy(stages = job.stages.filterNot { it.captureId == capture.requestId } + stages)
                        checkpoint("READY")
                    }
                } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                catch (error: HttpException) {
                    if (error.code() in setOf(401, 403)) throw error
                    stages += ActivityStage(if (capture.kind == "audio") "audio" else "frame", "unavailable",
                        "This attachment could not be processed. The original is saved.", null, null, null, capture.requestId)
                } catch (_: Exception) {
                    stages += ActivityStage(if (capture.kind == "audio") "audio" else "frame", "unavailable",
                        "This attachment could not be processed. The original is saved.", null, null, null, capture.requestId)
                }
                job = job.copy(stages = job.stages.filterNot { it.captureId == capture.requestId } + stages)
                checkpoint("READY")
            }
            if (entry.capture.details.isBlank() && job.stages.none { it.status == "ok" }) {
                checkpoint("PAUSED", "Media processing is unavailable. Your attachments are saved. You can add a note, or retry when the service is available.")
                return
            }
            // Same existing context/route/consent contract; source IDs follow this stable stage order.
            val kind = if (entry.attachments.orEmpty().any { it.kind == "video" }) "video"
                else if (entry.attachments.orEmpty().any { it.kind == "audio" }) "audio" else "photo"
            fun context(limit: Int) = gson.toJson(mapOf("evidenceId" to entry.capture.requestId, "kind" to kind,
                "capturedAt" to entry.capture.capturedAt, "userDescription" to entry.capture.details.take(limit),
                "sources" to job.stages.map { stage -> mapOf("kind" to stage.kind, "offsetMs" to stage.offsetMs,
                    "status" to stage.status, "transcript" to stage.result?.text?.take(minOf(800, limit)),
                    "observations" to stage.result?.observations.orEmpty().take(3).map { it.take(minOf(180, limit)) }) }))
            val payload = context(2000).takeIf { it.length <= 10000 } ?: context(110)
            progress("Preparing your evidence report…")
            val result = api.analyzeLocal(LocalActivityTask("report", true, context = payload,
                synthesisProvider = "adaption", synthesisConsent = "adaption"))
            val manifest = listOf(ActivitySourceReference("note", entry.capture.requestId, "note", entry.capture.capturedAt, null)) +
                job.stages.mapIndexedNotNull { index, stage ->
                    val capture = entry.attachments.orEmpty().firstOrNull { it.requestId == stage.captureId }
                    capture?.let { ActivitySourceReference("source-%02d".format(index + 1), it.requestId, it.kind, it.capturedAt, stage.offsetMs) }
                }
            val partial = job.stages.any { it.status != "ok" } || entry.attachments.orEmpty().any { capture ->
                capture.kind == "video" && job.stages.none { it.captureId == capture.requestId && it.kind == "audio" && it.status == "ok" }
            }
            val report = result.result?.takeIf { result.status == "ok" }?.let { gson.fromJson(it, ActivityReport::class.java) }
                ?.let { it.copy(sourceManifest = manifest, uncertainties = it.uncertainties +
                    if (partial) listOf("Some media coverage is unavailable. This report uses the note and available extracted sources only.") else emptyList()) }
            checkpoint(if (result.status == "uncertain") "UNCERTAIN" else if (report == null) "PAUSED" else if (partial) "PARTIAL" else "COMPLETE",
                if (partial && report != null) "Some attachments could not be fully analysed. Originals remain saved." else result.reason, report ?: job.report)
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (error: HttpException) {
            checkpoint("PAUSED", if (error.code() in setOf(401, 403)) "Sign in again to analyse this draft."
                else "Analysis is unavailable. Your draft and attachments are saved; please retry.")
        } catch (_: Exception) { checkpoint("PAUSED", "Analysis is unavailable. Your draft and attachments are saved; please retry.") }
        finally { withContext(Dispatchers.IO + kotlinx.coroutines.NonCancellable) { directory.deleteRecursively() } }
    }

    private suspend fun importLegacy(item: ActivityItem): Entry {
        val capture = ActivityCapture(item.requestId, item.kind, item.capturedAt, item.details, item.latitude,
            item.longitude, item.fileSize)
        val source = if (item.kind == "note") null else preview(item)
        return withContext(Dispatchers.IO) {
            source?.copyTo(media(capture.requestId, capture.kind), overwrite = true)
            Entry(capture, true).also(::write)
        }
    }
}

private fun activityUnavailableReason(gson: Gson, error: HttpException): String {
    val detail = runCatching {
        val body = error.response()?.errorBody()?.string()
        gson.fromJson(body, com.google.gson.JsonObject::class.java)?.get("detail")?.asString
    }.getOrNull()
    return when (detail) {
        "Cloud analysis is not configured" -> "The Cloudflare Worker URL needs to be configured."
        "Cloud analysis free-plan setup is incomplete" -> "Cloudflare account credentials or the free-plan verification flag need attention."
        "Verified WAV transcription is disabled" -> "Cloudflare WAV transcription is awaiting verification."
        else -> "The analysis service is temporarily unavailable."
    }
}

internal fun decodeActivityJournal(json: String, gson: Gson): ActivityEvidenceRepository.Entry {
    val data = JsonParser.parseString(json).asJsonObject
    return if (data.has("capture")) gson.fromJson(data, ActivityEvidenceRepository.Entry::class.java)
    else ActivityEvidenceRepository.Entry(gson.fromJson(data, ActivityCapture::class.java), queued = true)
}
