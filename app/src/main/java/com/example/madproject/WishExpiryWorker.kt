package com.example.madproject

import android.content.Context
import android.util.Log
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.google.firebase.firestore.FirebaseFirestore
import java.util.concurrent.CountDownLatch

class WishExpiryWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    private val db = FirebaseFirestore.getInstance()
    private val TAG = "WishExpiryWorker"

    override fun doWork(): Result {
        return try {
            Log.d(TAG, "WishExpiryWorker started")
            
            val currentTime = System.currentTimeMillis()
            val countDownLatch = CountDownLatch(1)
            var result = Result.success()

            db.collection("wishes")
                .whereEqualTo("status", "assigned")
                .get()
                .addOnSuccessListener { snapshot ->
                    Log.d(TAG, "Fetched ${snapshot.documents.size} assigned wishes")
                    
                    for (doc in snapshot.documents) {
                        val wish = doc.toObject(Wish::class.java)
                        if (wish != null) {
                            val expiryDate = wish.expiryDate ?: continue
                            val timeUntilExpiry = expiryDate - currentTime
                            val oneDayInMs = 24 * 60 * 60 * 1000L

                            Log.d(TAG, "Wish ${wish.wishId}: expiryDate=$expiryDate, currentTime=$currentTime, timeUntilExpiry=$timeUntilExpiry")

                            // Check if expiry is within the next 1 day
                            if (timeUntilExpiry <= oneDayInMs && timeUntilExpiry > 0) {
                                Log.d(TAG, "Wish ${wish.wishId} expiring soon - showing notification")
                                showExpiryNotification(
                                    wish.wishId ?: "",
                                    wish.childName,
                                    wish.orphanageName,
                                    wish.description
                                )
                            } else if (timeUntilExpiry <= 0) {
                                Log.d(TAG, "Wish ${wish.wishId} has already expired - auto-reverting")
                                revertWishToAvailable(wish.wishId ?: "")
                            }
                        }
                    }
                    
                    countDownLatch.countDown()
                }
                .addOnFailureListener { e ->
                    Log.e(TAG, "Error fetching wishes", e)
                    countDownLatch.countDown()
                    result = Result.retry()
                }

            // Wait for the async operation to complete
            try {
                countDownLatch.await()
            } catch (e: InterruptedException) {
                Log.e(TAG, "Interrupted while waiting for Firestore operation", e)
                return Result.retry()
            }

            Log.d(TAG, "WishExpiryWorker completed successfully")
            result
        } catch (e: Exception) {
            Log.e(TAG, "Error in WishExpiryWorker", e)
            Result.retry()
        }
    }

    private fun showExpiryNotification(wishId: String, childName: String, orphanageName: String, description: String) {
        Log.d(TAG, "Showing notification for wish $wishId")
        
        val notificationManager = WishExpiryNotificationManager(applicationContext)
        notificationManager.showExpiryNotification(
            wishId = wishId,
            childName = childName,
            orphanageName = orphanageName,
            description = description
        )
    }

    private fun revertWishToAvailable(wishId: String) {
        Log.d(TAG, "Reverting wish $wishId to available status")
        
        val batch = db.batch()
        val wishRef = db.collection("wishes").document(wishId)

        // Update wish status to available
        batch.update(wishRef, mapOf(
            "status" to "available",
            "assignedVolunteerId" to null,
            "expiryDate" to null
        ))

        // Delete corresponding contribution
        db.collection("contributions")
            .whereEqualTo("wishId", wishId)
            .get()
            .addOnSuccessListener { snapshot ->
                for (doc in snapshot.documents) {
                    batch.delete(doc.reference)
                }

                batch.commit()
                    .addOnSuccessListener {
                        Log.d(TAG, "Successfully reverted wish $wishId to available")
                    }
                    .addOnFailureListener { e ->
                        Log.e(TAG, "Error reverting wish $wishId", e)
                    }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error fetching contributions for wish $wishId", e)
            }
    }
}

