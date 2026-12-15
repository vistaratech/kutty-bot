package com.kuttybot.app

import android.app.Application
import android.content.Context
import com.kuttybot.app.agent.ReminderStore
import com.kuttybot.app.data.Settings
import com.kuttybot.app.i18n.LocaleHelper
import com.kuttybot.app.robot.RobotBle
import com.kuttybot.app.robot.RobotService
import com.kuttybot.app.util.CrashLog
import com.kuttybot.app.vision.FaceTracker
import com.kuttybot.app.voice.Voice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * App-wide objects live here (not in the ViewModel), so the robot link survives the screen going away
 * and the foreground service, receivers and UI all share one robot connection.
 */
class KuttyApp : Application() {
    lateinit var settings: Settings
        private set
    lateinit var robot: RobotBle
        private set
    lateinit var voice: Voice
        private set
    lateinit var tracker: FaceTracker
        private set
    lateinit var reminders: ReminderStore
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        settings = Settings(this)
        robot = RobotBle(this, settings)
        voice = Voice(this).also { it.lang = settings.lang; it.rate = settings.voiceRate }
        tracker = FaceTracker(this)
        reminders = ReminderStore(this)
        scope.launch {
            robot.active.collect { on -> if (on) RobotService.start(this@KuttyApp) else RobotService.stop(this@KuttyApp) }
        }
    }

    /** Context in the user's chosen app language (for text made outside an Activity). */
    fun localized(): Context = LocaleHelper.wrap(this, settings.lang)
}

val Context.app: KuttyApp get() = applicationContext as KuttyApp
