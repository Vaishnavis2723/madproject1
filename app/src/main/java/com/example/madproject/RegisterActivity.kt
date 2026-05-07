package com.example.madproject

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class RegisterActivity : AppCompatActivity() {
    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore
    private var regProgressBar: ProgressBar? = null
    private var registerBtn: Button? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_register)

        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()

        val selectedRole = intent.getStringExtra("PRE_SELECTED_ROLE") ?: "volunteer"

        val orgNameLayout = findViewById<TextInputLayout>(R.id.reg_org_name_layout)
        val addressLayout = findViewById<TextInputLayout>(R.id.reg_address_layout)
        
        val nameEt = findViewById<TextInputEditText>(R.id.reg_name)
        val orgNameEt = findViewById<TextInputEditText>(R.id.reg_org_name)
        val addressEt = findViewById<TextInputEditText>(R.id.reg_address)
        val mobileEt = findViewById<TextInputEditText>(R.id.reg_mobile)
        val emailEt = findViewById<TextInputEditText>(R.id.reg_email)
        val passwordEt = findViewById<TextInputEditText>(R.id.reg_password)
        
        registerBtn = findViewById(R.id.register_button)
        regProgressBar = findViewById(R.id.reg_progress)
        val titleTv = findViewById<TextView>(R.id.title)
        val backBtn = findViewById<TextView>(R.id.back_btn)

        titleTv.text = "Register as $selectedRole"
        
        // Always show address for both roles now
        addressLayout.visibility = View.VISIBLE
        
        if (selectedRole == "Staff") {
            orgNameLayout.visibility = View.VISIBLE
            registerBtn?.backgroundTintList = getColorStateList(R.color.primary_blue)
        } else {
            orgNameLayout.visibility = View.GONE
        }

        backBtn.setOnClickListener { finish() }

        registerBtn?.setOnClickListener {
            val name = nameEt.text.toString().trim()
            val email = emailEt.text.toString().trim()
            val password = passwordEt.text.toString().trim()
            val mobile = mobileEt.text.toString().trim()
            val address = addressEt.text.toString().trim()
            val orgName = if (selectedRole == "Staff") orgNameEt.text.toString().trim() else null
            
            if (name.isEmpty() || email.isEmpty() || password.isEmpty() || mobile.isEmpty() || address.isEmpty()) {
                Toast.makeText(this, "Please fill all fields", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (selectedRole == "Staff" && orgName.isNullOrEmpty()) {
                Toast.makeText(this, "Staff must provide orphanage name", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (password.length < 6) {
                Toast.makeText(this, "Password must be at least 6 characters", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            setLoading(true)

            auth.createUserWithEmailAndPassword(email, password)
                .addOnSuccessListener { authResult ->
                    val userId = authResult.user?.uid ?: return@addOnSuccessListener
                    val userMap = hashMapOf(
                        "uid" to userId,
                        "name" to name,
                        "email" to email,
                        "mobile" to mobile,
                        "role" to selectedRole,
                        "orphanageName" to orgName,
                        "address" to address,
                        "isVerified" to false
                    )

                    db.collection("users").document(userId).set(userMap)
                        .addOnSuccessListener {
                            if (selectedRole != "volunteer") {
                                auth.currentUser?.sendEmailVerification()
                            }
                            setLoading(false)
                            auth.signOut()
                            val toastMessage = if (selectedRole == "volunteer") {
                                "Registration Successful! Please login."
                            } else {
                                "Registration Successful! Please verify your email and then login."
                            }
                            Toast.makeText(this, toastMessage, Toast.LENGTH_LONG).show()
                            
                            val resultIntent = Intent()
                            resultIntent.putExtra("REGISTERED_ROLE", selectedRole)
                            setResult(RESULT_OK, resultIntent)
                            finish()
                        }
                        .addOnFailureListener { e ->
                            setLoading(false)
                            Toast.makeText(this, "Database Error: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                        }
                }
                .addOnFailureListener { e ->
                    setLoading(false)
                    Toast.makeText(this, "Auth Error: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                }
        }
    }

    private fun setLoading(isLoading: Boolean) {
        registerBtn?.isEnabled = !isLoading
        registerBtn?.text = if (isLoading) "" else "Create Account"
        regProgressBar?.visibility = if (isLoading) View.VISIBLE else View.GONE
    }
}
