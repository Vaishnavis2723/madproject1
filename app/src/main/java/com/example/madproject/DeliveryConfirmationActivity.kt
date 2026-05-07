package com.example.madproject

import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class DeliveryConfirmationActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_delivery_confirmation)

        findViewById<TextView>(R.id.back_btn).setOnClickListener {
            finish()
        }

        findViewById<Button>(R.id.yes_btn).setOnClickListener {
            Toast.makeText(this, "Wish marked as Delivered! Thank you.", Toast.LENGTH_LONG).show()
            finish()
        }

        findViewById<Button>(R.id.not_yet_btn).setOnClickListener {
            finish()
        }
    }
}