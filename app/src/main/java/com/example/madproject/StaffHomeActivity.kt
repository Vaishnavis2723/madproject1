package com.example.madproject

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.card.MaterialCardView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

class StaffHomeActivity : AppCompatActivity() {
    private lateinit var db: FirebaseFirestore
    private lateinit var auth: FirebaseAuth
    private var activeWishesListener: ListenerRegistration? = null
    private var deliveredWishesListener: ListenerRegistration? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_staff_home)

        db = FirebaseFirestore.getInstance()
        auth = FirebaseAuth.getInstance()
        val user = UserManager.currentUser
        
        if (user == null || auth.currentUser == null) {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }

        val nameTv = findViewById<TextView>(R.id.staff_name_tv)
        val orgTv = findViewById<TextView>(R.id.org_name_tv)
        val verificationCard = findViewById<MaterialCardView>(R.id.verification_pending_card)
        val verifyNowBtn = findViewById<TextView>(R.id.verify_now_btn)

        nameTv.text = "Hi, ${user.name}"
        orgTv.text = user.orphanageName ?: "Happy Home Orphanage"
        
        if (!user.isVerified) {
            verificationCard.visibility = View.VISIBLE
        } else {
            verificationCard.visibility = View.GONE
            orgTv.text = "${user.orphanageName} ✅"
        }

        startRealTimeStats()

        verifyNowBtn.setOnClickListener {
            startActivity(Intent(this, StaffVerificationActivity::class.java))
        }

        findViewById<Button>(R.id.add_wish_btn).setOnClickListener {
            startActivity(Intent(this, AddWishActivity::class.java))
        }

        findViewById<MaterialCardView>(R.id.active_wishes_card).setOnClickListener {
            startActivity(Intent(this, StaffActiveWishesActivity::class.java))
        }

        findViewById<MaterialCardView>(R.id.post_update_card).setOnClickListener {
            startActivity(Intent(this, PostCreationActivity::class.java))
        }

        findViewById<BottomNavigationView>(R.id.bottom_nav).setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_profile -> {
                    startActivity(Intent(this, ProfileActivity::class.java))
                    true
                }
                R.id.nav_messages -> {
                    startActivity(Intent(this, ChatActivity::class.java))
                    true
                }
                R.id.nav_home -> true
                else -> false
            }
        }
    }

    private fun startRealTimeStats() {
        val currentUserId = auth.currentUser?.uid ?: return
        val activeCountTv = findViewById<TextView>(R.id.active_wishes_count_tv)
        val deliveredCountTv = findViewById<TextView>(R.id.delivered_count_tv)

        // Remove existing listeners if any
        activeWishesListener?.remove()
        deliveredWishesListener?.remove()

        // Real-time listener for "Active Wishes" (available or assigned) created by this staff
        activeWishesListener = db.collection("wishes")
            .whereEqualTo("createdBy", currentUserId)
            .whereIn("status", listOf("available", "assigned"))
            .addSnapshotListener { snapshots, error ->
                if (error != null) {
                    Log.e("StaffHome", "Error fetching active wishes", error)
                    activeCountTv.text = "0"
                    return@addSnapshotListener
                }
                activeCountTv.text = (snapshots?.size() ?: 0).toString()
            }

        // Real-time listener for "Delivered Wishes" created by this staff
        deliveredWishesListener = db.collection("wishes")
            .whereEqualTo("createdBy", currentUserId)
            .whereEqualTo("status", "delivered")
            .addSnapshotListener { snapshots, error ->
                if (error != null) {
                    Log.e("StaffHome", "Error fetching delivered wishes", error)
                    deliveredCountTv.text = "0"
                    return@addSnapshotListener
                }
                deliveredCountTv.text = (snapshots?.size() ?: 0).toString()
            }
    }

    override fun onResume() {
        super.onResume()
        val user = UserManager.currentUser
        val verificationCard = findViewById<MaterialCardView>(R.id.verification_pending_card)
        val orgTv = findViewById<TextView>(R.id.org_name_tv)
        
        user?.let {
            if (it.isVerified) {
                verificationCard.visibility = View.GONE
                orgTv.text = "${it.orphanageName} ✅"
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        activeWishesListener?.remove()
        deliveredWishesListener?.remove()
    }
}