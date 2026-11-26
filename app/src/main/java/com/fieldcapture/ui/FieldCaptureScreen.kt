package com.fieldcapture.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fieldcapture.FieldCaptureViewModel
import com.meta.wearable.dat.core.types.Permission

@Composable
fun FieldCaptureScreen(
    viewModel: FieldCaptureViewModel,
    onPairMock: () -> Unit,
    onRegister: () -> Unit,
    onRequestWearablePermission: suspend (Permission) -> Boolean,
    onTogglePhoneMic: () -> Unit,
    onCopyJob: (String) -> Unit,
) {
    val state by viewModel.state.collectAsState()
    var command by remember { mutableStateOf("") }
    val scroll = rememberScrollState()
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(scroll).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("FieldCapture", style = MaterialTheme.typography.headlineMedium)
                Text("Hands-free evidence capture · offline-first job drafts")
                Text(state.status, style = MaterialTheme.typography.bodyMedium)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onPairMock) { Text("Pair mock glasses") }
                    OutlinedButton(onClick = onRegister) { Text("Register glasses") }
                }
                Text(
                    if (state.isMockEnabled) {
                        "Mock feed: rear phone camera. Audio: phone mic fallback; the mock feed has no glasses audio."
                    } else {
                        "Real glasses use DAT camera and experimental on-device speech when permissions and release channel allow."
                    },
                    style = MaterialTheme.typography.bodySmall,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { viewModel.startSession(onRequestWearablePermission) }) { Text("Start walk") }
                    OutlinedButton(onClick = viewModel::pauseSession) { Text("Pause") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = viewModel::resumeSession) { Text("Resume") }
                    OutlinedButton(onClick = viewModel::stopSession) { Text("Stop") }
                }

                OutlinedButton(onClick = onTogglePhoneMic) {
                    Text(if (state.phoneMicListening) "Stop phone mic" else "Enable phone mic")
                }
                Text(
                    "Commands: “capture nameplate” · “capture damage kitchen, north wall” · “note: subfloor soft by the cabinet” · “retake”",
                    style = MaterialTheme.typography.bodySmall,
                )

                OutlinedTextField(
                    value = command,
                    onValueChange = { command = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Command (also useful for testing)") },
                    singleLine = false,
                )
                Button(
                    onClick = {
                        viewModel.submitCommand(command)
                        command = ""
                    },
                    enabled = command.isNotBlank(),
                ) { Text("Run command") }

                if (state.isCapturing) Text("Capturing ${state.activeCaptureLabel.orEmpty()}…")
                if (state.lastQualityFlags.isNotEmpty()) {
                    Text(
                        "Retake requested: ${state.lastQualityFlags.joinToString()}. Hold still, center the subject, and improve lighting.",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (state.lastTranscript.isNotBlank()) Text("Heard: ${state.lastTranscript}")
                Text("Unsent jobs on this device: ${state.pendingCount}")
                Text("Draft line items: ${state.lineItems.size}")
                state.lineItems.forEach { item ->
                    Text("${item.code} — ${item.description} · ${item.quantity} ${item.unit} · review required")
                }

                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Current job record", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(onClick = { onCopyJob(state.jobJson) }) { Text("Copy JSON") }
                }
                Text(state.jobJson, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
