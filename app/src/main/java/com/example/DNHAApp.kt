package com.example

import android.app.Application
import android.content.Context
import com.example.data.cloud.CloudSyncManager
import com.example.data.local.AppDatabase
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

        @Volatile
        private var cloudSyncManagerInstance: CloudSyncManager? = null

        fun getCloudSyncManager(context: Context): CloudSyncManager {
            return cloudSyncManagerInstance ?: synchronized(this) {
                cloudSyncManagerInstance ?: run {
                    val appCtx = context.applicationContext
                    val db = AppDatabase.getInstance(appCtx)
                    CloudSyncManager(
                        context = appCtx,
                        vehicleDao = db.vehicleDao(),
                        userDao = db.userDao(),
                        transportHelpDeskDao = db.transportHelpDeskDao(),
                        teamMemberDao = db.teamMemberDao()
                    ).also { cloudSyncManagerInstance = it }
                }
            }
        }
    }
}
