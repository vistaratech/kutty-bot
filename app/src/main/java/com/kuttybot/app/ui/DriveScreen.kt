package com.kuttybot.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.kuttybot.app.AppViewModel
import com.kuttybot.app.R
import com.kuttybot.app.Screen
import com.kuttybot.app.robot.Conn
import com.kuttybot.app.robot.Telemetry
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.math.sqrt

@Composable
fun DriveScreen(vm: AppViewModel) {
    val t by vm.robot.telem.collectAsState()
    val conn by vm.robot.conn.collectAsState()
    var knob by remember { mutableStateOf(Offset.Zero) }      // px from centre
    var active by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val radiusPx = with(density) { 104.dp.toPx() }

    // stream drive commands while the stick is held (robot stops by itself 0.5 s after the last one)
    LaunchedEffect(active) {
        while (active) {
            val s = (-knob.y / radiusPx).coerceIn(-1f, 1f) * vm.speedScale
            val tr = (knob.x / radiusPx).coerceIn(-1f, 1f) * 0.9f
            vm.robot.drive(s, tr)
            delay(60)
        }
        vm.robot.drive(0f, 0f)
    }
    DisposableEffect(Unit) { onDispose { vm.robot.drive(0f, 0f) } }
    val stickDesc = stringResource(R.string.drive_stick_desc)

    ScreenFrame(vm, Screen.DRIVE) {
        Header(stringResource(R.string.drive_title), { vm.screen = Screen.HOME }) {
            Row(
                Modifier.height(34.dp).border(2.5.dp, Ink, RoundedCornerShape(17.dp)).background(if (t.state == Telemetry.BALANCE) Mint else Paper, RoundedCornerShape(17.dp)).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) { Dot(if (t.state == Telemetry.BALANCE) Good else InkSoft, 8.dp); Text(stateLabel(t.state), style = T.bodyBold.copy(fontSize = T.small.fontSize)) }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f).border(2.5.dp, Ink, RoundedCornerShape(18.dp)).background(Paper, RoundedCornerShape(18.dp)).padding(10.dp)) {
                Text(stringResource(R.string.drive_tilt), style = T.label)
                Text("%.1f°".format(t.tilt), style = T.h2)
            }
            Column(Modifier.weight(1f).border(2.5.dp, Ink, RoundedCornerShape(18.dp)).background(Paper, RoundedCornerShape(18.dp)).padding(10.dp)) {
                Text(stringResource(R.string.drive_motor), style = T.label)
                Text("${(t.u * 100).roundToInt()}%", style = T.h2)
            }
        }

        // why the wheels might not react: not connected, or not calibrated yet (Balance then does nothing)
        if (conn != Conn.CONNECTED) {
            Card(fill = Peach) { Text(stringResource(R.string.robot_connect_first), style = T.bodyBold) }
        } else if (t.state == Telemetry.NEEDS_CAL) {
            Card(fill = Peach) {
                Text(stringResource(R.string.drive_need_cal), style = T.bodyBold)
                ChunkyButton(stringResource(R.string.drive_go_calibrate), Orange, Modifier.fillMaxWidth()) { vm.screen = Screen.SETTINGS }
            }
        }

        // joystick
        Box(Modifier.fillMaxWidth().height(290.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(280.dp)
                    .chunky(Paper, 140.dp, 6.dp, 3.dp)
                    .semantics { contentDescription = stickDesc }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { active = true },
                            onDragEnd = { knob = Offset.Zero; active = false },
                            onDragCancel = { knob = Offset.Zero; active = false }
                        ) { change, drag ->
                            change.consume()
                            var n = knob + drag
                            val d = sqrt(n.x * n.x + n.y * n.y)
                            if (d > radiusPx) n = n * (radiusPx / d)
                            knob = n
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.size(212.dp)) {
                    drawCircle(Ink.copy(alpha = 0.25f), style = Stroke(width = 2.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f))))
                }
                Box(
                    Modifier
                        .offset { IntOffset(knob.x.roundToInt(), knob.y.roundToInt()) }
                        .size(104.dp)
                        .chunky(Orange, 52.dp, 6.dp, 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(12.dp, 16.dp).background(Ink)); Box(Modifier.size(12.dp, 16.dp).background(Ink))
                    }
                }
            }
        }

        // speed
        Row(
            Modifier.fillMaxWidth().border(2.5.dp, Ink, RoundedCornerShape(24.dp)).background(Paper, RoundedCornerShape(24.dp)).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(R.string.speed_slow to 0.5f, R.string.speed_normal to 0.8f, R.string.speed_fast to 1.0f).forEach { (label, v) ->
                val on = vm.speedScale == v
                Box(
                    Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(20.dp))
                        .background(if (on) Butter else Paper)
                        .then(if (on) Modifier.border(2.5.dp, Ink, RoundedCornerShape(20.dp)) else Modifier)
                        .clickable(role = Role.RadioButton) { vm.speedScale = v },
                    contentAlignment = Alignment.Center
                ) { Text(stringResource(label), style = T.bodyBold) }
            }
        }

        // tricks
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TrickButton(stringResource(R.string.trick_btn_spin), Ic.SPIN, Sky, Modifier.weight(1f)) { vm.robot.trick("spin") }
            TrickButton(stringResource(R.string.trick_btn_dance), Ic.MUSIC, Pink, Modifier.weight(1f)) { vm.robot.trick("dance") }
            TrickButton(stringResource(R.string.trick_btn_nod), Ic.NOD, Mint, Modifier.weight(1f)) { vm.robot.trick("nod") }
            TrickButton(stringResource(R.string.trick_btn_wiggle), Ic.WIGGLE, Butter, Modifier.weight(1f)) { vm.robot.trick("wiggle") }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChunkyButton(stringResource(R.string.stand_up), Paper, Modifier.weight(1f)) { vm.robot.send("S") }
            ChunkyButton(stringResource(R.string.balance), Mint, Modifier.weight(1f)) { vm.robot.send("G") }
        }
        ChunkyButton(stringResource(R.string.stop_big), Ink, Modifier.fillMaxWidth().height(58.dp), textColor = Cream, style = T.h2, radius = 20.dp, shadow = 5.dp) {
            vm.stopAll(); vm.robot.send("X")
        }
    }
}

@Composable
private fun TrickButton(label: String, ic: Ic, fill: androidx.compose.ui.graphics.Color, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.height(74.dp).chunky(fill, 18.dp, 4.dp).clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        KIcon(ic, Ink, 24.dp)
        Text(label, style = T.bodyBold.copy(fontSize = T.small.fontSize), maxLines = 1)
    }
}
