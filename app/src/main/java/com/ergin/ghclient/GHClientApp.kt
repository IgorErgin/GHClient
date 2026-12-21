package com.ergin.ghclient

import android.app.Application
import com.ergin.ghclient.upload.UploadQueue
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class GHClientApp : Application() {
    // Initialize the application queue even when the upload screen is closed.
    @Inject internal lateinit var uploadQueue: UploadQueue
}
