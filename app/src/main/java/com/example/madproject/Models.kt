package com.example.madproject

data class User(
    val uid: String? = null,
    val email: String = "",
    val role: String = "", // "Staff" or "volunteer"
    val name: String = "",
    val mobile: String = "",
    var orphanageName: String? = null,
    var address: String? = null,
    var isVerified: Boolean = false
)

data class Wish(
    var wishId: String? = null,
    val description: String = "",
    val childName: String = "",
    val orphanageName: String = "",
    var category: String = "toys", // toys, books, stationery, clothes, sports
    val createdBy: String = "", // Staff userId
    val status: String = "available",
    val assignedVolunteerId: String? = null,
    val expiryDate: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val lastMessage: String? = null,
    val lastMessageTime: Long? = null,
    val lastMessageSenderId: String? = null
)

data class Contribution(
    var contributionId: String? = null,
    val wishId: String = "",
    val volunteerId: String = "",
    val volunteerName: String = "",
    val childName: String = "",
    val orphanageName: String = "",
    val category: String = "",
    val staffId: String = "",
    val contributionType: String = "", // "online" or "offline"
    val status: String = "active", // "active", "expired", "delivered"
    val deliveryStatus: String = "Not Sent",
    val acceptedAt: Long = System.currentTimeMillis(),
    val expiryDate: Long = 0,
    val extensionUsed: Boolean = false
)

data class Message(
    var messageId: String = "",
    val senderId: String = "",
    val receiverId: String = "",
    val senderRole: String = "",
    val wishId: String = "",
    val messageText: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

object UserManager {
    var currentUser: User? = null
    
    fun logout() {
        currentUser = null
    }
}

object WishManager {
    fun getActiveWishesCount(orphanageName: String?, wishes: List<Wish>): Int {
        return wishes.count { 
            it.orphanageName == orphanageName && 
            (it.status == "assigned" || it.status == "in_progress") 
        }
    }

    fun getDeliveredCount(orphanageName: String?, wishes: List<Wish>): Int {
        return wishes.count { it.orphanageName == orphanageName && it.status == "delivered" }
    }
}