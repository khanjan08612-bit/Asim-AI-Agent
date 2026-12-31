package com.asim.aiagent

import android.Manifest
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Settings
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("AgentPrefs", Context.MODE_PRIVATE)

        val scroll = ScrollView(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 40, 40, 40)
        }
        scroll.addView(layout)

        val title = TextView(this).apply {
            text = "Personal WhatsApp AI Agent"
            textSize = 22f
            setPadding(0, 0, 0, 24)
        }
        layout.addView(title)

        val sw = CheckBox(this).apply {
            text = "Agent Chalu Karein (Tick = ON)"
            textSize = 18f
            setBackgroundColor(Color.parseColor("#E8F5E9"))
            setPadding(24, 24, 24, 24)
            isChecked = prefs.getBoolean("isAgentOn", false)
        }
        layout.addView(sw)

        val btnPermission = Button(this).apply {
            text = "1. WhatsApp Connect Karein (Permission ON)"
        }
        layout.addView(btnPermission)

        val etName = EditText(this).apply {
            hint = "Apna Naam Likhein (Maslan: Asim Khan)"
            setText(prefs.getString("userName", ""))
        }
        layout.addView(etName)

        val etKey = EditText(this).apply {
            hint = "Apni Gemini API Key Paste Karein"
            setText(prefs.getString("apiKey", ""))
        }
        layout.addView(etKey)

        val btnIgnored = Button(this).apply {
            text = "2. Ignored Contacts Chunein"
        }
        layout.addView(btnIgnored)

        val ign = prefs.getStringSet("ignoredNames", mutableSetOf())?.toMutableSet() ?: mutableSetOf()
        val tvIgn = TextView(this).apply {
            text = "Ignored: " + if (ign.isEmpty()) "Koi nahi" else ign.joinToString(", ")
            setPadding(0, 8, 0, 20)
        }
        layout.addView(tvIgn)

        val btnSave = Button(this).apply {
            text = "Settings Save Karein"
        }
        layout.addView(btnSave)

        val btnRefresh = Button(this).apply {
            text = "Aaj ki Report Dekhein"
        }
        layout.addView(btnRefresh)

        val tvRep = TextView(this).apply {
            text = prefs.getString("dailyReport", "Abhi tak koi message nahi aaya.")
            setBackgroundColor(Color.parseColor("#F5F5F5"))
            setPadding(20, 20, 20, 20)
        }
        layout.addView(tvRep)

        setContentView(scroll)

        try {
            val perms = if (Build.VERSION.SDK_INT >= 33) {
                arrayOf(Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.READ_CONTACTS)
            } else {
                arrayOf(Manifest.permission.READ_CONTACTS)
            }
            ActivityCompat.requestPermissions(this, perms, 1)
        } catch (_: Exception) {}

        btnPermission.setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            } catch (_: Exception) {
                Toast.makeText(this, "Phone Settings mein Notification Access kholein", Toast.LENGTH_LONG).show()
            }
        }

        sw.setOnCheckedChangeListener { _, on ->
            prefs.edit().putBoolean("isAgentOn", on).apply()
            try {
                val i = Intent(this, KeepAliveService::class.java)
                if (on) {
                    if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
                } else {
                    stopService(i)
                }
            } catch (_: Exception) {}
            Toast.makeText(this, if (on) "Agent ON Ho Gaya!" else "Agent OFF Ho Gaya!", Toast.LENGTH_SHORT).show()
        }

        btnIgnored.setOnClickListener {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "Pehle Contacts ki permission Allow karein", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val list = mutableListOf<String>()
            contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                null, null, null,
                ContactsContract.Contacts.DISPLAY_NAME + " ASC"
            )?.use { c ->
                val idx = c.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME)
                while (c.moveToNext()) {
                    if (idx >= 0) c.getString(idx)?.let { name -> if (!list.contains(name)) list.add(name) }
                }
            }
            val arr = list.toTypedArray()
            val chk = BooleanArray(arr.size) { i -> ign.contains(arr[i]) }
            AlertDialog.Builder(this)
                .setTitle("Ignored Contacts Tick Karein")
                .setMultiChoiceItems(arr, chk) { _, w, isChecked ->
                    if (isChecked) ign.add(arr[w]) else ign.remove(arr[w])
                }
                .setPositiveButton("OK") { _, _ ->
                    prefs.edit().putStringSet("ignoredNames", ign).apply()
                    tvIgn.text = "Ignored: " + if (ign.isEmpty()) "Koi nahi" else ign.joinToString(", ")
                }
                .show()
        }

        btnSave.setOnClickListener {
            prefs.edit()
                .putString("userName", etName.text.toString().trim())
                .putString("apiKey", etKey.text.toString().trim())
                .apply()
            Toast.makeText(this, "Settings Save Ho Gayin!", Toast.LENGTH_SHORT).show()
        }

        btnRefresh.setOnClickListener {
            tvRep.text = prefs.getString("dailyReport", "Abhi tak koi message nahi aaya.")
        }
    }
}
