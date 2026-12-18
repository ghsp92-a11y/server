package com.tokyvideo.proxy

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat

class ProxyService : Service() {
    companion object {
        var server: ProxyHttpServer? = null
        var isRunning = false

        fun showPickNotification(context: Context, pickId: String, query: String) {
            try {
                val channelId = "pick_channel"
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val ch = NotificationChannel(channelId, "Escolha no Google", NotificationManager.IMPORTANCE_HIGH)
                    nm?.createNotificationChannel(ch)
                }
                val intent = Intent(context, PickActivity::class.java).apply {
                    putExtra("pick_id", pickId)
                    putExtra("query", query)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                val pi = PendingIntent.getActivity(context, pickId.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                val notif = NotificationCompat.Builder(context, channelId)
                    .setContentTitle("Toque para escolher no Google")
                    .setContentText("Busca: " + query)
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentIntent(pi)
                    .setAutoCancel(true)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .build()
                nm?.notify(1001, notif)
            } catch (e: Exception) {}
        }
    }
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val channelId = "proxy_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(channelId, "Proxy Tokyvideo", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(ch)
        }
        val notif: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Tokyvideo Proxy rodando")
            .setContentText("Porta 8080 - aguardando o Roku")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()
        startForeground(1, notif)
        if (server == null) {
            server = ProxyHttpServer(applicationContext, 8080)
            server?.onLog = { msg -> LogBus.post(msg) }
            server?.start()
            isRunning = true
        }
    }
    override fun onDestroy() {
        server?.stopServer()
        server = null
        isRunning = false
        super.onDestroy()
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }
}
object LogBus {
    var listener: ((String) -> Unit)? = null
    fun post(msg: String) { listener?.invoke(msg) }
}
