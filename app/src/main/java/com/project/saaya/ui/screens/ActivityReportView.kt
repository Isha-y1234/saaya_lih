package com.project.saaya.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.project.saaya.data.remote.ActivityItem
import com.project.saaya.data.repository.activityReportPresentation
import com.project.saaya.data.repository.reportTime

@Composable
internal fun ActivityReportView(item: ActivityItem) {
    val view = remember(item) { activityReportPresentation(item) }
    var details by remember(item.id) { mutableStateOf(false) }
    fun references(indices: List<Int>) = indices.joinToString { "[${it + 1} · ${view.claims[it].sourceId}]" }
    @Composable fun heading(text: String) {
        Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("INCIDENT DOCUMENTATION", style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary)
        SelectionContainer { Text(view.overview, style = MaterialTheme.typography.bodyLarge) }
        if (item.analysis?.report?.provider == "Adaption") Text("Powered by Adaption AI",
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        heading("Timeline")
        Text("Times refer to each original item. Untimed entries follow the account’s order; they do not establish an exact chronology.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        view.claims.forEachIndexed { index, claim ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.width(24.dp)) {
                    Text("${index + 1}", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    Box(Modifier.padding(start = 5.dp).width(2.dp).height(42.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant))
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(claim.reportTime(), style = MaterialTheme.typography.labelMedium)
                    item.analysis?.report?.sourceManifest?.firstOrNull { it.sourceId == claim.sourceId }?.let { source ->
                        Text("${source.kind.replaceFirstChar { it.titlecase() }} · ${source.captureId.takeLast(6)} · ${displayTime(source.capturedAt)}",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(claim.text, style = MaterialTheme.typography.bodyMedium)
                    Text("${claim.category} · ${claim.sourceId}", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        heading("Key findings")
        view.findings.forEach { Text(it.text + " " + references(it.claimIndices)) }
        heading("Potential concerns")
        Text("AI-assisted reading · possible concerns, not established conclusions", style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (view.concerns.isEmpty()) Text("No specific concern can be reliably inferred from the validated extracts. This is not a safety assessment.")
        view.concerns.forEach { Text(it.text + " " + references(it.claimIndices)) }
        heading("Supporting evidence")
        view.claims.forEachIndexed { index, claim ->
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("[${index + 1}] ${claim.sourceId} · ${claim.category}", style = MaterialTheme.typography.labelMedium)
                    SelectionContainer { Text("“${claim.quote}”", style = MaterialTheme.typography.bodyMedium) }
                    Text(claim.reportTime(), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = .45f)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Uncertainties", style = MaterialTheme.typography.titleSmall)
                view.gaps.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
        }
        heading("Suggested documentation")
        view.documentation.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
        Text("AI-assisted documentation, not an independently verified legal finding. Exact source matching does not independently verify a statement.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = { details = !details }) { Text(if (details) "Hide analysis details" else "Analysis details") }
        if (details) {
            Text("Capture time (device-reported): ${item.capturedAt}\nReference: ${item.id}", style = MaterialTheme.typography.bodySmall)
            item.attachments.orEmpty().forEach { capture ->
                Text("${capture.kind.replaceFirstChar { it.titlecase() }} · ${capture.requestId.takeLast(6)} · ${displayTime(capture.capturedAt)}",
                    style = MaterialTheme.typography.bodySmall)
            }
            item.analysis?.report?.analysisMetadata?.let { meta ->
                Text("Model: ${meta.hostedModelId}\nValidation: ${meta.validationStatus}", style = MaterialTheme.typography.bodySmall)
                if (meta.retrievalUsed) Text("Retrieval-assisted analysis · ${meta.retrievedExampleCount} examples\nTraining examples are guidance, not evidence of this incident.", style = MaterialTheme.typography.bodySmall)
                meta.latencyMs?.let { Text("Inference: $it ms", style = MaterialTheme.typography.bodySmall) }
                if (meta.fallbackUsed) Text("Retrieval fallback used.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
