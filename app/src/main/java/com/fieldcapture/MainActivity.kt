package com.fieldcapture

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import com.fieldcapture.ui.FieldCaptureScreen
import com.meta.wearable.dat.core.Wearables
import com.meta.wearable.dat.core.types.Permission
import com.meta.wearable.dat.core.types.PermissionStatus
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class MainActivity : ComponentActivity() {
    private val viewModel: FieldCaptureViewModel by viewModels()
    private var permissionContinuation: CancellableContinuation<Boolean>? = null
    private val permissionMutex = Mutex()
    private var startMicAfterPermission = false
    private lateinit var phoneSpeechInput: PhoneSpeechInput

    private val datPermissionLauncher =
        registerForActivityResult(Wearables.RequestPermissionContract()) { result ->
            permissionContinuation?.resume(result.getOrNull() == PermissionStatus.Granted)
            permissionContinuation = null
        }

    private val mockPermissionsLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            if (
                result[Manifest.permission.CAMERA] == true &&
                    (android.os.Build.VERSION.SDK_INT < 31 ||
                        result[Manifest.permission.BLUETOOTH_CONNECT] == true)
            ) {
                viewModel.enableMockDevice()
            } else {
                viewModel.reportStatus("Mock mode needs camera and Bluetooth permission. Nothing was paired.")
            }
        }

    private val microphonePermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted && startMicAfterPermission) {
                viewModel.setPhoneMicListening(phoneSpeechInput.start())
            } else if (startMicAfterPermission) {
                viewModel.reportStatus("Microphone permission denied. Voice commands are unavailable.")
            }
            startMicAfterPermission = false
        }

    private val bluetoothPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) viewModel.registerApp(this)
            else viewModel.reportStatus("Bluetooth permission denied; DAT registration cannot continue.")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        phoneSpeechInput = PhoneSpeechInput(
            context = this,
            onFinalResult = viewModel::onTranscript,
            onStatus = viewModel::reportStatus,
        )
        setContent {
            FieldCaptureScreen(
                viewModel = viewModel,
                onPairMock = ::requestMockPermissions,
                onRegister = ::requestRegistration,
                onRequestWearablePermission = ::requestWearablePermission,
                onTogglePhoneMic = ::togglePhoneMic,
                onCopyJob = ::copyJob,
            )
        }
    }

    private fun requestMockPermissions() {
        val permissions = mutableListOf(Manifest.permission.CAMERA)
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            permissions += Manifest.permission.BLUETOOTH_CONNECT
        }
        mockPermissionsLauncher.launch(permissions.toTypedArray())
    }

    private fun requestRegistration() {
        if (
            android.os.Build.VERSION.SDK_INT >= 31 &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) !=
                    PackageManager.PERMISSION_GRANTED
        ) {
            bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
            return
        }
        viewModel.registerApp(this)
    }

    private suspend fun requestWearablePermission(permission: Permission): Boolean =
        permissionMutex.withLock {
            var status: PermissionStatus? = null
            val check = Wearables.checkPermissionStatus(permission)
            check.onSuccess { status = it }.onFailure { error, _ ->
                viewModel.reportStatus("Could not check DAT permission: ${error.description}")
            }
            if (status == PermissionStatus.Granted) return@withLock true
            suspendCancellableCoroutine { continuation ->
                permissionContinuation = continuation
                continuation.invokeOnCancellation { permissionContinuation = null }
                datPermissionLauncher.launch(permission)
            }
        }

    private fun togglePhoneMic() {
        if (viewModel.state.value.phoneMicListening) {
            phoneSpeechInput.stop()
            viewModel.setPhoneMicListening(false)
            return
        }
        startMicAfterPermission = true
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            viewModel.setPhoneMicListening(phoneSpeechInput.start())
            startMicAfterPermission = false
        } else {
            microphonePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun copyJob(value: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("FieldCapture job record", value))
        viewModel.reportStatus("Job JSON copied to clipboard.")
    }

    override fun onStop() {
        if (::phoneSpeechInput.isInitialized && viewModel.state.value.phoneMicListening) {
            phoneSpeechInput.stop()
            viewModel.setPhoneMicListening(false)
        }
        super.onStop()
    }

    override fun onDestroy() {
        if (::phoneSpeechInput.isInitialized) phoneSpeechInput.destroy()
        super.onDestroy()
    }
}
