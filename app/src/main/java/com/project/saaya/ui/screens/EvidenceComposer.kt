package com.project.saaya.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.project.saaya.data.remote.ActivityCapture

@Composable
internal fun EvidenceComposer(
    note: String, attachments: List<ActivityCapture>, saveMessage: String, editable: Boolean, noteEditable: Boolean,
    busy: Boolean, recording: Boolean, consent: Boolean, ready: Boolean, error: String?,
    progress: String?, hasLocation: Boolean, onNote: (String) -> Unit, onConsent: (Boolean) -> Unit,
    onPhoto: () -> Unit, onVideo: () -> Unit, onAudio: () -> Unit,
    onPreview: (ActivityCapture) -> Unit, onRemove: (ActivityCapture) -> Unit,
    onLocation: () -> Unit, onRetry: () -> Unit, onGenerate: () -> Unit, onClose: () -> Unit
) {
    Dialog(onDismissRequest = { if (!recording) onClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        Surface(Modifier.fillMaxSize().systemBarsPadding(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Your evidence", style = MaterialTheme.typography.headlineSmall)
                        Text(saveMessage, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(enabled = !recording, onClick = onClose) { Text("Done") }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("Start with what you remember. Add anything else you already have, at your own pace.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(value = note, onValueChange = { onNote(it.take(2000)) }, enabled = noteEditable && !busy && !recording,
                        modifier = Modifier.fillMaxWidth(), minLines = 4, maxLines = 10,
                        label = { Text("What happened?") }, placeholder = { Text("A note, a detail, or something you noticed…") },
                        shape = MaterialTheme.shapes.large)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip(onClick = onPhoto, enabled = editable && !busy && !recording && attachments.size < 4,
                            label = { Text("Photo") }, leadingIcon = { Icon(Icons.Outlined.CameraAlt, null, Modifier.size(18.dp)) })
                        AssistChip(onClick = onVideo, enabled = editable && !busy && !recording && attachments.size < 4,
                            label = { Text("Video") }, leadingIcon = { Icon(Icons.Outlined.Videocam, null, Modifier.size(18.dp)) })
                        AssistChip(onClick = onAudio, enabled = !busy && (recording || editable && attachments.size < 4),
                            label = { Text(if (recording) "Stop" else "Audio") }, leadingIcon = { Icon(if (recording) Icons.Outlined.Stop else Icons.Outlined.Mic, null, Modifier.size(18.dp)) })
                    }
                    if (recording) Text("Recording audio… Tap Stop when you’re finished.", color = MaterialTheme.colorScheme.primary)
                    if (attachments.isNotEmpty()) Text("Attachments · ${attachments.size}/4", style = MaterialTheme.typography.titleSmall)
                    attachments.forEachIndexed { index, capture ->
                        OutlinedCard(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("${capture.kind.replaceFirstChar { it.titlecase() }} ${index + 1}", style = MaterialTheme.typography.titleSmall)
                                Text(displayTime(capture.capturedAt), style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Row {
                                    TextButton(enabled = !busy && !recording, onClick = { onPreview(capture) }) { Text("Preview") }
                                    TextButton(enabled = editable && !busy && !recording, onClick = { onRemove(capture) }) { Text("Remove") }
                                }
                            }
                        }
                    }
                    TextButton(enabled = editable && !busy && !recording, onClick = onLocation) {
                        Icon(Icons.Outlined.LocationOn, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (hasLocation) "Remove location" else "Add location · optional")
                    }
                    if (!editable && !busy) Text(if (noteEditable) "Your attachments are kept unchanged. You can still add detail to your note." else "Your evidence is kept unchanged while this analysis is pending.", style = MaterialTheme.typography.bodySmall)
                    error?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (!ready) TextButton(enabled = !busy, onClick = onRetry) { Text("Retry connection") }
                    }
                    Row(verticalAlignment = Alignment.Top) {
                        Checkbox(checked = consent, onCheckedChange = onConsent, enabled = ready && !busy && !recording)
                        Text(if (attachments.isEmpty()) "Allow Adaption AI to analyse this note as reported evidence."
                            else "Allow Cloudflare to process the attached media and Adaption AI to prepare a source-grounded report.",
                            Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodySmall)
                    }
                    Text("Originals stay on this phone. No analysis starts until you choose Generate AI Report.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                }
                Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    progress?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    Button(onClick = onGenerate, enabled = ready && consent && !busy && !recording && (note.isNotBlank() || attachments.isNotEmpty()),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = MaterialTheme.shapes.large) {
                        Text(if (busy) "Preparing your report…" else "Generate AI Report")
                    }
                }
            }
        }
    }
}
