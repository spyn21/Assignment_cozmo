package com.fieldcapture

import android.app.Application
import android.app.Activity
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.fieldcapture.capture.CaptureQualityAnalyzer
import com.fieldcapture.data.ConfidenceValue
import com.fieldcapture.data.DamageFields
import com.fieldcapture.data.InspectionExtractor
import com.fieldcapture.data.JobRecord
import com.fieldcapture.data.LineItemDraft
import com.fieldcapture.data.NameplateFields
import com.fieldcapture.data.Observation
import com.fieldcapture.data.OutboxStore
import com.fieldcapture.data.OutboxSyncWorker
import com.fieldcapture.data.StructuredNote
import com.fieldcapture.data.WearablesSessionController
import com.fieldcapture.domain.DamageSignal
import com.fieldcapture.domain.LineItemCatalog
import com.fieldcapture.domain.VoiceCommand
import com.fieldcapture.domain.VoiceCommandParser
import com.meta.wearable.dat.core.types.Permission
import com.meta.wearable.dat.core.Wearables
import java.time.Instant
import java.util.UUID
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class CaptureUiState(
    val status: String = "Ready. Enable Mock Device Kit to begin without glasses.",
    val isMockEnabled: Boolean = false,
    val isCapturing: Boolean = false,
    val pendingCount: Int = 0,
    val phoneMicListening: Boolean = false,
    val lastTranscript: String = "",
    val lastQualityFlags: List<String> = emptyList(),
    val activeCaptureLabel: String? = null,
    val jobJson: String = "",
    val lineItems: List<LineItemDraft> = emptyList(),
)

class FieldCaptureViewModel(application: Application) : AndroidViewModel(application) {
    private val store = OutboxStore(application)
    private val extractor = InspectionExtractor()
    private val json = Json { prettyPrint = true; encodeDefaults = true }
    private var job: JobRecord = store.pendingRecords().lastOrNull()
        ?.takeIf { it.status == "draft" }
        ?: store.newJob()
    private var pendingCapture: VoiceCommand? = null
    private val _state = MutableStateFlow(CaptureUiState(pendingCount = store.pendingCount()))
    val state: StateFlow<CaptureUiState> = _state.asStateFlow()

    private val wearables = WearablesSessionController(
        context = application,
        scope = viewModelScope,
        onState = ::setStatus,
        onTranscript = ::onTranscript,
        onMockModeChanged = { enabled -> _state.value = _state.value.copy(isMockEnabled = enabled) },
    )

    init {
        publishJob()
        if (wearables.isMockEnabled) {
            _state.value = _state.value.copy(isMockEnabled = true)
        }
        viewModelScope.launch {
            Wearables.registrationState.collect { registration ->
                setStatus("DAT registration: ${registration.name.lowercase()}.")
            }
        }
    }

    fun enableMockDevice() = wearables.enableMockDevice()

    fun registerApp(activity: Activity) {
        try {
            Wearables.startRegistration(activity)
            setStatus("Complete the app registration in Meta AI, then return here.")
        } catch (error: Exception) {
            setStatus("Could not start DAT registration: ${error.message ?: error.javaClass.simpleName}")
        }
    }

    fun reportStatus(message: String) = setStatus(message)

    fun setPhoneMicListening(listening: Boolean) {
        _state.value = _state.value.copy(phoneMicListening = listening)
    }

    fun startSession(permissionGranted: suspend (Permission) -> Boolean) = wearables.start(permissionGranted)

    fun pauseSession() = wearables.pause()

    fun resumeSession() = wearables.resume()

    fun stopSession() = wearables.stop()

    fun submitCommand(text: String) = onTranscript(text)

    fun onTranscript(transcript: String) {
        val trimmed = transcript.trim()
        _state.value = _state.value.copy(lastTranscript = trimmed)
        when (val command = VoiceCommandParser.parse(trimmed)) {
            VoiceCommand.Nameplate -> beginCapture(command, "nameplate")
            is VoiceCommand.Damage -> beginCapture(command, "damage: ${command.room}, ${command.surface}")
            is VoiceCommand.DamageNeedsDetails -> setStatus("Please specify both room and surface.")
            is VoiceCommand.Note -> addNote(command.text)
            VoiceCommand.Retake -> {
                val previous = pendingCapture
                if (previous == null) setStatus("Nothing to retake. Say a capture command first.")
                else beginCapture(previous, "retaking capture")
            }
            VoiceCommand.Empty -> setStatus("Please repeat the command.")
            VoiceCommand.Unrecognized ->
                setStatus("Please say capture nameplate, capture damage, or note followed by your note.")
        }
    }

    fun capture(command: VoiceCommand) {
        beginCapture(command, "capturing")
    }

    private fun beginCapture(command: VoiceCommand, label: String) {
        if (_state.value.isCapturing) {
            setStatus("A capture is already in progress.")
            return
        }
        pendingCapture = command
        _state.value = _state.value.copy(isCapturing = true, activeCaptureLabel = label, lastQualityFlags = emptyList())
        viewModelScope.launch {
            try {
                val bitmap = wearables.capturePhoto()
                val quality = CaptureQualityAnalyzer.analyze(bitmap)
                if (!quality.accepted) {
                    _state.value = _state.value.copy(
                        isCapturing = false,
                        activeCaptureLabel = null,
                        lastQualityFlags = quality.flags,
                    )
                    setStatus("Retake before moving on: ${quality.flags.joinToString()}. Center the subject, hold still, and add light.")
                    return@launch
                }

                val evidence = store.updateEvidenceQuality(store.saveEvidence(bitmap), quality)
                val observation = when (command) {
                    VoiceCommand.Nameplate -> Observation(
                        id = UUID.randomUUID().toString(),
                        kind = "nameplate",
                        createdAt = Instant.now().toString(),
                        evidenceId = evidence.id,
                        nameplate = extractor.readNameplate(bitmap),
                    )
                    is VoiceCommand.Damage -> Observation(
                        id = UUID.randomUUID().toString(),
                        kind = "damage",
                        createdAt = Instant.now().toString(),
                        evidenceId = evidence.id,
                        damage = DamageFields(
                            room = ConfidenceValue(command.room, 0.96, "voice_command"),
                            surface = ConfidenceValue(command.surface, 0.94, "voice_command"),
                            damageType = ConfidenceValue("unclassified", 0.05, "no_visual_classifier"),
                            roughSizeSqFt = ConfidenceValue(),
                            visibleAreaPercent = ConfidenceValue(),
                        ),
                    )
                    else -> error("Only photo capture commands can start a camera capture.")
                }
                val additions = if (command is VoiceCommand.Damage) {
                    LineItemCatalog.draft(
                        DamageSignal(
                            description = "unclassified",
                            evidenceId = evidence.id,
                            confidence = 0.2,
                        ),
                    )
                } else emptyList()
                job = job.copy(
                    observations = job.observations + observation,
                    evidence = job.evidence + evidence,
                    draftLineItems = mergeLineItems(job.draftLineItems, additions),
                )
                persist()
                _state.value = _state.value.copy(
                    isCapturing = false,
                    activeCaptureLabel = null,
                    lastQualityFlags = emptyList(),
                )
                setStatus(
                    if (command == VoiceCommand.Nameplate) {
                        "Nameplate captured. OCR results are a draft; verify every field."
                    } else {
                        "Damage evidence saved. Describe the damage with “note: …” to classify it; physical size stays unknown without a scale."
                    },
                )
            } catch (error: Exception) {
                Log.e(TAG, "Capture or extraction failed", error)
                _state.value = _state.value.copy(isCapturing = false, activeCaptureLabel = null)
                setStatus("Capture failed: ${error.message ?: error.javaClass.simpleName}. The session remains available to retry.")
            }
        }
    }

    private fun addNote(text: String) {
        val normalized = text.trim()
        if (normalized.isEmpty()) {
            setStatus("Note was empty.")
            return
        }
        val lower = normalized.lowercase()
        val room = ROOM_NAMES.firstOrNull { it in lower }
        val surface = SURFACES.firstOrNull { it in lower }
        val action = ACTION_WORDS.firstOrNull { it in lower }
        val area = parseAreaSqFt(normalized)
        val note = StructuredNote(
            text = normalized,
            room = room?.let { ConfidenceValue(it, 0.80, "technician_note") } ?: ConfidenceValue(),
            surface = surface?.let { ConfidenceValue(it, 0.80, "technician_note") } ?: ConfidenceValue(),
            observation = ConfidenceValue(normalized, 0.88, "technician_note"),
            action = action?.let { ConfidenceValue(it, 0.72, "technician_note") } ?: ConfidenceValue(),
        )
        val noteObservation = Observation(
            id = UUID.randomUUID().toString(),
            kind = "note",
            createdAt = Instant.now().toString(),
            note = note,
        )
        val newestDamageIndex = job.observations.indexOfLast { it.damage != null }
        val observations = job.observations.toMutableList()
        val additions = if (newestDamageIndex >= 0) {
            val previous = observations[newestDamageIndex]
            val oldDamage = checkNotNull(previous.damage)
            val damageType = damageTypeFor(lower)
            if (damageType != null) {
                observations[newestDamageIndex] = previous.copy(
                    damage = oldDamage.copy(
                        damageType = ConfidenceValue(damageType, 0.82, "technician_note"),
                        roughSizeSqFt = area?.let {
                            ConfidenceValue(String.format(Locale.US, "%.1f", it), 0.70, "technician_note_dimensions")
                        }
                            ?: oldDamage.roughSizeSqFt,
                    ),
                )
            }
            if (damageType != null) {
                LineItemCatalog.draft(
                    DamageSignal(
                        description = lower,
                        evidenceId = previous.evidenceId.orEmpty(),
                        confidence = 0.68,
                        areaSqFt = area,
                    ),
                )
            } else emptyList()
        } else emptyList()
        job = job.copy(
            observations = observations + noteObservation,
            draftLineItems = mergeLineItems(job.draftLineItems, additions),
        )
        persist()
        setStatus("Note saved on this device. Draft fields and line items require back-office review.")
    }

    private fun persist() {
        store.save(job)
        _state.value = _state.value.copy(pendingCount = store.pendingCount())
        publishJob()
        enqueueSync()
    }

    private fun publishJob() {
        _state.value = _state.value.copy(
            jobJson = json.encodeToString(job),
            lineItems = job.draftLineItems,
            pendingCount = store.pendingCount(),
        )
    }

    private fun enqueueSync() {
        if (store.syncUrl().isBlank()) return
        val request = OneTimeWorkRequestBuilder<OutboxSyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(getApplication()).enqueueUniqueWork(
            SYNC_WORK_NAME,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request,
        )
    }

    private fun mergeLineItems(current: List<LineItemDraft>, additions: List<LineItemDraft>): List<LineItemDraft> {
        val replacedEvidence = additions.flatMap(LineItemDraft::evidenceIds).toSet()
        return current.filterNot { item -> item.evidenceIds.any(replacedEvidence::contains) } + additions
    }

    private fun setStatus(message: String) {
        _state.value = _state.value.copy(status = message)
    }

    override fun onCleared() {
        extractor.close()
        wearables.stop()
        super.onCleared()
    }

    private companion object {
        const val TAG = "FieldCapture"
        const val SYNC_WORK_NAME = "fieldcapture-outbox-sync"
        val ROOM_NAMES = listOf("kitchen", "bathroom", "bedroom", "basement", "attic", "laundry", "hallway", "garage")
        val SURFACES = listOf("north wall", "south wall", "east wall", "west wall", "wall", "ceiling", "subfloor", "floor", "cabinet", "baseboard")
        val ACTION_WORDS = listOf("remove", "dry", "replace", "inspect", "contain", "repair")
        val AREA_DIMENSIONS = Regex(
            """(\d+(?:\.\d+)?)\s*(?:ft|feet|foot)?\s*(?:x|by)\s*(\d+(?:\.\d+)?)\s*(?:ft|feet|foot)\b""",
            RegexOption.IGNORE_CASE,
        )

        fun parseAreaSqFt(text: String): Double? =
            AREA_DIMENSIONS.find(text)?.let { match ->
                (match.groupValues[1].toDouble() * match.groupValues[2].toDouble())
            }

        fun damageTypeFor(text: String): String? = when {
            "mold" in text || "mould" in text -> "suspected_microbial_growth"
            "stain" in text || "discolor" in text || "water mark" in text -> "water_staining"
            "soft" in text || "swollen" in text -> "material_softening_or_swelling"
            "wet" in text || "damp" in text || "leak" in text -> "wet_material"
            "crack" in text -> "cracking"
            else -> null
        }
    }
}
