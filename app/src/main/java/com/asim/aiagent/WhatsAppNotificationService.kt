package com.asim.aiagent

import android.app.Notification
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class WhatsAppNotificationService : NotificationListenerService() {
    private val client = OkHttpClient()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val counts = mutableMapOf<String, Int>()
    private val cooldown = mutableMapOf<String, Long>()
    private val memory = mutableMapOf<String, MutableList<String>>()

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val pkg = sbn?.packageName ?: return
        if (pkg != "com.whatsapp" && pkg != "com.whatsapp.w4b") return

        val prefs = getSharedPreferences("AgentPrefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("isAgentOn", false)) return

        val uName = prefs.getString("userName", "User") ?: "User"
        val key = prefs.getString("apiKey", "") ?: ""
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
        if (cd != 0L && now >= cd) {
            counts[sender] = 0
            cooldown[sender] = 0L
            memory[sender]?.clear()
        }

        val c = counts[sender] ?: 0
        if (c >= 10) {
            cooldown[sender] = now + 7200000L
            return
        }

        var rAct: Notification.Action? = null
        var rIn: RemoteInput? = null
        for (a in sbn.notification?.actions ?: return) {
            if (!a.remoteInputs.isNullOrEmpty()) {
                rAct = a
                rIn = a.remoteInputs[0]
                break
            }
        }
        if (rAct == null || rIn == null) return

        val tStr = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
        val old = prefs.getString("dailyReport", "") ?: ""
        prefs.edit().putString("dailyReport", ("[$tStr] $sender: $text\n" + old).take(3000)).apply()

        scope.launch {
            val h = memory.getOrPut(sender) { mutableListOf() }
            h.add("$sender: $text")
            if (h.size > 10) h.removeAt(0)

            val p = "Tum '$uName ka AI Agent' ho, $uName nahi. Sirf pehli baar taaruf karwana, baar baar mat dohrana. " +
                "Salam ke baghair Walaikum Assalam mat bolna. Aakhir mein faltu sawal mat puchna. " +
                "Samne wale ki zuban (Urdu, Punjabi, Pashto, English) mein mukhtasar jawab do.\n" + h.joinToString("\n")

            val rep = askGemini(key, p) ?: return@launch
            h.add("Agent: $rep")
            counts[sender] = c + 1
            if ((counts[sender] ?: 0) >= 10) {
                cooldown[sender] = System.currentTimeMillis() + 7200000L
            }

            val intent = Intent()
            val b = Bundle()
            b.putCharSequence(rIn.resultKey, rep)
            RemoteInput.addResultsToIntent(arrayOf(rIn), intent, b)
            try {
                rAct.actionIntent.send(this@WhatsAppNotificationService, 0, intent)
            } catch (_: Exception) {
            }
        }
    }

    private fun askGemini(key: String, prompt: String): String? {
        return try {
            val url = "https://googleapis.com"
            val part = JSONObject().put("text", prompt)
            val parts = JSONArray().put(part)
            val content = JSONObject().put("parts", parts)
            val contents = JSONArray().put(content)
            val j = JSONObject().put("contents", contents)

            val req = Request.Builder()
                .url(url)
                .post(j.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(req).execute().use { res ->
                val bodyStr = res.body?.string() ?: return null
                JSONObject(bodyStr)
                    .getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")
                    .trim()
            }
        } catch (_: Exception) {
            null
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
