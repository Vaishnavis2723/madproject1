package com.example.madproject

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query

class AddWishActivity : AppCompatActivity() {

    private lateinit var db: FirebaseFirestore
    private lateinit var auth: FirebaseAuth
    private lateinit var adapter: StaffWishAdapter
    private lateinit var emptyTv: TextView
    private var wishesListener: ListenerRegistration? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_add_wish)

        db = FirebaseFirestore.getInstance()
        auth = FirebaseAuth.getInstance()
        
        val scrollView = findViewById<NestedScrollView>(R.id.wish_scroll_view)
        val recyclerView = findViewById<RecyclerView>(R.id.wishes_recycler_view)
        emptyTv = findViewById(R.id.empty_wishes_tv)

        findViewById<TextView>(R.id.back_btn).setOnClickListener { finish() }

        // Setup RecyclerView
        adapter = StaffWishAdapter()
        recyclerView.adapter = adapter

        // Setup Category Dropdown
        val categories = arrayOf("Select Category", "toys", "books", "stationery", "clothes", "sports")
        val categoryAdapter = ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, categories)
        val categoryDropdown = findViewById<AutoCompleteTextView>(R.id.category_dropdown)
        categoryDropdown.setAdapter(categoryAdapter)
        categoryDropdown.setText("Select Category", false)

        findViewById<Button>(R.id.submit_wish_btn).setOnClickListener {
            val childNameInput = findViewById<TextInputEditText>(R.id.child_name_input)
            val descInput = findViewById<TextInputEditText>(R.id.wish_desc_input)
            
            val childName = childNameInput.text.toString().trim()
            val description = descInput.text.toString().trim()
            val selectedCategory = categoryDropdown.text.toString()

            if (selectedCategory == "Select Category" || childName.isEmpty() || description.isEmpty()) {
                Toast.makeText(this, "Please fill all fields and select a category", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val normalizedCategory = selectedCategory.trim().lowercase()
            val orphanageName = UserManager.currentUser?.orphanageName ?: ""
            val userId = auth.currentUser?.uid ?: ""
            val currentTime = System.currentTimeMillis()

            val wish = Wish(
                description = description,
                childName = childName,
                orphanageName = orphanageName,
                category = normalizedCategory,
                createdBy = userId,
                status = "available",
                assignedVolunteerId = null,
                expiryDate = null,
                createdAt = currentTime,
                lastMessageTime = currentTime // Initialize for sorting
            )

            db.collection("wishes").add(wish)
                .addOnSuccessListener { documentReference ->
                    val generatedId = documentReference.id
                    documentReference.update("wishId", generatedId)
                    
                    Toast.makeText(this, "Wish added successfully", Toast.LENGTH_SHORT).show()

                    // Reset UI
                    childNameInput.setText("")
                    descInput.setText("")
                    childNameInput.clearFocus()
                    descInput.clearFocus()
                    categoryDropdown.setText("Select Category", false)
                    categoryDropdown.clearFocus()

                    // Hide Keyboard
                    val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                    imm.hideSoftInputFromWindow(it.windowToken, 0)

                    // Smooth scroll to top of list
                    scrollView.post {
                        scrollView.smoothScrollTo(0, recyclerView.top - 100)
                    }
                }
                .addOnFailureListener { e ->
                    Toast.makeText(this, "Error: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                }
        }
    }

    override fun onStart() {
        super.onStart()
        listenForMyWishes()
    }

    override fun onStop() {
        super.onStop()
        wishesListener?.remove()
    }

    private fun listenForMyWishes() {
        val currentUserId = auth.currentUser?.uid ?: return

        wishesListener = db.collection("wishes")
            .whereEqualTo("createdBy", currentUserId)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshots, error ->
                if (error != null) {
                    Log.e("AddWishActivity", "Snapshot received failure", error)
                    return@addSnapshotListener
                }

                Log.d("AddWishActivity", "Snapshot received success")
                
                val wishesList = snapshots?.mapNotNull { doc ->
                    val wish = doc.toObject(Wish::class.java)
                    wish.copy(wishId = doc.id)
                } ?: emptyList()

                Log.d("AddWishActivity", "Total wishes loaded: ${wishesList.size}")
                
                if (wishesList.isEmpty()) {
                    emptyTv.visibility = View.VISIBLE
                } else {
                    emptyTv.visibility = View.GONE
                }
                
                adapter.submitList(wishesList)
            }
    }

    class StaffWishAdapter : ListAdapter<Wish, StaffWishAdapter.WishViewHolder>(WishDiffCallback()) {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): WishViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_staff_wish, parent, false)
            return WishViewHolder(view)
        }

        override fun onBindViewHolder(holder: WishViewHolder, position: Int) {
            holder.bind(getItem(position))
        }

        class WishViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            private val nameTv: TextView = view.findViewById(R.id.wish_child_name)
            private val categoryTv: TextView = view.findViewById(R.id.wish_category)
            private val descTv: TextView = view.findViewById(R.id.wish_description)

            fun bind(wish: Wish) {
                nameTv.text = wish.childName
                categoryTv.text = "Category: ${wish.category}"
                descTv.text = wish.description
            }
        }
    }

    class WishDiffCallback : DiffUtil.ItemCallback<Wish>() {
        override fun areItemsTheSame(oldItem: Wish, newItem: Wish): Boolean {
            return oldItem.wishId == newItem.wishId
        }

        override fun areContentsTheSame(oldItem: Wish, newItem: Wish): Boolean {
            return oldItem == newItem
        }
    }
}
