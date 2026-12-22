package com.example.restapi

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.content.edit
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.restapi.databinding.ActivityMainBinding
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var chatAdapter: ChatAdapter
    private lateinit var galleryAdapter: GalleryAdapter

    private var currentMessages: List<ChatMessage> = emptyList()
    private var currentGallery: List<GalleryItem> = emptyList()
    private var savedUsername: String = ""
    private var savedUserId: String = ""

    private val colorOptions: List<Pair<String, String>> = listOf(
        "Biru" to "#DBEAFE",
        "Hijau" to "#DCFCE7",
        "Kuning" to "#FEF9C3",
        "Pink" to "#FCE7F3",
        "Ungu" to "#F3E8FF",
        "Oranye" to "#FFEDD5"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        binding.spinnerColor.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            colorOptions.map { it.first }
        )

        val prefs = getSharedPreferences("ChatPrefs", Context.MODE_PRIVATE)
        savedUsername = prefs.getString("username", "") ?: ""
        savedUserId = prefs.getString("userId", "") ?: ""
        val savedColorIndex = prefs.getInt("colorIndex", 0)
        binding.spinnerColor.setSelection(savedColorIndex)

        chatAdapter = ChatAdapter(emptyList(), savedUsername)
        binding.rvChat.apply {
            layoutManager = LinearLayoutManager(this@MainActivity).apply {
                stackFromEnd = true
            }
            adapter = chatAdapter
        }

        galleryAdapter = GalleryAdapter(emptyList())
        binding.rvGallery.apply {
            layoutManager = LinearLayoutManager(
                this@MainActivity,
                LinearLayoutManager.HORIZONTAL,
                false
            )
            adapter = galleryAdapter
        }

        updateSessionUI(savedUsername.isNotEmpty())

        binding.btnAuth.setOnClickListener {
            if (savedUsername.isEmpty()) {
                val inputName = binding.etSender.text.toString().trim()
                if (inputName.isEmpty()) {
                    Toast.makeText(this, "Nama tidak boleh kosong", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                loginWithUniqueCheck(inputName, prefs)
            } else {
                logoutUser(prefs)
            }
        }

        binding.btnSend.setOnClickListener {
            val text = binding.etMessage.text.toString().trim()
            val selectedColorHex = colorOptions[binding.spinnerColor.selectedItemPosition].second

            if (savedUsername.isNotEmpty() && text.isNotEmpty()) {
                binding.etMessage.text.clear()
                sendNewMessage(savedUsername, text, selectedColorHex)
            }
        }

        binding.btnFoto.setOnClickListener {
            val imageUrl = binding.etMessage.text.toString().trim()
            if (savedUsername.isNotEmpty() && imageUrl.isNotEmpty()) {
                binding.etMessage.text.clear()
                sendNewPhoto(savedUsername, imageUrl)
            } else if (imageUrl.isEmpty()) {
                Toast.makeText(this, "URL gambar tidak boleh kosong", Toast.LENGTH_SHORT).show()
            }
        }

        lifecycleScope.launch {
            while (isActive) {
                loadMessages()
                loadGallery()
                delay(3000)
            }
        }
    }

    private fun loginWithUniqueCheck(inputName: String, prefs: SharedPreferences) {
        binding.btnAuth.isEnabled = false
        binding.btnAuth.text = "Cek..."

        lifecycleScope.launch {
            try {
                val isTaken = ChatClient.service.getActiveUsers()
                    .any { it.username.equals(inputName, ignoreCase = true) }
                if (isTaken) {
                    Toast.makeText(
                        this@MainActivity,
                        "Nickname sudah dipakai!",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@launch
                }

                val user = ChatClient.service.registerUser(ActiveUser(username = inputName))
                savedUsername = user.username
                savedUserId = user.id.orEmpty()

                prefs.edit {
                    putString("username", savedUsername)
                    putString("userId", savedUserId)
                    putInt("colorIndex", binding.spinnerColor.selectedItemPosition)
                }

                chatAdapter.updateData(currentMessages, savedUsername)
            } catch (e: Exception) {
                Toast.makeText(
                    this@MainActivity,
                    "Gagal: ${e.localizedMessage}",
                    Toast.LENGTH_SHORT
                ).show()
            } finally {
                binding.btnAuth.isEnabled = true
                updateSessionUI(savedUsername.isNotEmpty())
            }
        }
    }

    private fun logoutUser(prefs: SharedPreferences) {
        binding.btnAuth.isEnabled = false
        lifecycleScope.launch {
            try {
                if (savedUserId.isNotEmpty()) {
                    ChatClient.service.removeUser(savedUserId)
                }
            } catch (_: Exception) {
            } finally {
                savedUsername = ""
                savedUserId = ""
                prefs.edit().remove("username").remove("userId").apply()
                binding.etSender.text.clear()

                binding.btnAuth.isEnabled = true
                updateSessionUI(false)
                chatAdapter.updateData(currentMessages, "")
            }
        }
    }

    private fun updateSessionUI(isLoggedIn: Boolean) {
        if (isLoggedIn) {
            binding.etSender.setText(savedUsername)
            binding.etSender.isEnabled = false
            binding.spinnerColor.isEnabled = false
            binding.btnAuth.text = "Logout"
            binding.etMessage.isEnabled = true
            binding.btnSend.isEnabled = true
            binding.btnFoto.isEnabled = true
        } else {
            binding.etSender.isEnabled = true
            binding.spinnerColor.isEnabled = true
            binding.btnAuth.text = "Mulai"
            binding.etMessage.isEnabled = false
            binding.btnSend.isEnabled = false
            binding.btnFoto.isEnabled = false
        }
    }

    private suspend fun loadMessages() {
        try {
            val messages = ChatClient.service.getMessages()
            if (messages != currentMessages) {
                val isNewMessageAdded = messages.size > currentMessages.size
                currentMessages = messages
                chatAdapter.updateData(currentMessages, savedUsername)

                if (isNewMessageAdded && currentMessages.isNotEmpty()) {
                    binding.rvChat.scrollToPosition(currentMessages.size - 1)
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun sendNewMessage(sender: String, message: String, colorHex: String) {
        lifecycleScope.launch {
            try {
                val newChat = ChatMessage(
                    sender = sender,
                    message = message,
                    color = colorHex
                )
                ChatClient.service.sendMessage(newChat)
                loadMessages()
            } catch (_: Exception) {
                Toast.makeText(
                    this@MainActivity,
                    "Gagal mengirim pesan",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private suspend fun loadGallery() {
        try {
            val photos = GalleryClient.service.getGallery()
            val latestTen = photos.takeLast(10).reversed()
            if (latestTen != currentGallery) {
                currentGallery = latestTen
                galleryAdapter.updateData(currentGallery)
            }
        } catch (_: Exception) {
        }
    }

    private fun sendNewPhoto(sender: String, imageUrl: String) {
        lifecycleScope.launch {
            try {
                val currentDate = SimpleDateFormat(
                    "yyyy-MM-dd HH:mm",
                    Locale.getDefault()
                ).format(Date())
                val newPhoto = GalleryItem(
                    sender = sender,
                    imageUrl = imageUrl,
                    date = currentDate
                )
                GalleryClient.service.postGallery(newPhoto)
                loadGallery()
            } catch (_: Exception) {
                Toast.makeText(
                    this@MainActivity,
                    "Gagal mengirim foto",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
}
