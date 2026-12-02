package com.example.offlinevoiceassistant

import android.app.Application
import android.util.Log
import com.example.offlinevoiceassistant.model.ModelManager
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.*

@HiltAndroidApp
class OfflineVoiceAssistantApp : Application() {
    
    override fun onCreate() {
        super.onCreate()
        
        // 1️⃣ Global Exception Handler to capture hidden crashes
        try {
            val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                Log.e("GLOBAL_CRASH", "App crashed on thread: ${thread.name}", throwable)
                
                // 🚀 DIAGNOSTIC UI: Last-ditch effort to tell the user WHY the app is not responding
                try {
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        android.widget.Toast.makeText(this, "Fatal: ${throwable.localizedMessage}\nCheck Logcat for 'GLOBAL_CRASH'", android.widget.Toast.LENGTH_LONG).show()
                    }
                } catch (_: Exception) {}

                defaultHandler?.uncaughtException(thread, throwable)
            }
        } catch (e: Exception) {
            Log.e("GLOBAL_DEBUG", "Silently failed to set global handler", e)
        }
        
        createNotificationChannel()

        // 🛑 ZERO-LOAD HARDENING: Remove aggressive model loading from boot.
        // We let the ViewModel handle this lazily to prevent Startup ANRs.
        Log.i("APP_BOOT", "Talky Translate: Global init stage - CLEAN")
    }

    private fun createNotificationChannel() {
        val name = "Model Downloads"
        val descriptionText = "Notifications for speech model downloads"
        val importance = android.app.NotificationManager.IMPORTANCE_LOW
        val channel = android.app.NotificationChannel("model_download_channel", name, importance).apply {
            description = descriptionText
        }
        val notificationManager = getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        notificationManager.createNotificationChannel(channel)
    }

}

