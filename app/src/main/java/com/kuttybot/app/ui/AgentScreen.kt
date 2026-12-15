package com.kuttybot.app.ui

import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kuttybot.app.AppViewModel
import com.kuttybot.app.R
import com.kuttybot.app.Screen

@Composable
fun AgentScreen(vm: AppViewModel) {
    val owner = LocalLifecycleOwner.current
    val ctx = LocalContext.current
    val runner = rememberPermissionRunner()
    var preset by remember { mutableIntStateOf(25) }

    ScreenFrame(vm, Screen.AGENT) {
        Header(stringResource(R.string.agent_title), { vm.screen = Screen.HOME })

        Card {
            Text(stringResource(R.string.agent_timer_label), style = T.label)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    val s = if (vm.timerLeft > 0) vm.timerLeft else preset * 60
                    Text("%d:%02d".format(s / 60, s % 60), style = T.h1.copy(fontSize = T.h1.fontSize * 1.1f))
                    Text(stringResource(R.string.agent_timer_sub, vm.robotName), style = T.small.copy(color = InkSoft))
                }
                if (vm.timerLeft > 0) ChunkyButton(stringResource(R.string.stop), Paper) { vm.stopTimer() }
                else ChunkyButton(stringResource(R.string.start), Orange) { vm.startTimer(preset) }
            }
            if (vm.timerLeft == 0) {
                ChipRow(listOf(5, 15, 25, 45).map { it to stringResource(R.string.agent_minutes, it) }, preset) { preset = it }
            }
        }

        Card {
            Text(stringResource(R.string.agent_greet_label), style = T.label)
            CheckRow(stringResource(R.string.agent_greet), vm.greet) {
                if (vm.greet) vm.setGreeting(false, owner)
                else runner.run(Perms.cam) { vm.setGreeting(true, owner) }
            }
            Text(stringResource(R.string.privacy_camera_note), style = T.small.copy(color = InkSoft))
        }

        if (!vm.canExactAlarms && Build.VERSION.SDK_INT >= 31) {
            Card(fill = Peach) {
                Text(stringResource(R.string.agent_exact_title), style = T.label)
                Text(stringResource(R.string.agent_exact_body), style = T.small)
                ChunkyButton(stringResource(R.string.agent_exact_allow), Orange, Modifier.fillMaxWidth()) {
                    try {
                        ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}")))
                    } catch (e: Exception) { }
                }
            }
        }

        RemindersCard(vm)
    }
}

/** Today's daily reminders, with add / tick / delete. Shown on Home and on the Desk agent screen. */
@Composable
fun RemindersCard(vm: AppViewModel) {
    val ctx = LocalContext.current
    val runner = rememberPermissionRunner()
    var newText by remember { mutableStateOf("") }
    val deleteDesc = stringResource(R.string.delete)

    Card {
        Text(stringResource(R.string.agent_today), style = T.label)
        if (vm.reminders.isEmpty()) Text(stringResource(R.string.agent_no_reminders), style = T.small.copy(color = InkSoft))
        vm.reminders.forEach { r ->
            val done = r.doneToday()
            val doneDesc = stringResource(R.string.agent_done_desc, r.text)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(r.timeLabel(ctx), style = T.bodyBold, modifier = Modifier.widthIn(min = 70.dp))
                Text(r.text, style = T.body.copy(textDecoration = if (done) TextDecoration.LineThrough else null), modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).border(2.5.dp, Ink, RoundedCornerShape(8.dp))
                        .background(if (done) Mint else Color.Transparent)
                        .clickable(role = Role.Checkbox) { vm.toggleReminder(r.id) }
                        .semantics { contentDescription = doneDesc }
                )
                Box(Modifier.size(36.dp).clickable(role = Role.Button) { vm.removeReminder(r) }.semantics { contentDescription = deleteDesc }, contentAlignment = Alignment.Center) {
                    KIcon(Ic.TRASH, InkSoft, 20.dp)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f).height(46.dp).border(2.5.dp, Ink, RoundedCornerShape(23.dp)).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                if (newText.isEmpty()) Text(stringResource(R.string.agent_new_reminder), style = T.body.copy(color = InkSoft))
                BasicTextField(newText, { newText = it }, singleLine = true, textStyle = T.body, modifier = Modifier.fillMaxWidth())
            }
            ChunkyButton("", Orange, Modifier.size(48.dp), radius = 24.dp, shadow = 3.dp, icon = Ic.PLUS) {
                if (newText.isNotBlank()) {
                    val text = newText
                    runner.run(Perms.notif, onDenied = { /* still works: the robot says it out loud */ showPicker(ctx, vm, text) { newText = "" } }) {
                        showPicker(ctx, vm, text) { newText = "" }
                    }
                }
            }
        }
    }
}

private fun showPicker(ctx: android.content.Context, vm: AppViewModel, text: String, done: () -> Unit) {
    val now = java.util.Calendar.getInstance()
    TimePickerDialog(
        ctx, { _, h, m -> vm.addReminder(h, m, text); done() },
        now.get(java.util.Calendar.HOUR_OF_DAY), (now.get(java.util.Calendar.MINUTE) + 5) % 60, DateFormat.is24HourFormat(ctx)
    ).show()
}
