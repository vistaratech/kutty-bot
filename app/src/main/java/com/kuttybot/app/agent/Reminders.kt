package com.kuttybot.app.agent

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.text.format.DateFormat
import com.kuttybot.app.R
import com.kuttybot.app.app
import kotlinx.coroutines.flow.MutableSharedFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.Calendar

/** A daily reminder. [doneOn] is the day it was ticked, so the tick clears itself the next day. */
data class Reminder(val id: Int, val hour: Int, val minute: Int, val text: String, val doneOn: String? = null) {
    fun doneToday(today: LocalDate = LocalDate.now()) = doneOn == today.toString()

    /** 12 or 24 hour, as the phone is set. */
    fun timeLabel(ctx: Context): String {
        val c = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute) }
        return DateFormat.getTimeFormat(ctx).format(c.time)
    }

    companion object {
        /** Next time a daily reminder at [hour]:[minute] fires, strictly after [now]. Pure, unit tested. */
        fun nextTrigger(now: LocalDateTime, hour: Int, minute: Int): LocalDateTime {
            val today = now.toLocalDate().atTime(LocalTime.of(hour, minute))
            return if (today.isAfter(now)) today else today.plusDays(1)
        }
    }
}

/** Daily reminders, stored on the phone. The robot says them out loud; a notification also fires. */
class ReminderStore(private val ctx: Context) {
    private val prefs = ctx.getSharedPreferences("kutty_reminders", Context.MODE_PRIVATE)
    private val am get() = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun load(): List<Reminder> {
        val arr = try { JSONArray(prefs.getString("list", "[]")) } catch (e: Exception) { JSONArray() }
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Reminder(o.getInt("id"), o.getInt("h"), o.getInt("m"), o.getString("t"), o.optString("d").takeIf { d -> d.length == 10 })
        }.sortedBy { it.hour * 60 + it.minute }
    }

    private fun write(list: List<Reminder>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("h", it.hour).put("m", it.minute).put("t", it.text).put("d", it.doneOn ?: "")) }
        prefs.edit().putString("list", arr.toString()).apply()
    }

    fun add(hour: Int, minute: Int, text: String): List<Reminder> {
        val list = load().toMutableList()
        val id = (list.maxOfOrNull { it.id } ?: 0) + 1
        val r = Reminder(id, hour, minute, text.trim())
        list.add(r)
        write(list); schedule(r)
        return load()
    }

    fun toggle(id: Int): List<Reminder> {
        val today = LocalDate.now().toString()
        write(load().map { if (it.id == id) it.copy(doneOn = if (it.doneOn == today) null else today) else it })
        return load()
    }

    fun remove(id: Int): List<Reminder> {
        cancel(id)
        write(load().filter { it.id != id })
        return load()
    }

    fun clear() { load().forEach { cancel(it.id) }; prefs.edit().clear().apply() }

    /** After a reboot, an update, a clock change, or when exact alarms get allowed. */
    fun rescheduleAll() = load().forEach { schedule(it) }

    fun get(id: Int): Reminder? = load().firstOrNull { it.id == id }

    /** Exact alarms need the user's OK on Android 12+ (Settings > Alarms & reminders). */
    fun canExact(): Boolean = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()

    private fun pending(id: Int): PendingIntent {
        val i = Intent(ctx, ReminderReceiver::class.java).putExtra("id", id)
        return PendingIntent.getBroadcast(ctx, id, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun schedule(r: Reminder) {
        val at = Reminder.nextTrigger(LocalDateTime.now(), r.hour, r.minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        try {
            if (canExact()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(r.id))
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(r.id))
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(r.id))
        }
    }

    private fun cancel(id: Int) = am.cancel(pending(id))
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val store = ReminderStore(context)
        val r = store.get(intent.getIntExtra("id", -1)) ?: return
        store.schedule(r)                 // again tomorrow
        if (r.doneToday()) return         // already ticked off today: stay quiet
        val l = context.app.localized()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel("kutty", l.getString(R.string.notif_channel_reminders), NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(
            context, 0,
            context.packageManager.getLaunchIntentForPackage(context.packageName),
            PendingIntent.FLAG_IMMUTABLE
        )
        val n = android.app.Notification.Builder(context, "kutty")
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(l.getString(R.string.notif_reminder_title, context.app.settings.robotName))
            .setContentText(r.text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try { nm.notify(r.id, n) } catch (e: SecurityException) { /* notifications not allowed */ }
        DueBus.due.tryEmit(r.text)
    }
}

/** Puts reminders back after a reboot, an app update or a clock / time zone change. */
class BootReceiver : BroadcastReceiver() {
    private val actions = setOf(
        Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED,
        Intent.ACTION_TIMEZONE_CHANGED, AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
    )

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in actions) return
        ReminderStore(context).rescheduleAll()
    }
}

/** Lets the open app hear a reminder fire, so the robot can say it. */
object DueBus {
    val due = MutableSharedFlow<String>(extraBufferCapacity = 4)
}
