package com.kuttybot.app.robot

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import com.kuttybot.app.R
import com.kuttybot.app.app

/**
 * Foreground service that keeps the app process (and so the robot link) alive while another app
 * is in front, e.g. after "open Claude". It only runs while the user wants the robot connected.
 */
class RobotService : Service() {
    companion object {
        private const val CHANNEL = "robot_link"
        private const val ID = 7
        private const val ACTION_STOP = "com.kuttybot.app.STOP_LINK"

        fun start(ctx: Context) {
            try { ctx.startForegroundService(Intent(ctx, RobotService::class.java)) } catch (e: Exception) { /* not allowed from background: link still works while the app is open */ }
        }
        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, RobotService::class.java)) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            app.robot.disconnect()
            stopSelf()
            return START_NOT_STICKY
        }
        val l = app.localized()
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CHANNEL, l.getString(R.string.notif_channel_link), NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, packageManager.getLaunchIntentForPackage(packageName), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, RobotService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle(app.robot.robotName)
            .setContentText(l.getString(R.string.notif_link_text))
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, l.getString(R.string.disconnect), stop).build())
            .build()
        try {
            ServiceCompat.startForeground(
                this, ID, n,
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0
            )
        } catch (e: Exception) {
            stopSelf()
        }
        return START_NOT_STICKY
    }
}
