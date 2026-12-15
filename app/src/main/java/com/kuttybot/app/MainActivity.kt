package com.kuttybot.app

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kuttybot.app.i18n.Lang
import com.kuttybot.app.i18n.LocaleHelper
import com.kuttybot.app.robot.Conn
import com.kuttybot.app.ui.AgentScreen
import com.kuttybot.app.ui.CodeScreen
import com.kuttybot.app.ui.DriveScreen
import com.kuttybot.app.ui.FaceScreen
import com.kuttybot.app.ui.GamesScreen
import com.kuttybot.app.ui.HomeScreen
import com.kuttybot.app.ui.KuttyTheme
import com.kuttybot.app.ui.OnboardingScreen
import com.kuttybot.app.ui.OwnerCodeDialog
import com.kuttybot.app.ui.Perms
import com.kuttybot.app.ui.RobotPickerDialog
import com.kuttybot.app.ui.SettingsScreen
import com.kuttybot.app.ui.TalkScreen

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()
    /** Language this Activity's resources were loaded in; a change in the app restarts the Activity. */
    private var shownLang: Lang = Lang.EN

    override fun attachBaseContext(base: Context) {
        shownLang = base.app.settings.lang
        super.attachBaseContext(LocaleHelper.wrap(base, shownLang))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)   // the phone is the robot's face
        setContent { KuttyTheme { AppRoot(vm, shownLang) { recreate() } } }
    }

    override fun onResume() {
        super.onResume()
        vm.refreshAlarmPermission()
    }
}

@Composable
fun AppRoot(vm: AppViewModel, shownLang: Lang, restart: () -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val conn by vm.robot.conn.collectAsState()

    LaunchedEffect(vm.lang) { if (vm.lang != shownLang) restart() }
    // the desk greeting uses the camera only if the user switched it on and allowed the camera
    LaunchedEffect(Unit) { if (vm.greet && Perms.granted(ctx, Perms.cam)) vm.startCamera(owner) }

    // face mode = full screen (no status / nav bars)
    LaunchedEffect(vm.screen) {
        val activity = ctx as? Activity ?: return@LaunchedEffect
        val ctl = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        if (vm.screen == Screen.FACE) {
            ctl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            ctl.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            ctl.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    BackHandler(enabled = vm.screen != Screen.FACE && vm.screen != Screen.ONBOARD) {
        vm.screen = when (vm.screen) {
            Screen.HOME -> Screen.FACE
            Screen.AGENT, Screen.CODE -> Screen.HOME
            else -> Screen.HOME
        }
    }

    when (vm.screen) {
        Screen.FACE -> FaceScreen(vm)
        else -> Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            when (vm.screen) {
                Screen.HOME -> HomeScreen(vm)
                Screen.DRIVE -> DriveScreen(vm)
                Screen.TALK -> TalkScreen(vm)
                Screen.GAMES -> GamesScreen(vm)
                Screen.AGENT -> AgentScreen(vm)
                Screen.CODE -> CodeScreen(vm)
                Screen.SETTINGS -> SettingsScreen(vm)
                Screen.ONBOARD -> OnboardingScreen(vm)
                Screen.FACE -> {}
            }
        }
    }

    if (conn == Conn.LOCKED) OwnerCodeDialog(vm)
    if (vm.showPicker) RobotPickerDialog(vm)
}
