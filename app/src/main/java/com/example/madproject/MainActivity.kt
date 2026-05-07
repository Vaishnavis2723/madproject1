package com.example.madproject

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.card.MaterialCardView
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : AppCompatActivity() {

    private var selectedRole: String? = null
    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore
    private var loginProgressBar: ProgressBar? = null
    private var loginBtn: Button? = null

    private val registerLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            val role = result.data?.getStringExtra("REGISTERED_ROLE")
            if (role != null) {
                selectedRole = role
                showLoginFields()
            }
        }
    }

    private val backPressedCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            selectedRole = null
            this.isEnabled = false
            showRoleSelection()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()
        
        onBackPressedDispatcher.addCallback(this, backPressedCallback)

        val currentUser = auth.currentUser
        if (currentUser != null) {
            // Temporarily disabled email verification check for development
            /*if (!currentUser.isEmailVerified) {
                auth.signOut()
                showRoleSelection()
                return
            }*/
            // Show a simple loading state while fetching user data on auto-login
            setContentView(R.layout.activity_login)
            loginProgressBar = findViewById(R.id.login_progress)
            loginBtn = findViewById(R.id.login_button)
            
            findViewById<TextView>(R.id.title).text = "Restoring Session..."
            loginBtn?.visibility = View.GONE
            loginProgressBar?.visibility = View.VISIBLE
            fetchUserDataAndNavigate(currentUser.uid)
        } else {
            showRoleSelection()
        }
    }

    private fun showRoleSelection() {
        setContentView(R.layout.activity_role_selection)
        backPressedCallback.isEnabled = false
        
        findViewById<MaterialCardView>(R.id.card_staff).setOnClickListener {
            selectedRole = "Staff"
            showLoginFields()
        }

        findViewById<MaterialCardView>(R.id.card_volunteer).setOnClickListener {
            selectedRole = "volunteer"
            showLoginFields()
        }
    }

    private fun showLoginFields() {
        setContentView(R.layout.activity_login)
        backPressedCallback.isEnabled = true

        val emailEt = findViewById<TextInputEditText>(R.id.email_input)
        val passwordEt = findViewById<TextInputEditText>(R.id.password_input)
        loginBtn = findViewById<Button>(R.id.login_button)
        loginProgressBar = findViewById<ProgressBar>(R.id.login_progress)
        val registerLink = findViewById<TextView>(R.id.register_text)
        val titleTv = findViewById<TextView>(R.id.title)
        val backBtn = findViewById<TextView>(R.id.back_btn_login)

        titleTv.text = "Login as $selectedRole"

        backBtn.setOnClickListener {
            selectedRole = null
            showRoleSelection()
        }

        registerLink.setOnClickListener {
            val intent = Intent(this@MainActivity, RegisterActivity::class.java)
            intent.putExtra("PRE_SELECTED_ROLE", selectedRole)
            registerLauncher.launch(intent)
        }

        loginBtn?.setOnClickListener {
            val email = emailEt.text.toString().trim()
            val password = passwordEt.text.toString().trim()

            if (email.isEmpty() || password.isEmpty()) {
                Toast.makeText(this@MainActivity, "Please enter email and password", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            Log.d("VolunteerLogin", "Entered email: $email")
            Log.d("VolunteerLogin", "Password length: ${password.length}")

            setLoading(true)

            auth.signInWithEmailAndPassword(email, password)
                .addOnSuccessListener { authResult ->
                    // Temporarily disabled email verification check for development
                    /*if (selectedRole != "volunteer" && !authResult.user?.isEmailVerified!!) {
                        setLoading(false)
                        Toast.makeText(this@MainActivity, "Please verify your email first", Toast.LENGTH_LONG).show()
                        auth.signOut()
                        return@addOnSuccessListener
                    }*/
                    Log.d("VolunteerLogin", "Auth UID: ${authResult.user?.uid}")
                    fetchUserDataAndNavigate(authResult.user?.uid ?: "")
                }
                .addOnFailureListener { e ->
                    setLoading(false)
                    Log.d("VolunteerLogin", "Firebase Auth failure: ${e.localizedMessage}")
                    Toast.makeText(this@MainActivity, "Login Failed: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                }
        }
    }

    private fun setLoading(isLoading: Boolean) {
        loginBtn?.isEnabled = !isLoading
        loginBtn?.text = if (isLoading) "" else "Sign In"
        loginProgressBar?.visibility = if (isLoading) View.VISIBLE else View.GONE
    }

    private fun fetchUserDataAndNavigate(uid: String) {
        db.collection("users").document(uid).get()
            .addOnSuccessListener { document ->
                if (document != null && document.exists()) {
                    val role = document.getString("role")
                    
                    Log.d("VolunteerLogin", "Fetched role: $role")
                    
                    // Verify if the role matches the selection (only if selectedRole is set)
                    if (selectedRole != null && role != selectedRole) {
                        setLoading(false)
                        auth.signOut()
                        Toast.makeText(this, "Incorrect role. Please login as $selectedRole", Toast.LENGTH_LONG).show()
                        showRoleSelection()
                        return@addOnSuccessListener
                    }

                    val user = User(
                        uid = uid,
                        email = document.getString("email") ?: "",
                        role = role ?: "Volunteer",
                        name = document.getString("name") ?: "",
                        mobile = document.getString("mobile") ?: "",
                        orphanageName = document.getString("orphanageName"),
                        address = document.getString("address"),
                        isVerified = document.getBoolean("isVerified") ?: false
                    )
                    UserManager.currentUser = user

                    if (role == "Staff") {
                        startActivity(Intent(this@MainActivity, StaffHomeActivity::class.java))
                    } else {
                        startActivity(Intent(this@MainActivity, VolunteerHomeActivity::class.java))
                    }
                    finish()
                } else {
                    setLoading(false)
                    auth.signOut()
                    Toast.makeText(this, "User data not found.", Toast.LENGTH_SHORT).show()
                    showRoleSelection()
                }
            }
            .addOnFailureListener { e ->
                setLoading(false)
                Toast.makeText(this@MainActivity, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                auth.signOut()
                showRoleSelection()
            }
    }
}
