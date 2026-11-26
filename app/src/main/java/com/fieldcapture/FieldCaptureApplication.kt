package com.fieldcapture

import android.app.Application
import android.util.Log
import androidx.work.Configuration
import com.meta.wearable.dat.core.Wearables

class FieldCaptureApplication : Application(), Configuration.Provider {
    override fun onCreate() {
        super.onCreate()
        Wearables.initialize(this).onFailure { error, _ ->
            Log.e(TAG, "DAT initialization failed: ${error.description}")
        }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    private companion object {
        const val TAG = "FieldCapture"
    }
}
