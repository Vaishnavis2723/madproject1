package com.example.madproject

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query

class FirestoreRepository {

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private val wishesCollection = db.collection("wishes")
    private val contributionsCollection = db.collection("contributions")
    private val usersCollection = db.collection("users")

    fun addWish(wish: Wish, onResult: (Boolean, String?) -> Unit) {
        val docRef = wishesCollection.document()
        val wishWithId = wish.copy(
            wishId = docRef.id,
            status = "available"
        )

        docRef.set(wishWithId)
            .addOnSuccessListener {
                onResult(true, "Wish added successfully")
            }
            .addOnFailureListener { e ->
                onResult(false, e.localizedMessage)
            }
    }

    fun getAvailableWishes(category: String?, onUpdate: (List<Wish>) -> Unit): ListenerRegistration {
        var query = wishesCollection.whereEqualTo("status", "available")
        
        if (!category.isNullOrEmpty()) {
            val normalizedCategory = category.trim().lowercase()
            query = query.whereEqualTo("category", normalizedCategory)
        }

        return query.addSnapshotListener { snapshots, error ->
            if (error != null) {
                Log.e("FirestoreRepository", "Error fetching available wishes", error)
                return@addSnapshotListener
            }

            val wishes = snapshots?.mapNotNull { doc ->
                try {
                    val wish = doc.toObject(Wish::class.java)
                    wish.copy(wishId = doc.id, category = wish.category.trim().lowercase())
                } catch (e: Exception) {
                    Log.e("FirestoreRepository", "Failed to deserialize wish", e)
                    null
                }
            } ?: emptyList()
            
            onUpdate(wishes)
        }
    }

    fun acceptWish(wishId: String, contributionType: String, onResult: (Boolean, String?, String?) -> Unit) {
        val currentUserId = auth.currentUser?.uid ?: return onResult(false, "User not logged in", null)
        val wishRef = wishesCollection.document(wishId)

        wishRef.get().addOnSuccessListener { document ->
            if (!document.exists()) {
                onResult(false, "Wish not found", null)
                return@addOnSuccessListener
            }

            val wish = document.toObject(Wish::class.java)
            if (wish == null || wish.status != "available") {
                onResult(false, "Wish is no longer available", null)
                return@addOnSuccessListener
            }

            val staffId = wish.createdBy
            val currentTime = System.currentTimeMillis()
            val expiryDate = currentTime + (10L * 24 * 60 * 60 * 1000)

            usersCollection.document(currentUserId).get().addOnSuccessListener { userDoc ->
                val volunteerName = userDoc.getString("name") ?: "Volunteer"

                val batch = db.batch()

                batch.update(wishRef, mapOf(
                    "status" to "assigned",
                    "assignedVolunteerId" to currentUserId,
                    "expiryDate" to expiryDate,
                    "lastMessageTime" to currentTime // Initialize for sorting
                ))

                val contributionRef = contributionsCollection.document()
                val contribution = Contribution(
                    contributionId = contributionRef.id,
                    wishId = wishId,
                    volunteerId = currentUserId,
                    volunteerName = volunteerName,
                    childName = wish.childName,
                    orphanageName = wish.orphanageName,
                    category = wish.category,
                    staffId = staffId,
                    contributionType = contributionType,
                    status = "active",
                    expiryDate = expiryDate,
                    acceptedAt = currentTime,
                    extensionUsed = false
                )
                batch.set(contributionRef, contribution)

                batch.commit()
                    .addOnSuccessListener {
                        onResult(true, "Wish accepted successfully", staffId)
                    }
                    .addOnFailureListener { e ->
                        onResult(false, e.localizedMessage, null)
                    }
            }
        }.addOnFailureListener { e ->
            onResult(false, e.localizedMessage, null)
        }
    }

    fun markAsReceived(wishId: String, onResult: (Boolean, String?) -> Unit) {
        val wishRef = wishesCollection.document(wishId)
        
        contributionsCollection.whereEqualTo("wishId", wishId).get()
            .addOnSuccessListener { contributionSnapshots ->
                val batch = db.batch()
                batch.update(wishRef, "status", "delivered")
                for (doc in contributionSnapshots) {
                    batch.update(doc.reference, "status", "delivered")
                }
                
                batch.commit()
                    .addOnSuccessListener {
                        onResult(true, "Successfully marked as done 🎉")
                    }
                    .addOnFailureListener { e ->
                        onResult(false, e.localizedMessage)
                    }
            }
            .addOnFailureListener { e ->
                onResult(false, e.localizedMessage)
            }
    }

    fun getMyContributions(onUpdate: (List<Contribution>) -> Unit): ListenerRegistration {
        val currentUserId = auth.currentUser?.uid ?: ""
        return contributionsCollection
            .whereEqualTo("volunteerId", currentUserId)
            .addSnapshotListener { snapshots, error ->
                if (error != null) {
                    Log.e("FirestoreRepository", "Error fetching contributions", error)
                    return@addSnapshotListener
                }
                val list = snapshots?.mapNotNull { it.toObject(Contribution::class.java) } ?: emptyList()
                onUpdate(list)
            }
    }

    fun getVolunteerActiveWishes(onUpdate: (List<Wish>) -> Unit): ListenerRegistration {
        val currentUserId = auth.currentUser?.uid ?: ""
        return wishesCollection
            .whereEqualTo("assignedVolunteerId", currentUserId)
            .whereEqualTo("status", "assigned")
            .addSnapshotListener { snapshots, error ->
                if (error != null) {
                    Log.e("FirestoreRepository", "Error fetching volunteer active wishes", error)
                    return@addSnapshotListener
                }
                val list = snapshots?.mapNotNull { doc ->
                    try {
                        val wish = doc.toObject(Wish::class.java)
                        wish.wishId = doc.id
                        wish
                    } catch (e: Exception) {
                        null
                    }
                } ?: emptyList()
                
                // WhatsApp-style sorting: Latest message or latest creation first
                val sortedList = list.sortedByDescending { it.lastMessageTime ?: it.createdAt }
                onUpdate(sortedList)
            }
    }

    fun extendContribution(contributionId: String, newExpiryDate: Long, onResult: (Boolean) -> Unit) {
        contributionsCollection.document(contributionId).update(
            "expiryDate", newExpiryDate,
            "extensionUsed", true
        ).addOnSuccessListener {
            onResult(true)
        }.addOnFailureListener {
            onResult(false)
        }
    }

    fun expireContribution(contributionId: String, wishId: String, onResult: (Boolean) -> Unit) {
        val batch = db.batch()
        batch.update(contributionsCollection.document(contributionId), "status", "expired")
        batch.update(wishesCollection.document(wishId), mapOf(
            "status" to "available",
            "assignedVolunteerId" to null,
            "expiryDate" to null
        ))
        batch.commit().addOnSuccessListener {
            onResult(true)
        }.addOnFailureListener {
            onResult(false)
        }
    }

    fun listenToUserDetails(userId: String, onUpdate: (User?) -> Unit): ListenerRegistration? {
        if (userId.isEmpty()) return null
        return usersCollection.document(userId).addSnapshotListener { snapshot, error ->
            if (error != null) {
                Log.e("FirestoreRepository", "Error listening to user", error)
                return@addSnapshotListener
            }
            onUpdate(snapshot?.toObject(User::class.java))
        }
    }

    fun getStaffDetails(staffId: String, onResult: (User?) -> Unit) {
        if (staffId.isEmpty()) {
            onResult(null)
            return
        }
        usersCollection.document(staffId).get()
            .addOnSuccessListener { doc ->
                onResult(doc.toObject(User::class.java))
            }
            .addOnFailureListener {
                onResult(null)
            }
    }

    fun getStaffMobile(staffId: String, onResult: (String?) -> Unit) {
        if (staffId.isEmpty()) {
            onResult(null)
            return
        }
        usersCollection.document(staffId).get()
            .addOnSuccessListener { doc ->
                onResult(doc.getString("mobile"))
            }
            .addOnFailureListener {
                onResult(null)
            }
    }

    fun sendMessage(wishId: String, message: Message, onResult: (Boolean) -> Unit) {
        val wishRef = wishesCollection.document(wishId)
        val msgRef = wishRef.collection("messages").document()
        val messageWithId = message.copy(messageId = msgRef.id)
        
        val batch = db.batch()
        batch.set(msgRef, messageWithId)
        batch.update(wishRef, mapOf(
            "lastMessage" to message.messageText,
            "lastMessageTime" to message.timestamp,
            "lastMessageSenderId" to message.senderId
        ))
        
        batch.commit()
            .addOnSuccessListener { 
                onResult(true) 
            }
            .addOnFailureListener { e -> 
                Log.e("CHAT_DEBUG", "Firestore FAILURE", e)
                onResult(false) 
            }
    }

    fun listenForMessages(wishId: String, onUpdate: (List<Message>) -> Unit): ListenerRegistration {
        return wishesCollection.document(wishId).collection("messages")
            .orderBy("timestamp", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshots, error ->
                if (error != null) {
                    return@addSnapshotListener
                }
                val messages = snapshots?.mapNotNull { it.toObject(Message::class.java) } ?: emptyList()
                onUpdate(messages)
            }
    }

    fun getStaffActiveWishes(onUpdate: (List<Wish>) -> Unit): ListenerRegistration {
        val currentUserId = auth.currentUser?.uid ?: ""
        
        return wishesCollection
            .whereEqualTo("createdBy", currentUserId)
            .addSnapshotListener { snapshots, error ->
                if (error != null) {
                    Log.e("STAFF_ACTIVE", "Snapshot error: ${error.message}", error)
                    return@addSnapshotListener
                }

                val list = snapshots?.mapNotNull { doc ->
                    try {
                        val wish = doc.toObject(Wish::class.java)
                        wish.wishId = doc.id
                        
                        // ✅ FILTERING RULE: status == "assigned" OR volunteerId != null
                        // We also exclude "delivered" to ensure it's truly "Active"
                        val isAccepted = (wish.status == "assigned" || !wish.assignedVolunteerId.isNullOrEmpty()) 
                                         && wish.status != "delivered"
                        
                        if (isAccepted) {
                            Log.d("STAFF_ACTIVE", "Wish Loaded -> ID: ${wish.wishId}, Status: ${wish.status}")
                            wish
                        } else {
                            null
                        }
                    } catch (e: Exception) {
                        Log.e("STAFF_ACTIVE", "Error parsing wish: ${doc.id}", e)
                        null
                    }
                } ?: emptyList()

                Log.d("STAFF_ACTIVE", "Total fetched wishes: ${list.size}")
                
                // Sorting: Latest message/update first
                val sortedList = list.sortedByDescending { it.lastMessageTime ?: it.createdAt }
                onUpdate(sortedList)
            }
    }

    fun updateFcmToken(token: String) {
        val userId = auth.currentUser?.uid ?: return
        usersCollection.document(userId).update("fcmToken", token)
    }

    fun getActiveHelpingCount(volunteerId: String, onUpdate: (Int) -> Unit): ListenerRegistration {
        return contributionsCollection
            .whereEqualTo("volunteerId", volunteerId)
            .whereEqualTo("status", "active")
            .addSnapshotListener { snapshots, error ->
                if (error != null) {
                    Log.e("FirestoreRepository", "Error counting active help", error)
                    return@addSnapshotListener
                }
                onUpdate(snapshots?.size() ?: 0)
            }
    }
}
