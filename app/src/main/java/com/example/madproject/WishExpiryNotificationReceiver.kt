package com.example.madproject

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import com.google.firebase.firestore.FirebaseFirestore

class WishExpiryNotificationReceiver : BroadcastReceiver() {
    
    companion object {
        private const val TAG = "ExpiryReceiver"
    }
    
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val wishId = intent.getStringExtra(WishExpiryNotificationManager.EXTRA_WISH_ID) ?: return
        
        Log.d(TAG, "Received action: $action for wish: $wishId")
        
        when (action) {
            WishExpiryNotificationManager.ACTION_EXTEND -> {
                extendWishExpiry(context, wishId)
            }
            WishExpiryNotificationManager.ACTION_REVOKE -> {
                revokeWish(context, wishId)
            }
        }
    }

    private fun extendWishExpiry(context: Context, wishId: String) {
        val db = FirebaseFirestore.getInstance()
        
        db.collection("contributions")
            .whereEqualTo("wishId", wishId)
            .whereEqualTo("status", "active")
            .get()
            .addOnSuccessListener { snapshot ->
                if (snapshot.isEmpty) return@addOnSuccessListener
                
                val doc = snapshot.documents[0]
                val contribution = doc.toObject(Contribution::class.java) ?: return@addOnSuccessListener
                
                if (contribution.extensionUsed) {
                    Toast.makeText(context, "Extension already used for this wish", Toast.LENGTH_SHORT).show()
                    return@addOnSuccessListener
                }

                val newExpiry = contribution.expiryDate + (4L * 24 * 60 * 60 * 1000)
                val batch = db.batch()
                
                batch.update(db.collection("contributions").document(doc.id), mapOf(
                    "expiryDate" to newExpiry,
                    "extensionUsed" to true
                ))
                
                batch.update(db.collection("wishes").document(wishId), "expiryDate", newExpiry)
                
                batch.commit().addOnSuccessListener {
                    Toast.makeText(context, "Wish extended by 4 days!", Toast.LENGTH_SHORT).show()
                }
            }
    }

    private fun revokeWish(context: Context, wishId: String) {
        val db = FirebaseFirestore.getInstance()
        val batch = db.batch()
        
        db.collection("contributions")
            .whereEqualTo("wishId", wishId)
            .get()
            .addOnSuccessListener { snapshot ->
                for (doc in snapshot.documents) {
                    batch.update(doc.reference, "status", "expired")
                }
                
                batch.update(db.collection("wishes").document(wishId), mapOf(
                    "status" to "available",
                    "assignedVolunteerId" to null,
                    "expiryDate" to null
                ))
                
                batch.commit().addOnSuccessListener {
                    Toast.makeText(context, "Wish revoked and marked as expired", Toast.LENGTH_SHORT).show()
                }
            }
    }
}
