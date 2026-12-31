package com.asim.aiagent

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.ContactsContract
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private lateinit var tvCmd: TextView
    private lateinit var tvRep: TextView

    private fun getReport(hrs: Int): String {
        val raw = getSharedPreferences("AgentPrefs", Context.MODE_PRIVATE).getString("reportLogs", "") ?: ""
        if (raw.isEmpty()) return "Abhi tak koi message nahi aaya."
        val cut = System.currentTimeMillis() - (hrs * 3600000L)
        val fmt = SimpleDateFormat("hh:mm a", Locale.getDefault())
        val sb = StringBuilder()
        for (l in raw.split("\n")) {
            val p = l.split("||")
            if (p.size == 2 && (p[0].toLongOrNull() ?: 0L) >= cut) sb.append("[${fmt.format(Date(p[0].toLong()))}] ${p[1]}\n")
        }
        return sb.toString().trim().ifEmpty { "Pichle $hrs ghante mein koi message nahi aaya." }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        val prefs = getSharedPreferences("AgentPrefs", Context.MODE_PRIVATE)
        val scroll = ScrollView(this).apply { background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#0F2027"), Color.parseColor("#2C5364"))) }
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 48, 40, 48) }
        scroll.addView(root)
        root.addView(TextView(this).apply { text = "Personal WhatsApp AI Agent"; textSize = 22f; setTextColor(Color.WHITE); setTypeface(null, Typeface.BOLD); gravity = Gravity.CENTER; setPadding(0, 0, 0, 24) })
        fun card(): LinearLayout { val bg = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = 28f }; return LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = bg; setPadding(32, 28, 32, 28); layoutParams = LinearLayout.LayoutParams(-1, -2) } }
        val c1 = card()
        val sw = CheckBox(this).apply { text = "Agent Chalu Karein (Tick = ON)"; textSize = 18f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#1B5E20")); setBackgroundColor(Color.parseColor("#E8F5E9")); setPadding(24, 24, 24, 24); isChecked = prefs.getBoolean("isAgentOn", false) }
        c1.addView(sw)
        val btnPerm = Button(this).apply { text = "1. WhatsApp Connect Karein (Notification ON)"; setBackgroundColor(Color.parseColor("#00796B")); setTextColor(Color.WHITE) }
        c1.addView(btnPerm)
        val btnFiles = Button(this).apply { text = "2. Voice Notes Sunne ki Permission ON Karein"; setBackgroundColor(Color.parseColor("#00695C")); setTextColor(Color.WHITE) }
        c1.addView(btnFiles)
        root.addView(c1)

        val c2 = card()
        c2.addView(TextView(this).apply { text = "Konsa WhatsApp Chalana Hai:"; textSize = 16f; setTypeface(null, Typeface.BOLD) })
        val rg = RadioGroup(this).apply { addView(RadioButton(this).apply { text = "Sirf Normal WhatsApp"; id = 1001 }); addView(RadioButton(this).apply { text = "Sirf WhatsApp Business"; id = 1002 }); addView(RadioButton(tis@MainActivity).apply { text = "Dono WhatsApp (Normal + Business)"; id = 1003 }) }
        rg.check(when (prefs.getString("waMode", "normal")) { "business" -> 1002; "both" -> 1003; else -> 1001 })
        c2.addView(rg)
        val etName = EditText(this).apply { hint = "Apna Naam Likhein (Maslan: Asim Khan)"; setText(prefs.getString("userName", "")) }
        val etKey = EditText(this).apply { hint = "Apni Gemini API Key Paste Karein"; setText(prefs.getString("apiKey", "")) }
        val etHukum = EditText(this).apply { hint = "Khas Paigham (Jo AI sab ko bataye)"; setText(prefs.getString("customInstruction", "")) }
        c2.addView(etName); c2.addView(etKey); c2.addView(etHukum)
        val btnIgn = Button(this).apply { text = "3. Ignored Contacts Chunein (Search)"; setBackgroundColor(Color.parseColor("#37474F")); setTextColor(Color.WHITE) }
        val ign = prefs.getStringSet("ignoredNames", mutableSetOf())?.toMutableSet() ?: mutableSetOf()
        val tvIgn = TextView(this).apply { text = "Ignored (${ign.size}): " + if (ign.isEmpty()) "Koi nahi" else ign.joinToString(", "); setPadding(0, 8, 0, 16) }
        val btnSave = Button(this).apply { text = "Settings Save Karein"; setBackgroundColor(Color.parseColor("#1565C0")); setTextColor(Color.WHITE) }
        c2.addView(btnIgn); c2.addView(tvIgn); c2.addView(btnSave)
        root.addView(c2)

        val c3 = card()
        val btn1h = Button(this).apply { text = "Pichle 1 Ghante ki Report"; setBackgroundColor(Color.parseColor("#00838F")); setTextColor(Color.WHITE) }
        val btn24h = Button(this).apply { text = "Pichle 24 Ghante ki Report"; setBackgroundColor(Color.parseColor("#0277BD")); setTextColor(Color.WHITE) }
        val btnSpeak = Button(this).apply { text = "Report Bol Kar Sunaein"; setBackgroundColor(Color.parseColor("#D84315")); setTextColor(Color.WHITE) }
        val btnMic = Button(this).apply { text = "Bol Kar AI ko Hukum Dein"; setBackgroundColor(Color.parseColor("#6A1B9A")); setTextColor(Color.WHITE) }
        tvCmd = TextView(this).apply { text = "Hukum: " + (prefs.getString("customInstruction", "Koi nahi") ?: "Koi nahi"); setPadding(0, 8, 0, 8) }
        tvRep = TextView(this).apply { text = getReport(24); setBackgroundColor(Color.parseColor("#ECEFF1")); setPadding(20, 20, 20, 20) }
        c3.addView(btn1h); c3.addView(btn24h); c3.addView(btnSpeak); c3.addView(btnMic); c3.addView(tvCmd); c3.addView(tvRep)
        root.addView(c3)

        root.addView(TextView(this).apply { text = "Created by Asim Khan"; textSize = 15f; setTextColor(Color.parseColor("#B2DFDB")); setTypeface(null, Typeface.BOLD); gravity = Gravity.CENTER; setPadding(0, 12, 0, 24) })
        setContentView(scroll)
        try { val p = if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.READ_CONTACTS, Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_MEDIA_AUDIO) else arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.RECORD_AUDIO); ActivityCompat.requestPermissions(this, p, 1) } catch (_: Exception) {}
        btnPerm.setOnClickListener { try { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } catch (_: Exception) {} }
        btnFiles.setOnClickListener { if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) { try { startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))) } catch (_: Exception) { startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) } } else Toast.makeText(this, "Files Permission ON Hai!", Toast.LENGTH_SHORT).show() }
        
        sw.setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean("isAgentOn", on).apply(); try { val i = Intent(this, KeepAliveService::class.java); if (on) { if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i) } else stopService(i) } catch (_: Exception) {} }
        btnIgn.setOnClickListener {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return@setOnClickListener
            val all = mutableListOf<String>()
            contentResolver.query(ContactsContract.Contacts.CONTENT_URI, null, null, null, ContactsContract.Contacts.DISPLAY_NAME > " ASC")?.use { c -> val i = c.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME); while (c.moveToNext()) if (i >= 0) c.getString(i)?.let { if (!all.contains(it)) all.add(it) } }
            val dl = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(30, 20, 30, 10) }
            val sb = EditText(this).apply { hint = "Search contact..." }; dl.addView(sb)
            val filt = all.toMutableList()
            val lv = ListView(this).apply { choiceMode = ListView.CHOICE_MODE_MULTIPLE }
            val ad = ArrayAdapter(this, android.R.layout.simple_list_item_multiple_choice, filt); lv.adapter = ad
            fun sync() { for (i in filt.indices) lv.setItemChecked(i, ign.contains(filt[i])) }; sync()
            lv.setOnItemClickListener { _, _, pos, _ -> val n = filt[pos]; if (lv.isItemChecked(pos)) ign.add(n) else ign.remove(n) }
            sb.addTextChangedListener(object : TextWatcher { override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}; override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) { val q = s?.toString()?.trim()?.lowercase() ?: ""; filt.clear(); filt.addAll(if (q.isEmpty()) all else all.filter { it.lowercase().contains(q) }); ad.notifyDataSetChanged(); sync() }; override fun afterTextChanged(s: Editable?) {} })
            dl.addView(lv)
            AlertDialog.Builder(this).setTitle("Ignored Contacts").setView(dl).setPositiveButton("OK") { _, _ -> prefs.edit().putStringSet("ignoredNames", ign).apply(); tvIgn.text = "Ignored (${ign.size}): " + if (ign.isEmpty()) "Koi nahi" else ign.joinToString(", ") }.show()
        }
        btnSave.setOnClickListener { val m = when (rg.checkedRadioButtonId) { 1002 -> "business"; 1003 -> "both"; else -> "normal" }; val cmd = etHukum.text.toString().trim(); prefs.edit().putString("waMode", m).putString("userName", etName.text.toString().trim()).putString("apiKey", etKey.text.toString().trim()).putString("customInstruction", cmd).apply(); tvCmd.text = "Hukum: " + cmd.ifEmpty { "Koi nahi" }; Toast.makeText(this, "Settings Save Ho Gayin!", Toast.LENGTH_SHORT).show() }
        btn1h.setOnClickListener { tvRep.text = getReport(1) }
        btn24h.setOnClickListener { tvRep.text = getReport(24) }
        btnSpeak.setOnClickListener { tts?.speak(tvRep.text.toString(), TextToSpeech.QUEUE_FLUSH, null, "r") }
        btnMic.setOnClickListener { val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply { putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM); putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ur-PK") };G'7F'D7FfGf%&W7VB#"6F6W6WFТТfW'&FRgV7FfG&W7VB&WB&W3BFFFVC7WW"7FfG&W7VB&W&W2FFb&W#"bb&W27FfG$U5TEf7FFvWE7G&t'&Ɨ7DWG&&V6v旦W$FVBUE$$U5TE2f'7D$V&WGW&Gd6BFWB$VVӢG7 vWE6&VE&VfW&V6W2$vVE&Vg2"6FWBDU$dDRVFBWE7G&r&7W7FԖ7G'V7F"7ǒGG37V$6&VV6fRvG7"FWEF7VV6TUTUdU4V&2"ТТfW'&FRgVB3Bb2FWEF7VV65T44U52GG36WDwVvR6R'W""%"ТfW'&FRgVFW7G&GG37FGG36WFFvₓ7WW"FW7G&ЧР