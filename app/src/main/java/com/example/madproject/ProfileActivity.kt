package com.example.madproject

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

class ProfileActivity : AppCompatActivity() {

    private lateinit var db: FirebaseFirestore
    private lateinit var auth: FirebaseAuth
    private val repository = FirestoreRepository()
    private var impactListener: ListenerRegistration? = null
    private var profileListener: ListenerRegistration? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_profile)

        db = FirebaseFirestore.getInstance()
        auth = FirebaseAuth.getInstance()

        val nameTv = findViewById<TextView>(R.id.user_name)
        val orgTv = findViewById<TextView>(R.id.user_role_org)
        val addressTv = findViewById<TextView>(R.id.address_tv)
        val emailTv = findViewById<TextView>(R.id.email_tv)
        val mobileTv = findViewById<TextView>(R.id.phone_tv)
        val statusBadge = findViewById<LinearLayout>(R.id.status_badge)
        val logoutBtn = findViewById<Button>(R.id.logout_btn)
        val backBtn = findViewById<TextView>(R.id.back_btn)

        val currentUserUid = auth.currentUser?.uid
        if (currentUserUid != null) {
            Log.d("PROFILE_DEBUG", "fetched userId: $currentUserUid")
            
            profileListener = db.collection("users").document(currentUserUid)
                .addSnapshotListener { document, error ->
                    if (error != null) {
                        Log.e("PROFILE_DEBUG", "Error listening for user data", error)
                        return@addSnapshotListener
                    }

                    if (document != null && document.exists()) {
                        val name = document.getString("name") ?: "No name"
                        val email = document.getString("email") ?: "No email"
                        val mobile = document.getString("mobile") ?: "No mobile number"
                        val role = document.getString("role") ?: "volunteer"
                        val address = document.getString("address") ?: "No address available"
                        val orphanageName = document.getString("orphanageName") ?: "Orphanage Staff"
                        val verified = document.getBoolean("isVerified") ?: false

                        // Required Logs
                        Log.d("PROFILE_DEBUG", "fetched name: $name")
                        Log.d("PROFILE_DEBUG", "fetched email: $email")
                        Log.d("PROFILE_DEBUG", "fetched phone: $mobile")
                        Log.d("PROFILE_DEBUG", "fetched address: $address")

                        nameTv.text = name
                        orgTv.text = if (role.equals("Staff", ignoreCase = true)) orphanageName else "Volunteer Genie"
                        addressTv.text = address
                        emailTv.text = email
                        mobileTv.text = mobile

                        if (role.equals("Staff", ignoreCase = true)) {
                            statusBadge.visibility = if (verified) View.VISIBLE else View.GONE
                        } else {
                            statusBadge.visibility = View.GONE
                        }
                        
                        // Start counting impact
                        startImpactListener(role, currentUserUid)
                    } else {
                        Log.e("PROFILE_DEBUG", "User document does not exist for UID: $currentUserUid")
                    }
                }
        }

        backBtn.setOnClickListener { finish() }

        logoutBtn.setOnClickListener {
            auth.signOut()
            UserManager.logout()
            val intent = Intent(this, MainActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            startActivity(intent)
            finish()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        impactListener?.remove()
        profileListener?.remove()
    }

    private fun startImpactListener(role: String, uid: String) {
        val impactTv = findViewById<TextView>(R.id.impact_tv)
        
        impactListener?.remove() // Remove old listener if exists

        if (role.equals("Staff", ignoreCase = true)) {
            impactListener = db.collection("wishes")
                .whereEqualTo("createdBy", uid)
                .whereIn("status", listOf("available", "assigned", "in_progress"))
                .addSnapshotListener { snapshots, error ->
                    if (error != null) return@addSnapshotListener
                    val count = snapshots?.size() ?: 0
                    impactTv.text = getString(R.string.active_wishes_count, count)
                }
        } else {
            impactListener = repository.getActiveHelpingCount(uid) { count ->
                impactTv.text = getString(R.string.active_wishes_count, count)
            }
        }
    }
}
