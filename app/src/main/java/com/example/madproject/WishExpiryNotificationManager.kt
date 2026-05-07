package com.example.madproject

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import kotlin.random.Random

class WishExpiryNotificationManager(private val context: Context) {
    
    companion object {
        private const val CHANNEL_ID = "wish_expiry_channel"
        private const val CHANNEL_NAME = "Wish Expiry Notifications"
        private const val TAG = "ExpiryNotificationMgr"
        const val ACTION_EXTEND = "com.example.madproject.ACTION_EXTEND"
        const val ACTION_REVOKE = "com.example.madproject.ACTION_REVOKE"
        const val EXTRA_WISH_ID = "wish_id"
        const val EXTRA_CHILD_NAME = "child_name"
        const val EXTRA_ORPHANAGE_NAME = "orphanage_name"
        const val EXTRA_DESCRIPTION = "description"
    }

    init {
        createNotificationChannel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val importance = NotificationManager.IMPORTANCE_DEFAULT
            val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, importance)
            channel.description = "Notifications for wishes about to expire"
            
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
            Log.d(TAG, "Notification channel created")
        }
    }

    fun showExpiryNotification(wishId: String, childName: String, orphanageName: String, description: String) {
        Log.d(TAG, "Showing expiry notification for wish $wishId")
        
        val notificationId = Random.nextInt(1000, 9999)
        
        // Content intent: Open My Contributions page
        val contentIntent = Intent(context, VolunteerContributionsActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            0,
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Create intent for YES action (extend)
        val extendIntent = Intent(context, WishExpiryNotificationReceiver::class.java).apply {
            action = ACTION_EXTEND
            putExtra(EXTRA_WISH_ID, wishId)
            putExtra(EXTRA_CHILD_NAME, childName)
            putExtra(EXTRA_ORPHANAGE_NAME, orphanageName)
            putExtra(EXTRA_DESCRIPTION, description)
        }
        val extendPendingIntent = PendingIntent.getBroadcast(
            context,
            wishId.hashCode() + 1,
            extendIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Create intent for NO action (revoke)
        val revokeIntent = Intent(context, WishExpiryNotificationReceiver::class.java).apply {
            action = ACTION_REVOKE
            putExtra(EXTRA_WISH_ID, wishId)
            putExtra(EXTRA_CHILD_NAME, childName)
            putExtra(EXTRA_ORPHANAGE_NAME, orphanageName)
            putExtra(EXTRA_DESCRIPTION, description)
        }
        val revokePendingIntent = PendingIntent.getBroadcast(
            context,
            wishId.hashCode() + 2,
            revokeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Your accepted wish is expiring soon.")
            .setContentText("Wish for $childName is about to expire. Tap to view details.")
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText("Child: $childName\nWish: $description\nOrphanage: $orphanageName\n\nExtend by 4 days?"))
            .setContentIntent(contentPendingIntent)
            .addAction(android.R.drawable.ic_menu_view, "YES (Extend)", extendPendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "NO", revokePendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(notificationId, notification)
        
        Log.d(TAG, "Notification shown with ID: $notificationId for wish $wishId")
    }
}
