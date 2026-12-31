package com.asim.aiagent

import android.Manifest
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Settings
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val prefs = getSharedPreferences("AgentPrefs", Context.MODE_PRIVATE)
        val sw = findViewById<CheckBox>(R.id.switchAgent)
        val etName = findViewById<EditText>(R.id.etUserName)
        val etKey = findViewById<EditText>(R.id.etApiKey)
        val tvIgn = findViewById<TextView>(R.id.tvIgnoredList)
        val tvRep = findViewById<TextView>(R.id.tvReport)

        etName.setText(prefs.getString("userName", ""))
        etKey.setText(prefs.getString("apiKey", ""))
        sw.isChecked = prefs.getBoolean("isAgentOn", false)

        val ign = prefs.getStringSet("ignoredNames", mutableSetOf())?.toMutableSet() ?: mutableSetOf()
        tvIgn.text = "Ignored: " + if (ign.isEmpty()) "Koi nahi" else ign.joinToString(", ")
        tvRep.text = prefs.getString("dailyReport", "Abhi tak koi message nahi aaya.")

        try {
            val perms = if (Build.VERSION.SDK_INT >= 33) {
                arrayOf(Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.READ_CONTACTS)
            } else {
                arrayOf(Manifest.permission.READ_CONTACTS)
            }
            ActivityCompat.requestPermissions(this, perms, 1)
        } catch (_: Exception) {
        }

        findViewById<Button>(R.id.btnPermission).setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            } catch (_: Exception) {
                Toast.makeText(this, "Settings mein Notification Access kholein", Toast.LENGTH_LONG).show()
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
            } catch (_: Exception) {
            }
            Toast.makeText(this, if (on) "Agent ON Ho Gaya!" else "Agent OFF Ho Gaya!", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btnIgnoredContacts).setOnClickListener {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "Pehle Contacts ki permission Allow karein", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val list = mutableListOf<String>()
            contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                null,
                null,
                null,
                ContactsContract.Contacts.DISPLAY_NAME + " ASC"
            )?.use { c ->
                val idx = c.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME)
                while (c.moveToNext()) {
                    if (idx >= 0) {
                        c.getString(idx)?.let { name ->
                            if (!list.contains(name)) list.add(name)
                        }
                    }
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

        findViewById<Button>(R.id.btnSave).setOnClickListener {
            prefs.edit()
                .putString("userName", etName.text.toString().trim())
                .putString("apiKey", etKey.text.toString().trim())
                .apply()
            Toast.makeText(this, "Settings Save Ho Gayin!", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btnRefreshReport).setOnClickListener {
            tvRep.text = prefs.getString("dailyReport", "Abhi tak koi message nahi aaya.")
        }
    }
}
