package com.example.myrealtimechatapp.util

import android.app.ActivityManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import com.example.myrealtimechatapp.data.CallRepositoryImpl
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class CallBackgroundService : Service() {

    private val serviceJob = Job()
    private val serviceScope = CoroutineScope(Dispatchers.IO + serviceJob)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val currentUid = try { FirebaseAuth.getInstance().currentUser?.uid ?: "" } catch (_: Exception) { "" }
        val currentEmail = try { FirebaseAuth.getInstance().currentUser?.email ?: "" } catch (_: Exception) { "" }
        val currentPhone = try { FirebaseAuth.getInstance().currentUser?.phoneNumber ?: "" } catch (_: Exception) { "" }

        if (currentUid.isNotEmpty()) {
            startCallListener(currentUid, currentEmail, currentPhone)
        }
        return START_STICKY
    }

    private fun isAppInForeground(): Boolean {
        return try {
            val am = applicationContext.getSystemService(ACTIVITY_SERVICE) as ActivityManager
            val appProcesses = am.runningAppProcesses ?: return false
            val packageName = applicationContext.packageName
            appProcesses.any { it.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND && it.processName == packageName }
        } catch (_: Exception) {
            false
        }
    }

    private fun startCallListener(uid: String, email: String, phone: String) {
        serviceScope.launch {
            CallRepositoryImpl().getIncomingCallsFlow(uid, email, phone).collect { session ->
                if (session != null && !isAppInForeground()) {
                    NotificationHelper.playRingtone(applicationContext)
                    NotificationHelper.sendIncomingCallNotification(applicationContext, session.callerName)
                } else if (session == null) {
                    NotificationHelper.cancelCallNotification(applicationContext)
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceJob.cancel()
        NotificationHelper.cancelCallNotification(applicationContext)
    }

    companion object {
        fun startService(context: Context) {
            try {
                val intent = Intent(context, CallBackgroundService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        fun stopService(context: Context) {
            try {
                val intent = Intent(context, CallBackgroundService::class.java)
                context.stopService(intent)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
