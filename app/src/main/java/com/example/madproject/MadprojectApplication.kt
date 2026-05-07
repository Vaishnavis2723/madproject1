package com.example.madproject

import android.app.Application
import android.util.Log
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

class MadprojectApplication : Application() {

    companion object {
        private const val TAG = "MadprojectApp"
        private const val WISH_EXPIRY_WORK_NAME = "wish_expiry_work"
    }

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "Application created - initializing WorkManager")
        scheduleWishExpiryWorker()
    }

    private fun scheduleWishExpiryWorker() {
        Log.d(TAG, "Scheduling WishExpiryWorker")

        // Create a periodic work request that runs every 12 hours
        val wishExpiryWorkRequest = PeriodicWorkRequestBuilder<WishExpiryWorker>(
            12, TimeUnit.HOURS
        ).build()

        // Enqueue the work with KEEP policy to avoid duplicates
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            WISH_EXPIRY_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            wishExpiryWorkRequest
        )

        Log.d(TAG, "WishExpiryWorker scheduled to run every 12 hours")
    }
}

