package com.example.madproject

import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.card.MaterialCardView
import com.google.firebase.auth.ktx.auth
import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.ktx.Firebase
import com.google.firebase.storage.ktx.storage

class StaffVerificationActivity : AppCompatActivity() {

    private var selectedDocumentUri: Uri? = null
    private val db = Firebase.firestore
    private val storage = Firebase.storage
    private val auth = Firebase.auth

    private val pickDocumentLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            selectedDocumentUri = uri
            findViewById<TextView>(R.id.upload_text).text = "Document Selected: ${uri.lastPathSegment}"
            Toast.makeText(this, "Document attached successfully!", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_staff_verification)

        val backBtn = findViewById<TextView>(R.id.back_btn)
        val submitBtn = findViewById<Button>(R.id.submit_review_btn)
        val uploadCard = findViewById<MaterialCardView>(R.id.upload_card)

        backBtn.setOnClickListener {
            finish()
        }

        uploadCard.setOnClickListener {
            pickDocumentLauncher.launch("*/*")
        }

        submitBtn.setOnClickListener {
            val orgName = findViewById<TextView>(R.id.org_name_input).text.toString().trim()
            val orgAddress = findViewById<TextView>(R.id.org_address_input).text.toString().trim()

            if (selectedDocumentUri == null) {
                Toast.makeText(this, "Please upload a document first", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (orgName.isEmpty() || orgAddress.isEmpty()) {
                Toast.makeText(this, "Please fill in all details", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            submitBtn.isEnabled = false
            Toast.makeText(this, "Uploading verification details...", Toast.LENGTH_SHORT).show()

            val userId = auth.currentUser?.uid ?: return@setOnClickListener
            val storageRef = storage.reference.child("verification_docs/$userId")

            // 1. Upload Document to Firebase Storage
            storageRef.putFile(selectedDocumentUri!!)
                .addOnSuccessListener {
                    // 2. Update Firestore with new info and verification status
                    val updateMap = hashMapOf<String, Any>(
                        "orphanageName" to orgName,
                        "address" to orgAddress,
                        "isVerified" to true // Auto-approving for this project scope
                    )

                    db.collection("users").document(userId)
                        .update(updateMap)
                        .addOnSuccessListener {
                            // Update local session
                            UserManager.currentUser?.let {
                                it.isVerified = true
                                it.orphanageName = orgName
                                it.address = orgAddress
                            }
                            Toast.makeText(this, "Verified Successfully!", Toast.LENGTH_LONG).show()
                            finish()
                        }
                        .addOnFailureListener { e ->
                            Toast.makeText(this, "Firestore Error: ${e.message}", Toast.LENGTH_SHORT).show()
                            submitBtn.isEnabled = true
                        }
                }
                .addOnFailureListener { e ->
                    Toast.makeText(this, "Upload Failed: ${e.message}", Toast.LENGTH_SHORT).show()
                    submitBtn.isEnabled = true
                }
        }
    }
}
