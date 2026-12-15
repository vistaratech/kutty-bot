package com.kuttybot.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.kuttybot.app.AppViewModel
import com.kuttybot.app.R
import com.kuttybot.app.robot.Conn
import com.kuttybot.app.robot.Protocol

/** Nearby robots; tap one to connect. Scans as soon as it is shown. */
@Composable
fun RobotList(vm: AppViewModel) {
    val found by vm.robot.found.collectAsState()
    val picking by vm.robot.picking.collectAsState()
    val conn by vm.robot.conn.collectAsState()
    val runner = rememberPermissionRunner()
    LaunchedEffect(Unit) { runner.run(Perms.ble) { vm.robot.startPicker() } }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (found.isEmpty()) {
            Text(stringResource(if (picking) R.string.picker_searching else R.string.picker_none), style = T.body.copy(color = InkSoft))
        }
        found.forEach { r ->
            val here = vm.robot.currentAddress == r.address
            val status = when {
                here && conn == Conn.CONNECTED -> stringResource(R.string.picker_connected)
                here && (conn == Conn.CONNECTING || conn == Conn.SCANNING) -> stringResource(R.string.conn_connecting)
                else -> stringResource(R.string.picker_signal, signalBars(r.rssi))
            }
            Row(
                Modifier.fillMaxWidth().chunky(if (here && conn == Conn.CONNECTED) Mint else Paper, 18.dp, 3.dp)
                    .clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button) { runner.run(Perms.ble) { vm.pickRobot(r) } }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KIcon(Ic.BLE, Ink, 20.dp)
                Text(r.name, style = T.bodyBold, modifier = Modifier.weight(1f))
                Text(status, style = T.small.copy(color = InkSoft))
            }
        }
        ChunkyButton(
            stringResource(if (picking) R.string.picker_searching_short else R.string.picker_search_again), Paper,
            Modifier.fillMaxWidth(), enabled = !picking
        ) { runner.run(Perms.ble) { vm.robot.startPicker() } }
    }
}

private fun signalBars(rssi: Int) = when { rssi > -60 -> "▮▮▮"; rssi > -75 -> "▮▮▯"; else -> "▮▯▯" }

@Composable
fun RobotPickerDialog(vm: AppViewModel) {
    val conn by vm.robot.conn.collectAsState()
    var picked by remember { mutableStateOf(false) }
    LaunchedEffect(conn) {
        if (conn == Conn.CONNECTING) picked = true
        if (picked && conn == Conn.CONNECTED) { vm.robot.stopPicker(); vm.showPicker = false }
    }
    KDialog({ vm.robot.stopPicker(); vm.showPicker = false }) {
        Text(stringResource(R.string.picker_title), style = T.h2)
        Text(stringResource(R.string.picker_body), style = T.small.copy(color = InkSoft))
        RobotList(vm)
        ChunkyButton(stringResource(R.string.close), Paper, Modifier.fillMaxWidth(), shadow = 0.dp) { vm.robot.stopPicker(); vm.showPicker = false }
    }
}

/** Shown when the robot already belongs to another phone. */
@Composable
fun OwnerCodeDialog(vm: AppViewModel) {
    var code by remember { mutableStateOf("") }
    KDialog({ vm.robot.dismissLock() }) {
        Text(stringResource(R.string.owner_locked_title), style = T.h2)
        Text(stringResource(R.string.owner_locked_body), style = T.body)
        KField(stringResource(R.string.owner_code_label), code, placeholder = "ABCD2345") { code = it.uppercase().take(32) }
        Text(stringResource(R.string.owner_reset_help), style = T.small.copy(color = InkSoft))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChunkyButton(stringResource(R.string.cancel), Paper, Modifier.weight(1f)) { vm.robot.dismissLock() }
            ChunkyButton(stringResource(R.string.owner_unlock), Orange, Modifier.weight(1f), enabled = Protocol.isValidOwnerCode(code)) { vm.robot.unlock(code) }
        }
    }
}

@Composable
fun WheelTestCard(vm: AppViewModel) {
    val info by vm.robot.info.collectAsState()
    var invL by remember { mutableIntStateOf(0) }
    var invR by remember { mutableIntStateOf(1) }
    LaunchedEffect(info) { info?.let { invL = it.invL; invR = it.invR } }
    val conn by vm.robot.conn.collectAsState()
    val on = conn == Conn.CONNECTED
    Card {
        Text(stringResource(R.string.wheel_title), style = T.label)
        Text(stringResource(R.string.wheel_help), style = T.small.copy(color = InkSoft))
        if (!on) Text(stringResource(R.string.robot_connect_first), style = T.bodyBold.copy(color = Orange))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChunkyButton(stringResource(R.string.wheel_test_l), Paper, Modifier.weight(1f), enabled = on) { vm.robot.send("W,L") }
            ChunkyButton(stringResource(R.string.wheel_flip_l), Paper, Modifier.weight(1f), enabled = on) { invL = 1 - invL; vm.robot.send("V,$invL,$invR") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChunkyButton(stringResource(R.string.wheel_test_r), Paper, Modifier.weight(1f), enabled = on) { vm.robot.send("W,R") }
            ChunkyButton(stringResource(R.string.wheel_flip_r), Paper, Modifier.weight(1f), enabled = on) { invR = 1 - invR; vm.robot.send("V,$invL,$invR") }
        }
    }
}

/** Three steps. Moves on only when the robot confirms each one. */
@Composable
fun CalibrationCard(vm: AppViewModel) {
    val conn by vm.robot.conn.collectAsState()
    val info by vm.robot.info.collectAsState()
    val on = conn == Conn.CONNECTED
    var step by remember { mutableIntStateOf(0) }
    var waiting by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<Int?>(null) }
    // Listen to every robot line as an event: a second calibration gets the same "R,cal1,ok,..." text,
    // which a StateFlow would swallow and leave the button stuck on "Measuring".
    LaunchedEffect(Unit) {
        vm.robot.incoming.collect { line ->
            if (!waiting) return@collect
            when {
                line.startsWith("R,cal1,ok") -> { waiting = false; problem = null; step = 1 }
                line.startsWith("R,cal2,ok") -> { waiting = false; problem = null; step = 2; vm.robot.send("Q") }
                line.startsWith("R,bp,") -> { waiting = false; problem = null; step = 3; vm.robot.send("Q") }
                line == "R,cal,tilt_more" -> { waiting = false; problem = R.string.cal_reply_tilt_more }
                line == "R,cal,tilt_slower" -> { waiting = false; problem = R.string.cal_reply_tilt_slower; step = 0 }
                line == "R,cal,fail" -> { waiting = false; problem = R.string.cal_reply_fail }
            }
        }
    }
    // the link dropped (robot rebooted, out of range): stop waiting for an answer that will not come
    LaunchedEffect(on) { if (!on) waiting = false }
    val steps = listOf(R.string.cal_step1, R.string.cal_step2, R.string.cal_step3, R.string.cal_done)
    Card {
        Text(stringResource(R.string.cal_title), style = T.label)
        if (info?.calibrated == true && step == 0) Text(stringResource(R.string.cal_status_ok), style = T.bodyBold.copy(color = Good))
        Text(stringResource(steps[step]), style = T.body)
        problem?.let { Text(stringResource(it), style = T.bodyBold.copy(color = Orange)) }
        if (!on) Text(stringResource(R.string.robot_connect_first), style = T.bodyBold.copy(color = Orange))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val label = when { waiting -> R.string.cal_wait; step == 2 -> R.string.save; step == 3 -> R.string.cal_again; else -> R.string.next }
            ChunkyButton(stringResource(label), Butter, Modifier.weight(1f), enabled = on && !waiting) {
                when (step) {
                    0 -> { waiting = true; problem = null; vm.robot.send("C1") }
                    1 -> { waiting = true; problem = null; vm.robot.send("C2") }
                    2 -> { waiting = true; problem = null; vm.robot.send("B") }
                    else -> { step = 0; problem = null }
                }
            }
            ChunkyButton(stringResource(R.string.cal_auto_stand), Paper, Modifier.weight(1f), enabled = on) { vm.robot.send("A,1") }
        }
        if (waiting) {
            Text(
                stringResource(R.string.cal_skip_wait), style = T.small.copy(color = InkSoft),
                modifier = Modifier.clickable(role = Role.Button) { waiting = false; step = (step + 1) % 4 }.padding(vertical = 4.dp)
            )
        }
    }
}
