package com.fieldcapture.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.meta.wearable.dat.camera.addCamera
import com.meta.wearable.dat.camera.types.PhotoData
import com.meta.wearable.dat.camera.types.StreamConfiguration
import com.meta.wearable.dat.camera.types.StreamState
import com.meta.wearable.dat.camera.types.VideoQuality
import com.meta.wearable.dat.core.Wearables
import com.meta.wearable.dat.core.selectors.AutoDeviceSelector
import com.meta.wearable.dat.core.session.DeviceSession
import com.meta.wearable.dat.core.session.DeviceSessionState
import com.meta.wearable.dat.core.types.Permission
import com.meta.wearable.dat.core.types.PermissionStatus
import com.meta.wearable.dat.mockdevice.MockDeviceKit
import com.meta.wearable.dat.mockdevice.api.GlassesModel
import com.meta.wearable.dat.mockdevice.api.MockDeviceKitConfig
import com.meta.wearable.dat.mockdevice.api.camera.CameraFacing
import com.meta.wearable.dat.speech.addSpeech
import com.meta.wearable.dat.speech.types.SpeechError
import com.meta.wearable.dat.speech.types.SpeechState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

class WearablesSessionController(
    context: Context,
    private val scope: CoroutineScope,
    private val onState: (String) -> Unit,
    private val onTranscript: (String) -> Unit,
    private val onMockModeChanged: (Boolean) -> Unit,
) {
    private val appContext = context.applicationContext
    private val mockKit = MockDeviceKit.getInstance(appContext)
    private var session: DeviceSession? = null
    private var camera: com.meta.wearable.dat.camera.Camera? = null
    private var stateJob: Job? = null
    private var userRequestedStop = false
    private var reconnectAttempt = 0

    val isMockEnabled: Boolean get() = mockKit.isEnabled

    fun enableMockDevice() {
        try {
            if (!mockKit.isEnabled) {
                mockKit.enable(
                    MockDeviceKitConfig(
                        initiallyRegistered = true,
                        initialPermissionsGranted = true,
                    ),
                )
            }
            mockKit.pairGlasses(GlassesModel.RAYBAN_META).fold(
                onSuccess = { glasses ->
                    glasses.powerOn()
                    glasses.unfold()
                    glasses.don()
                    glasses.services.camera.setCameraFeed(CameraFacing.BACK)
                    onMockModeChanged(true)
                    onState("Mock glasses paired. Rear phone camera is the simulated feed.")
                },
                onFailure = { error, _ -> onState("Mock pairing failed: ${error.description}") },
            )
        } catch (error: Exception) {
            onState("Mock Device Kit failed: ${error.message ?: error.javaClass.simpleName}")
        }
    }

    fun start(permissionGranted: suspend (Permission) -> Boolean) {
        if (session != null) {
            onState("A device session is already active.")
            return
        }
        userRequestedStop = false
        reconnectAttempt = 0
        scope.launch {
            if (!permissionGranted(Permission.CAMERA)) {
                onState("DAT camera permission was not granted; session not started.")
                return@launch
            }
            val microphoneGranted =
                if (isMockEnabled) false else permissionGranted(Permission.MICROPHONE)
            openSession(microphoneGranted)
        }
    }

    fun pause() {
        val active = session
        if (active == null) onState("No session to pause.") else active.pause()
    }

    fun resume() {
        val active = session
        if (active == null) onState("No session to resume.") else active.resume()
    }

    fun stop() {
        userRequestedStop = true
        stateJob?.cancel()
        stateJob = null
        camera?.stop()
        camera = null
        session?.stop()
        session = null
        onState("Session stopped. Captures already saved on this device are preserved.")
    }

    suspend fun capturePhoto(): Bitmap {
        val activeCamera = camera ?: error("Camera is not streaming yet.")
        val result = activeCamera.stream.capturePhoto()
        return result.fold(
            onSuccess = { photo ->
                when (photo) {
                    is PhotoData.Bitmap -> photo.bitmap
                    is PhotoData.HEIC -> {
                        val buffer = photo.data.asReadOnlyBuffer()
                        buffer.rewind()
                        val bytes = ByteArray(buffer.remaining())
                        buffer.get(bytes)
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            ?: error("Could not decode the captured HEIC image.")
                    }
                }
            },
            onFailure = { error, _ -> throw IllegalStateException(error.description) },
        )
    }

    private suspend fun openSession(microphoneGranted: Boolean) {
        if (userRequestedStop) return
        onState("Connecting to glasses…")
        val result = Wearables.createSession(AutoDeviceSelector())
        val created = result.getOrNull()
        if (created == null) {
            val error = result.errorOrNull()
            onState("Could not create DAT session: ${error?.description ?: "unknown SDK error"}")
            return
        }
        session = created
        stateJob?.cancel()
        stateJob = scope.launch {
            var wasStarted = false
            launch {
                created.errors.collect { error ->
                    onState("DAT session error: ${error.description}")
                }
            }
            created.state.collect { state ->
                when (state) {
                    DeviceSessionState.STARTED -> {
                        wasStarted = true
                        reconnectAttempt = 0
                        onState("Session active. Starting camera…")
                        attachCapabilities(created, microphoneGranted)
                    }
                    DeviceSessionState.PAUSED -> onState("Session paused by device. Resume when ready.")
                    DeviceSessionState.STOPPED -> {
                        camera = null
                        session = null
                        if (wasStarted && !userRequestedStop && reconnectAttempt < MAX_RECONNECTS) {
                            reconnectAttempt++
                            val waitSeconds = 1L shl (reconnectAttempt - 1)
                            onState("Glasses disconnected. Reconnecting in ${waitSeconds}s…")
                            delay(waitSeconds * 1_000)
                            openSession(microphoneGranted)
                        } else if (wasStarted && !userRequestedStop) {
                            onState("Reconnect limit reached. Your saved captures are safe; start a new session to retry.")
                        }
                    }
                    else -> onState("DAT session: ${state.name.lowercase()}")
                }
            }
        }
        created.start()
    }

    private fun attachCapabilities(active: DeviceSession, microphoneGranted: Boolean) {
        if (camera != null || session !== active) return
        active.addCamera(
            StreamConfiguration(videoQuality = VideoQuality.LOW, frameRate = 7),
        ).onSuccess { addedCamera ->
            camera = addedCamera
            scope.launch {
                addedCamera.stream.state.collect { state ->
                    if (state == StreamState.STREAMING) {
                        onState("Camera streaming. Speak a capture command or use the controls.")
                    } else if (state == StreamState.PAUSED) {
                        onState("Camera paused by device; waiting for it to resume.")
                    }
                }
            }
            addedCamera.stream.start().onFailure { error, _ ->
                onState("Camera stream failed: ${error.description}")
            }
        }.onFailure { error, _ ->
            onState("Could not attach the DAT camera: ${error.description}")
        }

        if (!isMockEnabled && microphoneGranted) {
            active.addSpeech().onSuccess { speech ->
                scope.launch {
                    speech.transcriptions.collect { result ->
                        if (result?.isFinal == true) onTranscript(result.text)
                    }
                }
                scope.launch {
                    speech.errors.collect { error ->
                        if (error != null) {
                            onState(
                                if (error == SpeechError.UNAVAILABLE) {
                                    "Glasses speech unavailable; use the phone microphone."
                                } else {
                                    "DAT speech error: ${error.description}"
                                },
                            )
                        }
                    }
                }
                scope.launch {
                    var wasStarted = false
                    speech.state.collect { state ->
                        if (state == SpeechState.STARTED) wasStarted = true
                        else if (state == SpeechState.STOPPED && wasStarted) {
                            onState("Glasses speech stopped.")
                        }
                    }
                }
                speech.start().onFailure { error, _ ->
                    onState("Glasses speech could not start: ${error.description}")
                }
            }.onFailure { error, _ ->
                onState("Glasses speech unavailable: ${error.description}. Use the phone microphone.")
            }
        } else if (isMockEnabled) {
            onState("Mock feed has no glasses audio; use the phone microphone for voice commands.")
        }
    }

    private companion object {
        const val MAX_RECONNECTS = 3
    }
}
