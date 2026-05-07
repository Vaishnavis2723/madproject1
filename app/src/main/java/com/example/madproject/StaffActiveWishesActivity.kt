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
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.ListenerRegistration

class StaffActiveWishesActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: ActiveWishesAdapter
    private val repository = FirestoreRepository()
    private var listener: ListenerRegistration? = null
    private val currentUserId = FirebaseAuth.getInstance().currentUser?.uid ?: ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_staff_active_wishes)

        recyclerView = findViewById(R.id.active_wishes_recycler_view)
        findViewById<TextView>(R.id.back_btn).setOnClickListener { finish() }

        adapter = ActiveWishesAdapter(
            currentUserId = currentUserId,
            onReceivedClick = { wish ->
                wish.wishId?.let { id ->
                    repository.markAsReceived(id) { success, message ->
                        if (success) {
                            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(this, "Error: $message", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            },
            onChatClick = { wish ->
                val intent = Intent(this, ChatActivity::class.java).apply {
                    putExtra("WISH_ID", wish.wishId)
                    putExtra("STAFF_ID", wish.createdBy)
                    putExtra("VOLUNTEER_ID", wish.assignedVolunteerId)
                }
                startActivity(intent)
            },
            onCallClick = { wish ->
                repository.getStaffMobile(wish.assignedVolunteerId ?: "") { mobile ->
                    if (mobile != null) {
                        val intent = Intent(Intent.ACTION_DIAL)
                        intent.data = Uri.parse("tel:$mobile")
                        startActivity(intent)
                    } else {
                        Toast.makeText(this, "Mobile number not available", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
        recyclerView.adapter = adapter

        startListening()
    }

    private fun startListening() {
        listener = repository.getStaffActiveWishes { wishes ->
            Log.d("STAFF_ACTIVE", "Snapshot received. Total wishes loaded: ${wishes.size}")
            
            val emptyTv = findViewById<TextView>(R.id.empty_active_wishes_tv)
            if (wishes.isEmpty()) {
                emptyTv.visibility = View.VISIBLE
            } else {
                emptyTv.visibility = View.GONE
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
        private val onReceivedClick: (Wish) -> Unit,
        private val onChatClick: (Wish) -> Unit,
        private val onCallClick: (Wish) -> Unit
    ) : ListAdapter<Wish, ActiveWishesAdapter.WishViewHolder>(WishDiffCallback()) {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): WishViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_active_wish, parent, false)
            return WishViewHolder(view)
        }

        override fun onBindViewHolder(holder: WishViewHolder, position: Int) {
            holder.bind(getItem(position), currentUserId, onReceivedClick, onChatClick, onCallClick)
        }

        class WishViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            private val card: MaterialCardView = view as MaterialCardView
            private val nameTv: TextView = view.findViewById(R.id.active_child_name)
            private val statusTv: TextView = view.findViewById(R.id.active_status)
            private val descTv: TextView = view.findViewById(R.id.active_description)
            private val expiryTv: TextView = view.findViewById(R.id.active_expiry)
            private val volunteerTv: TextView = view.findViewById(R.id.active_volunteer)
            private val lastMsgTv: TextView = view.findViewById(R.id.last_message_tv)
            private val lastMsgTimeTv: TextView = view.findViewById(R.id.last_message_time_tv)
            private val msgBtn: MaterialButton = view.findViewById(R.id.active_msg_btn)
            private val callBtn: MaterialButton = view.findViewById(R.id.active_call_btn)
            private val receivedBtn: MaterialButton = view.findViewById(R.id.active_received_btn)
            private val repository = FirestoreRepository()

            fun bind(wish: Wish, currentUserId: String, onReceivedClick: (Wish) -> Unit, onChatClick: (Wish) -> Unit, onCallClick: (Wish) -> Unit) {
                nameTv.text = wish.childName
                statusTv.text = wish.status.uppercase()
                descTv.text = wish.description
                
                wish.expiryDate?.let { date ->
                    val remainingDays = ((date - System.currentTimeMillis()) / (1000 * 60 * 60 * 24))
                    expiryTv.text = when {
                        remainingDays < 0 -> "Expired"
                        remainingDays == 0L -> "Expires Today"
                        else -> "$remainingDays days left"
                    }
                    expiryTv.setTextColor(if (remainingDays < 3) 
                        itemView.resources.getColor(R.color.primary_pink, null) 
                        else itemView.resources.getColor(R.color.text_grey, null))
                } ?: run {
                    expiryTv.text = "Not assigned yet"
                }

                if (wish.assignedVolunteerId.isNullOrEmpty()) {
                    volunteerTv.text = "No Genie assigned yet"
                    msgBtn.isEnabled = false
                    callBtn.isEnabled = false
                } else {
                    msgBtn.isEnabled = true
                    callBtn.isEnabled = true
                    repository.getStaffDetails(wish.assignedVolunteerId) { user ->
                        volunteerTv.text = "Genie: ${user?.name ?: "Assigned"}"
                    }
                }

                // WhatsApp style preview & Highlighting
                lastMsgTv.text = wish.lastMessage ?: "No messages yet"
                if (wish.lastMessageTime != null) {
                    lastMsgTimeTv.text = DateUtils.getRelativeTimeSpanString(
                        wish.lastMessageTime,
                        System.currentTimeMillis(),
                        DateUtils.MINUTE_IN_MILLIS
                    )
                    lastMsgTimeTv.visibility = View.VISIBLE
                } else {
                    lastMsgTimeTv.visibility = View.GONE
                }

                val isNewMessage = wish.lastMessageSenderId != null && wish.lastMessageSenderId != currentUserId
                if (isNewMessage) {
                    card.setCardBackgroundColor(ContextCompat.getColor(itemView.context, R.color.soft_blue))
                    card.cardElevation = 8f
                    nameTv.setTypeface(null, Typeface.BOLD)
                    lastMsgTv.setTextColor(ContextCompat.getColor(itemView.context, R.color.text_black))
                    lastMsgTv.setTypeface(null, Typeface.BOLD)
                } else {
                    card.setCardBackgroundColor(ContextCompat.getColor(itemView.context, R.color.white))
                    card.cardElevation = 4f
                    nameTv.setTypeface(null, Typeface.NORMAL)
                    lastMsgTv.setTextColor(ContextCompat.getColor(itemView.context, R.color.text_grey))
                    lastMsgTv.setTypeface(null, Typeface.NORMAL)
                }

                receivedBtn.setOnClickListener { onReceivedClick(wish) }
                msgBtn.setOnClickListener { onChatClick(wish) }
                callBtn.setOnClickListener { onCallClick(wish) }
            }
        }
    }

    class WishDiffCallback : DiffUtil.ItemCallback<Wish>() {
        override fun areItemsTheSame(oldItem: Wish, newItem: Wish): Boolean = oldItem.wishId == newItem.wishId
        override fun areContentsTheSame(oldItem: Wish, newItem: Wish): Boolean = oldItem == newItem
    }
}
