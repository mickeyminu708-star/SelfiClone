package com.selficlone.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.View
import android.widget.EditText
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.navigation.NavigationView
import com.selficlone.app.R
import com.selficlone.app.utils.CloneBrain
import com.selficlone.app.utils.CloneVoice
import com.selficlone.app.utils.Prefs
import com.selficlone.app.utils.SmsHelper
import kotlinx.coroutines.launch

/**
 * Main Aim: Command se receive / message / Clone baat
 * Clone user ki jagah kaam kare.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var drawerLayout: DrawerLayout
    private lateinit var cloneFullScreen: View
    private lateinit var tvCloneSpeaking: android.widget.TextView
    private lateinit var tvCloneStatus: android.widget.TextView
    private var receiveMode = false

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    private val listenLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val spoken = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()?.trim().orEmpty()
        if (spoken.isNotEmpty()) handleCommand(spoken)
        else tvCloneSpeaking.text = "Sunai nahi diya. Phir command bolo."
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        Prefs.loadIntoBrain(this)
        CloneVoice.init(this)

        drawerLayout = findViewById(R.id.drawerLayout)
        cloneFullScreen = findViewById(R.id.cloneFullScreen)
        tvCloneSpeaking = findViewById(R.id.tvCloneSpeaking)
        tvCloneStatus = findViewById(R.id.tvCloneStatus)

        findViewById<View>(R.id.btnMenu).setOnClickListener {
            drawerLayout.openDrawer(GravityCompat.START)
        }
        findViewById<MaterialButton>(R.id.btnHome).setOnClickListener {
            closeSession()
            drawerLayout.closeDrawers()
        }
        findViewById<MaterialButton>(R.id.btnVoiceVideoCall).setOnClickListener {
            openCommandSession()
        }
        findViewById<MaterialButton>(R.id.btnEndCloneCall).setOnClickListener {
            closeSession()
        }

        findViewById<NavigationView>(R.id.navView).setNavigationItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_feed_clone -> showFeedDialog()
                R.id.nav_driving -> toggleDriving()
                R.id.nav_settings -> showSettingsDialog()
            }
            drawerLayout.closeDrawers()
            true
        }

        askPermissions()
        refreshStatus()
    }

    private fun openCommandSession() {
        receiveMode = Prefs.isAutoReplyEnabled(this)
        cloneFullScreen.visibility = View.VISIBLE
        tvCloneSpeaking.text =
            "Clone command mode\n\nBolo:\n• receive on / off\n• message 98xxxxxxxx text\n• ya normal baat"
        CloneVoice.speak("Clone command mode. Command do.")
        startListening()
    }

    private fun closeSession() {
        CloneVoice.stop()
        cloneFullScreen.visibility = View.GONE
        refreshStatus()
    }

    private fun startListening() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Toast.makeText(this, "Mic permission chahiye", Toast.LENGTH_SHORT).show()
            askPermissions()
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Clone sun raha hai...")
        }
        try {
            listenLauncher.launch(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Speech open nahi hua", Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleCommand(spoken: String) {
        tvCloneSpeaking.text = "Command: $spoken\n\nClone kaam kar raha hai..."
        val lower = spoken.lowercase()

        when {
            lower.contains("receive on") || lower.contains("call receive") ||
            lower.contains("receive karo") || lower.contains("call utha") -> {
                Prefs.setAutoReplyEnabled(this, true)
                receiveMode = true
                val msg = "Receive mode on. Aane wali calls pe Clone jawab dega."
                tvCloneSpeaking.text = msg
                CloneVoice.speak(msg)
                refreshStatus()
            }

            lower.contains("receive off") || lower.contains("receive band") ||
            lower.contains("call band") -> {
                Prefs.setAutoReplyEnabled(this, false)
                receiveMode = false
                val msg = "Receive mode off."
                tvCloneSpeaking.text = msg
                CloneVoice.speak(msg)
                refreshStatus()
            }

            lower.contains("message") || lower.contains("sms") || lower.contains("msg") -> {
                val number = spoken.split(" ")
                    .find { it.length >= 10 && it.any { c -> c.isDigit() } }
                if (number == null) {
                    val msg = "Number nahi mila. Example: message 98xxxxxxxx main busy hoon"
                    tvCloneSpeaking.text = msg
                    CloneVoice.speak(msg)
                    return
                }
                lifecycleScope.launch {
                    val body = CloneBrain.generateReply(
                        situation = CloneBrain.Situation.GENERAL,
                        userOrCallerText = "User command: $spoken. Short SMS banao."
                    )
                    SmsHelper.sendSms(
                        this@MainActivity,
                        number.filter { it.isDigit() || it == '+' },
                        body
                    )
                    val msg = "Message bhej diya $number"
                    tvCloneSpeaking.text = "$msg\n\n$body"
                    CloneVoice.speak(msg)
                }
            }

            else -> {
                lifecycleScope.launch {
                    val situation = when {
                        Prefs.isDrivingMode(this@MainActivity) -> CloneBrain.Situation.DRIVING_CALL
                        receiveMode || Prefs.isAutoReplyEnabled(this@MainActivity) ->
                            CloneBrain.Situation.BUSY_CALL
                        else -> CloneBrain.Situation.CHAT
                    }
                    val reply = CloneBrain.generateReply(
                        situation = situation,
                        userOrCallerText = spoken,
                        callerInfo = "User/Caller"
                    )
                    tvCloneSpeaking.text = "Tum: $spoken\n\nClone: $reply"
                    CloneVoice.speak(reply) {
                        runOnUiThread { startListening() }
                    }
                }
            }
        }
    }

    private fun showFeedDialog() {
        val input = EditText(this).apply {
            hint = "Clone ko kya yaad rakhna hai?"
            setPadding(40, 30, 40, 30)
        }
        AlertDialog.Builder(this)
            .setTitle("Feed Clone")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val text = input.text.toString().trim()
                if (text.isNotEmpty()) {
                    Prefs.addFeedMemory(this, text)
                    Prefs.loadIntoBrain(this)
                    Toast.makeText(this, "Clone ne yaad kiya", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun toggleDriving() {
        val on = !Prefs.isDrivingMode(this)
        Prefs.setDrivingMode(this, on)
        refreshStatus()
        Toast.makeText(this, if (on) "Driving Mode ON" else "Driving Mode OFF", Toast.LENGTH_SHORT).show()
    }

    private fun showSettingsDialog() {
        val nameInput = EditText(this).apply {
            hint = "Your name"
            setText(Prefs.getUserName(this@MainActivity))
            setPadding(40, 20, 40, 10)
        }
        val keyInput = EditText(this).apply {
            hint = "Groq API key"
            setText(Prefs.getGroqKey(this@MainActivity))
            setPadding(40, 10, 40, 20)
        }
        val box = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(30, 20, 30, 10)
            addView(nameInput)
            addView(keyInput)
        }
        AlertDialog.Builder(this)
            .setTitle("Settings")
            .setView(box)
            .setPositiveButton("Save") { _, _ ->
                Prefs.setUserName(this, nameInput.text.toString().trim().ifEmpty { "User" })
                Prefs.setGroqKey(this, keyInput.text.toString().trim())
                Prefs.loadIntoBrain(this)
                Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun refreshStatus() {
        val driving = Prefs.isDrivingMode(this)
        val auto = Prefs.isAutoReplyEnabled(this)
        tvCloneStatus.text = when {
            driving && auto -> "Driving + Receive ON"
            auto -> "Receive ON — Clone active"
            driving -> "Driving Mode ON"
            else -> "Clone ready — command do"
        }
    }

    private fun askPermissions() {
        val needed = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.SEND_SMS,
            Manifest.permission.READ_PHONE_STATE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = needed.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray())
    }

    override fun onDestroy() {
        CloneVoice.stop()
        super.onDestroy()
    }
}
