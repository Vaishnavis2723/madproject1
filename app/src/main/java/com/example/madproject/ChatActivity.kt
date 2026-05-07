package com.example.madproject

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.auth.FirebaseAuth

class ChatActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var messageInput: EditText
    private lateinit var sendBtn: View
    private lateinit var userNameTv: TextView
    private lateinit var userSubtitleTv: TextView
    
    private val repository = FirestoreRepository()
    private val auth = FirebaseAuth.getInstance()
    private lateinit var adapter: MessageAdapter
    
    private var wishId: String? = null
    private var staffId: String? = null
    private var volunteerId: String? = null
    private var currentUserRole: String = "volunteer"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chat)

        wishId = intent.getStringExtra("WISH_ID")
        staffId = intent.getStringExtra("STAFF_ID")
        volunteerId = intent.getStringExtra("VOLUNTEER_ID")

        if (wishId == null || staffId == null || volunteerId == null) {
            Log.e("CHAT_DEBUG", "Missing IDs! Wish: $wishId, Staff: $staffId, Volunteer: $volunteerId")
            Toast.makeText(this, "Error: Chat could not be initialized", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        userNameTv = findViewById(R.id.chat_user_name)
        userSubtitleTv = findViewById(R.id.chat_user_subtitle)
        recyclerView = findViewById(R.id.chat_rv)
        messageInput = findViewById(R.id.message_input)
        sendBtn = findViewById(R.id.send_btn)

        findViewById<ImageView>(R.id.back_btn).setOnClickListener { finish() }

        fetchCurrentUserRole()
        setupChatHeader()
        setupRecyclerView()
        setupMessaging()
    }

    private fun fetchCurrentUserRole() {
        val uid = auth.currentUser?.uid ?: return
        repository.getStaffDetails(uid) { user ->
            user?.let {
                currentUserRole = it.role.lowercase()
                Log.d("CHAT_DEBUG", "Current user role: $currentUserRole")
            }
        }
    }

    private fun setupChatHeader() {
        val currentUid = auth.currentUser?.uid
        val targetId = if (currentUid == volunteerId) staffId else volunteerId
        
        targetId?.let { id ->
            repository.getStaffDetails(id) { user ->
                if (user != null) {
                    userNameTv.text = user.name
                    userSubtitleTv.text = if (user.role.lowercase() == "staff") 
                        (user.orphanageName ?: "Orphanage Staff") else "Volunteer Genie"
                } else {
                    userNameTv.text = "Chat Partner"
                    userSubtitleTv.text = "User"
                }
            }
        }
    }

    private fun setupRecyclerView() {
        adapter = MessageAdapter(auth.currentUser?.uid ?: "")
        recyclerView.layoutManager = LinearLayoutManager(this).apply {
            stackFromEnd = true
        }
        recyclerView.adapter = adapter

        wishId?.let { id ->
            repository.listenForMessages(id) { messages ->
                adapter.submitList(messages)
                if (messages.isNotEmpty()) {
                    recyclerView.smoothScrollToPosition(messages.size - 1)
                }
            }
        }
    }

    private fun setupMessaging() {
        sendBtn.setOnClickListener {
            val text = messageInput.text.toString().trim()
            if (text.isEmpty()) return@setOnClickListener

            val currentUid = auth.currentUser?.uid ?: ""
            val receiverId = if (currentUid == volunteerId) staffId!! else volunteerId!!

            val message = Message(
                senderId = currentUid,
                receiverId = receiverId,
                senderRole = currentUserRole,
                wishId = wishId!!,
                messageText = text,
                timestamp = System.currentTimeMillis()
            )

            wishId?.let { id ->
                repository.sendMessage(id, message) { success ->
                    if (success) {
                        messageInput.text.clear()
                    } else {
                        Toast.makeText(this, "Failed to send message", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    class MessageAdapter(private val currentUserId: String) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        
        private var messages = listOf<Message>()

        fun submitList(newList: List<Message>) {
            messages = newList
            notifyDataSetChanged()
        }

        override fun getItemViewType(position: Int): Int {
            return if (messages[position].senderId == currentUserId) 0 else 1
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            return if (viewType == 0) {
                val view = LayoutInflater.from(parent.context).inflate(R.layout.item_message_sent, parent, false)
                SentMessageViewHolder(view)
            } else {
                val view = LayoutInflater.from(parent.context).inflate(R.layout.item_message_received, parent, false)
                ReceivedMessageViewHolder(view)
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val message = messages[position]
            if (holder is SentMessageViewHolder) {
                holder.messageText.text = message.messageText
            } else if (holder is ReceivedMessageViewHolder) {
                holder.messageText.text = message.messageText
            }
        }

        override fun getItemCount() = messages.size

        class SentMessageViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val messageText: TextView = view.findViewById(R.id.message_text)
        }

        class ReceivedMessageViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val messageText: TextView = view.findViewById(R.id.message_text)
        }
    }
}
