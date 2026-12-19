package com.example

import android.app.Application
import com.google.firebase.FirebaseApp

class DNHAApp : Application() {

    override fun onCreate() {
        super.onCreate()
        instance = this
        try {
            FirebaseApp.initializeApp(this)
        } catch (e: Exception) {
            // Firebase initialized automatically via Google Services or skipped gracefully
        }
    }

    companion object {
        var instance: DNHAApp? = null
            private set
    }
}
