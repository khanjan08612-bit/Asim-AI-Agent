package com.asim.aiagent
import android.app.*
import android.content.Intent
import android.os.*
import androidx.core.app.NotificationCompat
class KeepAliveService : Service() {
  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val cid = "ai_agent"
    if (Build.VERSION.SDK_INT >= 26) { getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(cid, "AI Agent", NotificationManager.IMPORTANCE_LOW)) }
    val n = NotificationCompat.Builder(this, cid).setContentTitle("AI Agent Active Hai").setContentText("WhatsApp ka khud jawab de raha hai").setSmallIcon(android.R.drawable.ic_dialog_info).build()
    startForeground(101, n)
    return START_STICKY
  }
  override fun onBind(intent: Intent?): IBinder? = null
}
