package com.kuttybot.app.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.kuttybot.app.AppViewModel
import com.kuttybot.app.BuildConfig
import com.kuttybot.app.R
import com.kuttybot.app.Screen
import com.kuttybot.app.brain.AiProvider
import com.kuttybot.app.brain.AiTier
import com.kuttybot.app.robot.Conn
import com.kuttybot.app.robot.Protocol
import com.kuttybot.app.util.CrashLog
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    val conn by vm.robot.conn.collectAsState()
    val t by vm.robot.telem.collectAsState()
    val reply by vm.robot.reply.collectAsState()
    val info by vm.robot.info.collectAsState()
    val legacy by vm.robot.legacy.collectAsState()
    val ota by vm.robot.otaProgress.collectAsState()
    val runner = rememberPermissionRunner()
    var showCode by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var crash by remember { mutableStateOf(CrashLog.read(ctx)) }
    val pickBin = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { vm.updateFromFile(it) } }
    // leaving Settings any way (bottom bar, back, Home) saves what was typed
    DisposableEffect(Unit) { onDispose { vm.saveSettings() } }

    ScreenFrame(vm, Screen.SETTINGS) {
        Header(stringResource(R.string.settings_title), { vm.saveSettings(); vm.screen = Screen.HOME })

        // ---- robot connection
        Card {
            Text(stringResource(R.string.settings_connection), style = T.label)
            Text(
                when (conn) {
                    Conn.CONNECTED -> stringResource(R.string.settings_conn_connected, vm.robot.robotName, stateLabel(t.state), if (t.vbat > 0) "%.2f".format(t.vbat) else "--")
                    Conn.SCANNING -> stringResource(R.string.settings_conn_scanning, vm.robot.robotName)
                    Conn.CONNECTING -> stringResource(R.string.conn_connecting)
                    Conn.LOCKED -> stringResource(R.string.conn_locked)
                    Conn.OFF -> stringResource(R.string.settings_conn_off)
                }, style = T.body
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (conn == Conn.CONNECTED) ChunkyButton(stringResource(R.string.disconnect), Paper, Modifier.weight(1f)) { vm.robot.disconnect() }
                else ChunkyButton(stringResource(R.string.connect), Orange, Modifier.weight(1f)) {
                    runner.run(Perms.ble) { if (vm.robot.hasSavedRobot) vm.robot.connect() else vm.showPicker = true }
                }
                ChunkyButton(stringResource(R.string.balance), Mint, Modifier.weight(1f)) { vm.robot.send("G") }
                ChunkyButton(stringResource(R.string.stop), Paper, Modifier.weight(1f)) { vm.stopAll(); vm.robot.send("X") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChunkyButton(stringResource(R.string.settings_change_robot), Paper, Modifier.weight(1f), shadow = 0.dp) { vm.showPicker = true }
                if (vm.robot.hasSavedRobot) ChunkyButton(stringResource(R.string.settings_forget_robot), Paper, Modifier.weight(1f), shadow = 0.dp) { vm.robot.forget() }
            }
            vm.robot.ownerCode()?.let { code ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.settings_owner_code, if (showCode) code else "••••••••"), style = T.bodyBold, modifier = Modifier.weight(1f))
                    ChunkyButton(stringResource(if (showCode) R.string.hide else R.string.show), Paper, shadow = 0.dp) { showCode = !showCode }
                }
                Text(stringResource(R.string.settings_owner_code_help), style = T.small.copy(color = InkSoft))
            }
            if (reply.isNotBlank() && !reply.startsWith("I,")) Text(stringResource(R.string.settings_robot_reply, reply), style = T.small.copy(color = InkSoft))
        }

        CalibrationCard(vm)
        WheelTestCard(vm)

        // ---- advanced
        Card {
            CheckRow(stringResource(R.string.settings_advanced), vm.advanced) { vm.advanced = !vm.advanced; vm.saveSettings() }
            Text(stringResource(R.string.settings_advanced_help), style = T.small.copy(color = InkSoft))
        }
        if (vm.advanced) BalanceTuningCard(vm)

        // ---- firmware
        Card {
            Text(stringResource(R.string.settings_firmware), style = T.label)
            val fw = info?.firmware ?: if (legacy) "1.x" else null
            Text(stringResource(R.string.settings_fw_robot, fw ?: "—"), style = T.body)
            if (legacy) Text(stringResource(R.string.legacy_fw_body), style = T.small.copy(color = InkSoft))
            val canSend = conn == Conn.CONNECTED && !legacy && ota == null
            vm.bundledFirmwareVersion?.let { v ->
                val newer = Protocol.versionNumber(v) > Protocol.versionNumber(info?.firmware)
                ChunkyButton(
                    stringResource(if (newer) R.string.settings_fw_update_bundled else R.string.settings_fw_reinstall, v),
                    if (newer) Orange else Paper, Modifier.fillMaxWidth(), enabled = canSend
                ) { vm.updateFromBundle() }
            }
            ChunkyButton(stringResource(R.string.settings_fw_pick), Paper, Modifier.fillMaxWidth(), shadow = 0.dp, enabled = canSend) {
                pickBin.launch(arrayOf("application/octet-stream", "*/*"))
            }
            ota?.let { p ->
                Box(Modifier.fillMaxWidth().height(18.dp).border(2.dp, Ink, RoundedCornerShape(9.dp)).clip(RoundedCornerShape(9.dp))) {
                    Box(Modifier.fillMaxWidth(p.coerceIn(0f, 1f)).fillMaxHeight().background(Orange))
                }
                Text(stringResource(R.string.settings_fw_progress, (p * 100).roundToInt()), style = T.small)
            }
            vm.otaStatus?.let { Text(it, style = T.bodyBold) }
            Text(stringResource(R.string.settings_fw_help), style = T.small.copy(color = InkSoft))
        }

        // ---- AI brain
        Card {
            Text(stringResource(R.string.settings_ai), style = T.label)
            ChipRow(
                listOf(AiProvider.NONE to stringResource(R.string.off), AiProvider.CLAUDE to "Claude", AiProvider.GEMINI to "Gemini"),
                vm.shownProvider
            ) { vm.pickProvider(it) }
            if (vm.shownProvider != AiProvider.NONE) {
                if (vm.usingBuiltInKey) Text(stringResource(R.string.settings_ai_builtin), style = T.small.copy(color = Good))
                // applied at once, so the robot can use the key even if Save is never tapped
                KField(stringResource(R.string.settings_api_key), vm.apiKey, secret = true) { vm.apiKey = it.trim(); vm.applyAi() }
                Text(stringResource(R.string.ai_tier_label), style = T.bodyBold)
                ChipRow(
                    listOf(AiTier.FAST to stringResource(R.string.ai_tier_fast), AiTier.SMART to stringResource(R.string.ai_tier_smart), AiTier.BEST to stringResource(R.string.ai_tier_best)),
                    vm.aiTier
                ) { vm.aiTier = it; vm.saveSettings() }
                Text(stringResource(R.string.ai_tier_help), style = T.small.copy(color = InkSoft))
                KField(stringResource(R.string.settings_model), vm.model) { vm.model = it; vm.applyAi() }
                ChunkyButton(stringResource(R.string.settings_ai_test), Orange, Modifier.fillMaxWidth(), enabled = !vm.aiTesting) { vm.testAi() }
                vm.aiTestResult?.let { Text(it, style = T.bodyBold) }
                Text(stringResource(R.string.settings_ai_cost), style = T.small.copy(color = InkSoft))
            }
            CheckRow(stringResource(R.string.settings_kids_mode), vm.kidsMode) { vm.kidsMode = !vm.kidsMode; vm.saveSettings() }
            Text(stringResource(R.string.settings_ai_disclosure), style = T.small.copy(color = InkSoft))
        }

        // ---- robot look
        Card {
            Text(stringResource(R.string.settings_robot), style = T.label)
            KField(stringResource(R.string.settings_robot_name), vm.robotName) { vm.robotName = it.take(20) }
            KField(stringResource(R.string.settings_your_name), vm.ownerName) { vm.ownerName = it.take(30) }
            Text(stringResource(R.string.settings_eye_colour), style = T.bodyBold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(0xFFFFC857, 0xFF7FE3FF, 0xFFFF8A3D, 0xFFB8F28C, 0xFFFFFFFF).forEach { c ->
                    Box(
                        Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Color(c))
                            .border(if (vm.eyeColor == c) 3.dp else 2.dp, if (vm.eyeColor == c) Orange else Ink, RoundedCornerShape(12.dp))
                            .clickable(role = Role.RadioButton) { vm.eyeColor = c; vm.saveSettings() }
                    )
                }
            }
            GainSlider(stringResource(R.string.settings_face_area), vm.faceArea, 0.3f, 0.7f) { vm.faceArea = it }
            GainSlider(stringResource(R.string.settings_voice_speed), vm.voiceRate, 0.7f, 1.8f) { vm.voiceRate = it; vm.voice.rate = it }
            ChunkyButton(stringResource(R.string.settings_voice_test), Paper, Modifier.fillMaxWidth(), shadow = 0.dp) {
                vm.saveSettings(); vm.say(ctx.getString(R.string.reply_greet))
            }
            CheckRow(stringResource(R.string.settings_flip_follow), vm.flipFollow) { vm.flipFollow = !vm.flipFollow; vm.saveSettings() }
            ChunkyButton(stringResource(R.string.save), Orange, Modifier.fillMaxWidth()) { vm.saveSettings() }
        }

        // ---- language
        Card {
            Text(stringResource(R.string.settings_language), style = T.label)
            LanguagePicker(vm.lang) { vm.saveSettings(); vm.setLanguage(it) }
        }

        // ---- privacy
        Card {
            Text(stringResource(R.string.settings_privacy), style = T.label)
            Text(stringResource(R.string.privacy_summary), style = T.small)
            crash?.let { log ->
                ChunkyButton(stringResource(R.string.settings_share_crash), Paper, Modifier.fillMaxWidth(), shadow = 0.dp) {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, log)
                    try { ctx.startActivity(Intent.createChooser(send, null)) } catch (e: Exception) { }
                }
                Text(
                    stringResource(R.string.settings_clear_crash), style = T.small.copy(color = InkSoft),
                    modifier = Modifier.clickable(role = Role.Button) { CrashLog.clear(ctx); crash = null }
                )
            }
            ChunkyButton(stringResource(R.string.settings_delete_all), Peach, Modifier.fillMaxWidth()) { confirmDelete = true }
        }

        Text(stringResource(R.string.settings_about, BuildConfig.VERSION_NAME), style = T.small.copy(color = InkSoft))
    }

    if (confirmDelete) {
        KDialog({ confirmDelete = false }) {
            Text(stringResource(R.string.delete_title), style = T.h2)
            Text(stringResource(R.string.delete_body), style = T.body)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChunkyButton(stringResource(R.string.cancel), Paper, Modifier.weight(1f)) { confirmDelete = false }
                ChunkyButton(stringResource(R.string.delete), Orange, Modifier.weight(1f)) { confirmDelete = false; vm.deleteAllData() }
            }
        }
    }
}

@Composable
private fun BalanceTuningCard(vm: AppViewModel) {
    val info by vm.robot.info.collectAsState()
    var kp by remember { mutableFloatStateOf(0.40f) }
    var kd by remember { mutableFloatStateOf(0.0018f) }
    var ksp by remember { mutableFloatStateOf(10f) }
    var isp by remember { mutableFloatStateOf(2f) }
    // the robot's own values fill the sliders
    LaunchedEffect(info) { info?.let { kp = it.kp; kd = it.kd; ksp = it.ksp; isp = it.isp } }
    Card {
        Text(stringResource(R.string.tuning_title), style = T.label)
        GainSlider(stringResource(R.string.tuning_kp), kp, 0.05f, 1.2f) { kp = it }
        GainSlider(stringResource(R.string.tuning_kd), kd, 0f, 0.01f) { kd = it }
        GainSlider(stringResource(R.string.tuning_ksp), ksp, 0f, 20f) { ksp = it }
        GainSlider(stringResource(R.string.tuning_isp), isp, 0f, 6f) { isp = it }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChunkyButton(stringResource(R.string.tuning_send), Orange, Modifier.weight(1f)) { vm.robot.send(Protocol.gains(kp, kd, ksp, isp)) }
            ChunkyButton(stringResource(R.string.tuning_default), Paper, Modifier.weight(1f)) { kp = 0.40f; kd = 0.0018f; ksp = 10f; isp = 2f }
        }
        Text(stringResource(R.string.tuning_help), style = T.small.copy(color = InkSoft))
    }
}

@Composable
private fun GainSlider(label: String, value: Float, min: Float, max: Float, onChange: (Float) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = T.bodyBold)
            Text(if (max <= 0.02f) "%.4f".format(value) else "%.2f".format(value), style = T.body)
        }
        Slider(
            value = value.coerceIn(min, max), onValueChange = onChange, valueRange = min..max,
            colors = SliderDefaults.colors(thumbColor = Orange, activeTrackColor = Ink, inactiveTrackColor = InkSoft.copy(alpha = 0.3f))
        )
    }
}
