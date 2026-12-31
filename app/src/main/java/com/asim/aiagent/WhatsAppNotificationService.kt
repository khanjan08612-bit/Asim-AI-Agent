package com.asim.aiagent

import android.app.Notification
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Environment
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Base64
import kotlinx.coroutines.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class WhatsAppNotificationService : NotificationListenerService() {
    private val client = OkHttpClient()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val counts = mutableMapOf<String, Int>()
    private val cooldown = mutableMapOf<String, Long>()
    private val memory = mutableMapOf<String, MutableList<String>>()

    private fun logReport(prefs: android.content.SharedPreferences, msg: String) {
        val now = System.currentTimeMillis()
        val old = prefs.getString("reportLogs", "") ?: ""
        val lines = ("$now||$msg\n" + old).split("\n").filter { it.isNotBlank() }.take(150)
        prefs.edit().putString("reportLogs", lines.joinToString("\n")).apply()
    }
    private fun findLatestVoiceNote(pkg: String): File? {
        val basePaths = if (pkg == "com.whatsapp.w4b") listOf(File(Environment.getExternalStorageDirectory(), "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/WhatsApp Business Voice Notes"), File(Environment.getExternalStorageDirectory(), "WhatsApp Business/Media/WhatsApp Business Voice Notes")) else listOf(File(Environment.getExternalStorageDirectory(), "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Voice Notes"), File(Environment.getExternalStorageDirectory(), "WhatsApp/Media/WhatsApp Voice Notes"))
        var latestFile: File? = null; var latestTime = 0L; val now = System.currentTimeMillis()
        for (dir in basePaths) { if (!dir.exists() || !dir.isDirectory) continue; dir.walkTopDown().maxDepth(3).forEach { f -> if (f.isFile && (f.name.endsWith(".opus") || f.name.endsWith(".ogg") || f.name.endsWith(".m4a")) && now - f.lastModified() < 20000L && f.lastModified() > latestTime) { latestTime = f.lastModified(); latestFile = f } } }
        return latestFile
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val pkg = sbn?.packageName ?: return
        if (pkg != "com.whatsapp" && pkg != "com.whatsapp.w4b") return
        val prefs = getSharedPreferences("AgentPrefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("isAgentOn", false)) return
        val waMode = prefs.getString("waMode", "normal") ?: "normal"
        if (waMode == "normal" && pkg != "com.whatsapp") return
        if (waMode == "business" && pkg != "com.whatsapp.w4b") return

        val uName = prefs.getString("userName", "User") ?: "User"
        val key = prefs.getString("apiKey", "")?.trim() ?: ""
        val customHukum = prefs.getString("customInstruction", "")?.trim() ?: ""
        if (key.isEmpty()) return
        val ex = sbn.notification?.extras ?: return
        val sender = ex.getString(Notification.EXTRA_TITLE)?.trim() ?: return
        val text = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim() ?: return
        if (sender == "WhatsApp" || sender == "WhatsApp Business" || text.contains("new messages")) return
        val ign = prefs.getStringSet("ignoredNames", emptySet()) ?: emptySet()
        if (ign.any { sender.equals(it, ignoreCase = true) }) return
        val now = System.currentTimeMillis()
        val cd = cooldown[sender] ?: 0L
        if (cd > now) return
        if (cd != 0L && now >= cd) { counts[sender] = 0; cooldown[sender] = 0L; memory[sender]?.clear() }
        val c = counts[sender] ?: 0
        if (c >= 10) { cooldown[sender] = now + 7200000L; return }

        var rAct: Notification.Action? = null
        var rIn: RemoteInput? = null
        for (a in sbn.notification?.actions ?: return) { if (!a.remoteInputs.isNullOrEmpty()) { rAct = a; rIn = a.remoteInputs[0]; break } }
        if (rAct == null || rIn == null) return

        val isVoiceNote = text.contains("Voice message", ignoreCase = true) || text.contains("\uD83C\uDDF8")
        val appLabel = if (pkg == "com.whatsapp.w4b") "Business" else "Normal"
        logReport(prefs, "[$appLabel] $sender: $text")

        scope.launch {
            val h = memory.getOrPut(sender) { mutableListOf() }
            var audioBase64: String? = null
            if (isVoiceNote) {
                delay(1500)
                val vFile = findLatestVoiceNote(pkg)
                if (vFile != null && vFile.canRead()) { audioBase64 = Base64.encodeToString(vFile.readBytes(), Base64.NO_WRAP); h.add("$sender: [Voice Note bheji]") } else { h.add("$sender: [Voice Note bheji]") }
            } else { h.add("$sender: $text") }
            if (h.size > 10) h.removeAt(0)
            val extraRule = if (customHukum.isNotEmpty()) "Malik ka khaas hukum hai ke logon ko yeh baat zaroor batani hai: '$customHukum'. " else ""
            val p = "Tum '$uName ka AI Agent' ho, $uName nahi. $extraRuleSirf pehli baar taaruf karwana, baar baar mat dohrana. Salam ke baghair Walaikum Assalam mat bolna. Aakhir mein faltu sawal mat puchna. Samne wale ki zuban (Urdu, Punjabi, Pashto, English) mein mukhtasar jawab do.\n" + h.joinToString("\n")
            val rep = askGemini(key, p, audioBase64, prefs) ?: return@launch
            h.add("Agent: $rep")
            counts[sender] = c + 1
            if ((counts[sender] ?: 0) >= 10) cooldown[sender] = System.currentTimeMillis() + 7200000L
            val intent = Intent(); val b = Bundle(); b.putCharSequence(rIn.resultKey, rep); RemoteInput.addResultsToIntent(arrayOf(rIn), intent, b)
            try { rAct.actionIntent.send(this@WhatsAppNotificationService, 0, intent); logReport(prefs, "Jawab Bheja ($sender): $rep") } catch (e: Exception) { logReport(prefs, "Reply Error: ${e.message}") }
        }
    }

    private fun askGemini(key: String, prompt: String, audioBase64: String?, prefs: android.content.SharedPreferences): String? {
        return try {
            val host = "generativelanguage" + ".googleapis.com"
            val url = "https://$host/v1beta/models/gemini-3.5-flash-lite:generateContent?key=$key"
            val partsArr = JSONArray()
            if (audioBase64 != null) { partsArr.put(JSONObject().put("inline_data", JSONObject().put("mime_type", "audio/ogg").put("data", audioBase64)))
}
            partsArr.put(JSONObject().put("text", prompt))
            val j = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", partsArr)))
            val req = Request.Builder().url(url).addHeader("x-goog-api-key", key).post(j.toString().toRequestBody("application/json".toMediaType())).build()
            client.newCall(req).execute().use { res -> val bodyStr = res.body?.string() ?: return null; if (!res.isSuccessful) { logReport(prefs, "API Error (${res.code}): ${bodyStr.take(100)}"); return null }; JSONObject(bodyStr).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text").trim() }
        } catch (e: Exception) { logReport(prefs, "Net Error: ${e.message}"); null }
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }
}
