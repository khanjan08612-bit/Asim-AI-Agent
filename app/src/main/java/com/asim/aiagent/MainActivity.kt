package com.asim.aiagent

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.*
import android.provider.*
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.text.*
import android.view.Gravity
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.*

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
        val sw = CheckBox(this).apply { text = "Agent Chalu Karein (Tick = ON)"; textSize = 18f; setTextColor(Color.WHITE); isChecked = prefs.getBoolean("isAgentOn", false) }
        val btnPerm = Button(this).apply { text = "1. WhatsApp Connect Karein" }
        val btnFiles = Button(this).apply { text = "2. Voice Notes Permission" }
        root.addView(sw); root.addView(btnPerm); root.addView(btnFiles)
        val rg = RadioGroup(this)
        rg.addView(RadioButton(this).apply { text = "Normal WhatsApp"; id = 1001; setTextColor(Color.WHITE) })
        rg.addView(RadioButton(this).apply { text = "WhatsApp Business"; id = 1002; setTextColor(Color.WHITE) })
        rg.addView(RadioButton(this).apply { text = "Dono WhatsApp"; id = 1003; setTextColor(Color.WHITE) })
        rg.check(when (prefs.getString("waMode", "normal")) { "business" -> 1002; "both" -> 1003; else -> 1001 })
        root.addView(rg)
        val etName = EditText(this).apply { hint = "Apna Naam"; setText(prefs.getString("userName", "")); setBackgroundColor(Color.WHITE) }
        val etKey = EditText(this).apply { hint = "API Key"; setText(prefs.getString("apiKey", "")); setBackgroundColor(Color.WHITE) }
        val etHukum = EditText(this).apply { hint = "Khas Paigham"; setText(prefs.getString("customInstruction", "")); setBackgroundColor(Color.WHITE) }
        val btnIgn = Button(this).apply { text = "3. Ignored Contacts (Search)" }
        val ign = prefs.getStringSet("ignoredNames", mutableSetOf())?.toMutableSet() ?: mutableSetOf()
        val tvIgn = TextView(this).apply { text = "Ignored (${ign.size}): " + ign.joinToString(", "); setTextColor(Color.WHITE) }
        val btnSave = Button(this).apply { text = "Settings Save Karein" }
        root.addView(etName); root.addView(etKey); root.addView(etHukum); root.addView(btnIgn); root.addView(tvIgn); root.addView(btnSave)
        val btn1h = Button(this).apply { text = "Pichle 1 Ghante ki Report" }
        val btn24h = Button(this).apply { text = "Pichle 24 Ghante ki Report" }
        val btnSpeak = Button(this).apply { text = "Report Bol Kar Sunaein" }
        val btnMic = Button(this).apply { text = "Bol Kar AI ko Hukum Dein" }
        tvCmd = TextView(this).apply { text = "Hukum: " + (prefs.getString("customInstruction", "") ?: ""); setTextColor(Color.WHITE) }
        tvRep = TextView(this).apply { text = getReport(24); setBackgroundColor(Color.WHITE); setPadding(20, 20, 20, 20) }
        root.addView(btn1h); root.addView(btn24h); root.addView(btnSpeak); root.addView(btnMic); root.addView(tvCmd); root.addView(tvRep)
        root.addView(TextView(this).apply { text = "Created by Asim Khan"; setTextColor(Color.WHITE); gravity = Gravity.CENTER; setPadding(0, 20, 0, 20) })
        setContentView(scroll)
        try { ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.RECORD_AUDIO), 1) } catch (_: Exception) {}
        btnPerm.setOnClickListener { try { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } catch (_: Exception) {} }
        btnFiles.setOnClickListener { if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) { try { startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))) } catch (_: Exception) {} } }
        sw.setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean("isAgentOn", on).apply(); try { val i = Intent(this, KeepAliveService::class.java); if (on) { if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i) } else stopService(i) } catch (_: Exception) {} }
        btnIgn.setOnClickListener {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return@setOnClickListener
            val all = mutableListOf<String>()
            contentResolver.query(ContactsContract.Contacts.CONTENT_URI, null, null, null, ContactsContract.Contacts.DISPLAY_NAME + " ASC")?.use { c -> val i = c.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME); while (c.moveToNext()) if (i >= 0) c.getString(i)?.let { if (!all.contains(it)) all.add(it) } }
            val dl = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(30, 20, 30, 10) }
            val sb = EditText(this).apply { hint = "Search..." }; dl.addView(sb)
            val filt = all.toMutableList()
            val lv = ListView(this).apply { choiceMode = ListView.CHOICE_MODE_MULTIPLE }
            val ad = ArrayAdapter(this, android.R.layout.simple_list_item_multiple_choice, filt); lv.adapter = ad
            fun sync() { for (i in filt.indices) lv.setItemChecked(i, ign.contains(filt[i])) }; sync()
            lv.setOnItemClickListener { _, _, pos, _ -> val n = filt[pos]; if (lv.isItemChecked(pos)) ign.add(n) else ign.remove(n) }
            sb.addTextChangedListener(object : TextWatcher { override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}; override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) { val q = s?>toString()?.trim()?.lowercase() ?: ""; filt.clear(); filt.addAll(if (q.isEmpty()) all else all.filter { it.lowercase().contains(q) }); ad.notifyDataSetChanged(); sync() }; override fun afterTextChanged(s: Editable?) {} })
            dl.addView(lv)
            AlertDialog.Builder(this).setTitle("Ignored Contacts").setView(dl).setPositiveButton("OK") { _, _ -> prefs.edit().putStringSet("ignoredNames", ign).apply(); tvIgn.text = "Ignored (${ign.size}): " + ign.joinToString(", ") }.show()
        }
        btnSave.setOnClickListener { val m = when (rg.checkedRadioButtonId) { 1002 -> "business"; 1003 -> "both"; else -> "normal" }; val cmd = etHukum.text.toString().trim(); prefs.edit().putString("waMode", m).putString("userName", etName.text.toString().trim()).putString("apiKey", etKey.text.toString().trim()).putString("customInstruction", cmd).apply(); tvCmd.text = "Hukum: $cmd"; Toast.makeText(this, "Saved!", Toast.LENGTH_SHORT).show() }
        btn1h.setOnClickListener { tvRep.text = getReport(1) }
        btn24h.setOnClickListener { tvRep.text = getReport(24) }
        btnSpeak.setOnClickListener { tts?.speak(tvRep.text.toString(), TextToSpeech.QUEUE_FLUSH, null, "r") }
        btnMic.setOnClickListener { val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply { putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM); putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ur-PK") }; try { startActivityForResult(i, 2002) } catch (_: Exception) {} }
    }
    override fun onActivityResult(req: Int, res: Int, data: Intent?) { super.onActivityResult(req, res, data); if (req == 2002 && res == Activity.RESULT_OK) { val sp = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS))?.firstOrNull() ?: return; tvCmd.text = "Hukum: $sp"; getSharedPreferences("AgentPrefs", Context.MODE_PRIVATE).edit().putString("customInstruction", sp).apply(); tts?.speak("Hukum save ho gaya: $sp", TextToSpeech.QUEUE_FLUSH, null, "c") } }
    override fun onInit(s: Int) { if (s == TextToSpeech.SUCCESS) tts?.setLanguage(Locale("ur", "PK")) }
    override fun onDestroy() { tts?.stop(); tts?.shutdown(); super.onDestroy() }
}
