package com.example.myrealtimechatapp.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.myrealtimechatapp.MainActivity
import com.example.myrealtimechatapp.R

object NotificationHelper {

    private var activeRingtone: Ringtone? = null
    private const val CHAT_CHANNEL_ID = "chat_notifications_high"
    private const val CALL_CHANNEL_ID = "call_notifications_high"

    fun initChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val chatChannel = NotificationChannel(
                CHAT_CHANNEL_ID,
                "Habesha Chat Notifications",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Realtime Chat Notifications"
                enableVibration(true)
                enableLights(true)
            }

            val callChannel = NotificationChannel(
                CALL_CHANNEL_ID,
                "Habesha Chat Call Notifications",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "High Priority Incoming Call Notifications"
                enableVibration(true)
                enableLights(true)
            }

            notificationManager.createNotificationChannel(chatChannel)
            notificationManager.createNotificationChannel(callChannel)
        }
    }

    fun playRingtone(context: Context) {
        try {
            if (activeRingtone == null) {
                val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                activeRingtone = RingtoneManager.getRingtone(context.applicationContext, ringtoneUri)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    activeRingtone?.isLooping = true
                }
                activeRingtone?.play()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun stopRingtone() {
        try {
            activeRingtone?.stop()
            activeRingtone = null
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun sendIncomingCallNotification(context: Context, callerName: String) {
        try {
            initChannels(context)
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }

            val pendingIntent = PendingIntent.getActivity(
                context,
                888,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CALL_CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("📞 ገቢ ጥሪ ከ $callerName")
                .setContentText("ለመመለስ ወይም ለመዝጋት ይጫኑ...")
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setContentIntent(pendingIntent)
                .build()

            notificationManager.notify(888, notification)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun cancelCallNotification(context: Context) {
        try {
            stopRingtone()
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.cancel(888)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun sendLocalNotification(context: Context, senderName: String, text: String) {
        try {
            initChannels(context)
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }

            val pendingIntent = PendingIntent.getActivity(
                context,
                System.currentTimeMillis().toInt(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHAT_CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("💬 $senderName")
                .setContentText(text)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(pendingIntent)
                .build()

            notificationManager.notify(System.currentTimeMillis().toInt(), notification)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
