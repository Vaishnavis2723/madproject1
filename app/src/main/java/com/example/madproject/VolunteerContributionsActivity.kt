package com.example.madproject

import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.format.DateUtils
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.ListenerRegistration

class VolunteerContributionsActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var emptyTv: TextView
    private lateinit var adapter: ActiveWishesAdapter
    private val repository = FirestoreRepository()
    private var listener: ListenerRegistration? = null
    private val currentUserId = FirebaseAuth.getInstance().currentUser?.uid ?: ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_volunteer_contributions)

        recyclerView = findViewById(R.id.active_wishes_rv)
        emptyTv = findViewById(R.id.empty_tv)
        
        findViewById<TextView>(R.id.back_btn).setOnClickListener { finish() }

        setupRecyclerView()
        startListening()
    }

    private fun setupRecyclerView() {
        adapter = ActiveWishesAdapter(
            currentUserId = currentUserId,
            onChatClick = { wish ->
                val intent = Intent(this, ChatActivity::class.java).apply {
                    putExtra("WISH_ID", wish.wishId)
                    putExtra("VOLUNTEER_ID", wish.assignedVolunteerId)
                    putExtra("STAFF_ID", wish.createdBy)
                    putExtra("ORPHANAGE_NAME", wish.orphanageName)
                }
                startActivity(intent)
            },
            onCallClick = { wish ->
                repository.getStaffMobile(wish.createdBy) { mobile ->
                    if (mobile != null) {
                        val intent = Intent(Intent.ACTION_DIAL)
                        intent.data = Uri.parse("tel:$mobile")
                        startActivity(intent)
                    } else {
                        Toast.makeText(this, "Staff mobile number not available", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerView.adapter = adapter
    }

    private fun startListening() {
        listener = repository.getVolunteerActiveWishes { wishes ->
            Log.d("ACTIVE_WISHES", "Snapshot received: ${wishes.size} wishes")
            
            if (wishes.isEmpty()) {
                emptyTv.visibility = View.VISIBLE
                recyclerView.visibility = View.GONE
            } else {
                emptyTv.visibility = View.GONE
                recyclerView.visibility = View.VISIBLE
            }
            
            adapter.submitList(wishes)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        listener?.remove()
    }

    class ActiveWishesAdapter(
        private val currentUserId: String,
        private val onChatClick: (Wish) -> Unit,
        private val onCallClick: (Wish) -> Unit
    ) : ListAdapter<Wish, ActiveWishesAdapter.WishViewHolder>(WishDiffCallback()) {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): WishViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_volunteer_active_wish, parent, false)
            return WishViewHolder(view)
        }

        override fun onBindViewHolder(holder: WishViewHolder, position: Int) {
            holder.bind(getItem(position), currentUserId, onChatClick, onCallClick)
        }

        class WishViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            private val card: MaterialCardView = view as MaterialCardView
            private val icon: ImageView = view.findViewById(R.id.wish_icon)
            private val nameTv: TextView = view.findViewById(R.id.child_name)
            private val orgTv: TextView = view.findViewById(R.id.orphanage_name)
            private val lastMsgTv: TextView = view.findViewById(R.id.last_message)
            private val timeTv: TextView = view.findViewById(R.id.message_time)
            private val chatBtn: MaterialButton = view.findViewById(R.id.btn_message)
            private val callBtn: MaterialButton = view.findViewById(R.id.btn_call)

            fun bind(wish: Wish, currentUserId: String, onChatClick: (Wish) -> Unit, onCallClick: (Wish) -> Unit) {
                nameTv.text = wish.childName
                orgTv.text = wish.orphanageName
                lastMsgTv.text = wish.lastMessage ?: "No messages yet"
                
                if (wish.lastMessageTime != null) {
                    timeTv.text = DateUtils.getRelativeTimeSpanString(
                        wish.lastMessageTime,
                        System.currentTimeMillis(),
                        DateUtils.MINUTE_IN_MILLIS
                    )
                } else {
                    timeTv.text = "Just now"
                }

                // Highlighting for new messages
                val isNewMessage = wish.lastMessageSenderId != null && wish.lastMessageSenderId != currentUserId
                
                if (isNewMessage) {
                    card.setCardBackgroundColor(ContextCompat.getColor(itemView.context, R.color.soft_blue))
                    card.cardElevation = 10f
                    nameTv.setTypeface(null, Typeface.BOLD)
                    lastMsgTv.setTextColor(ContextCompat.getColor(itemView.context, R.color.modern_primary))
                    lastMsgTv.setTypeface(null, Typeface.BOLD)
                } else {
                    card.setCardBackgroundColor(ContextCompat.getColor(itemView.context, R.color.white))
                    card.cardElevation = 4f
                    nameTv.setTypeface(null, Typeface.NORMAL)
                    lastMsgTv.setTextColor(ContextCompat.getColor(itemView.context, R.color.modern_tertiary))
                    lastMsgTv.setTypeface(null, Typeface.NORMAL)
                }

                val iconRes = when (wish.category.lowercase()) {
                    "toys" -> android.R.drawable.ic_menu_slideshow
                    "books" -> android.R.drawable.ic_menu_agenda
                    "stationery" -> android.R.drawable.ic_menu_edit
                    "clothes" -> android.R.drawable.ic_menu_myplaces
                    else -> android.R.drawable.ic_menu_help
                }
                icon.setImageResource(iconRes)

                chatBtn.setOnClickListener { onChatClick(wish) }
                callBtn.setOnClickListener { onCallClick(wish) }
            }
        }
    }

    class WishDiffCallback : DiffUtil.ItemCallback<Wish>() {
        override fun areItemsTheSame(oldItem: Wish, newItem: Wish): Boolean = oldItem.wishId == newItem.wishId
        override fun areContentsTheSame(oldItem: Wish, newItem: Wish): Boolean = oldItem == newItem
    }
}
