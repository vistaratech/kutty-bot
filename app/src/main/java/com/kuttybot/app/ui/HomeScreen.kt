package com.kuttybot.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.kuttybot.app.AppViewModel
import com.kuttybot.app.R
import com.kuttybot.app.Screen
import com.kuttybot.app.brain.AiApp
import com.kuttybot.app.robot.Conn
import com.kuttybot.app.robot.Telemetry

@Composable
fun ScreenFrame(vm: AppViewModel, current: Screen, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Cream)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) { content() }
        Box(Modifier.align(Alignment.BottomCenter).padding(14.dp)) { BottomNav(current) { vm.screen = it } }
    }
}

@Composable
fun HomeScreen(vm: AppViewModel) {
    val conn by vm.robot.conn.collectAsState()
    val t by vm.robot.telem.collectAsState()
    val legacy by vm.robot.legacy.collectAsState()
    val runner = rememberPermissionRunner()

    ScreenFrame(vm, Screen.HOME) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(54.dp).chunky(FaceBg, 16.dp, 4.dp, 0.dp, Orange),
                contentAlignment = Alignment.Center
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.width(10.dp).height(14.dp).background(Color(vm.eyeColor)))
                    Box(Modifier.width(10.dp).height(14.dp).background(Color(vm.eyeColor)))
                }
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.home_hello), style = T.h1.copy(fontSize = T.h1.fontSize * 0.93f))
                Text(
                    stringResource(if (conn == Conn.CONNECTED) R.string.home_ready else R.string.home_not_connected, vm.robotName),
                    style = T.small.copy(color = InkSoft)
                )
            }
            SquareIconButton(Ic.GEAR, stringResource(R.string.settings_title)) { vm.screen = Screen.SETTINGS }
        }

        // status: tap = connect (or pick a robot), or open settings when connected
        Row(
            Modifier.fillMaxWidth().chunky(Paper, 20.dp).clickable {
                when {
                    conn == Conn.CONNECTED -> vm.screen = Screen.SETTINGS
                    vm.robot.hasSavedRobot -> runner.run(Perms.ble) { vm.robot.connect() }
                    else -> vm.showPicker = true
                }
            }.padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Dot(if (t.state == Telemetry.BALANCE) Good else if (t.state == Telemetry.LOW_BAT || t.state == Telemetry.FALLEN) Orange else InkSoft)
                Text(stateLabel(t.state), style = T.bodyBold.copy(fontSize = T.small.fontSize))
            }
            Text(if (t.vbat > 0) "${t.batteryPct}%" else "--%", style = T.bodyBold.copy(fontSize = T.small.fontSize))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                KIcon(Ic.BLE, if (conn == Conn.CONNECTED) Color(0xFF2457C5) else InkSoft, 18.dp)
                Text(
                    stringResource(
                        when (conn) {
                            Conn.CONNECTED -> R.string.conn_connected
                            Conn.SCANNING -> R.string.conn_searching
                            Conn.CONNECTING -> R.string.conn_connecting
                            Conn.LOCKED -> R.string.conn_locked
                            Conn.OFF -> R.string.conn_tap
                        }
                    ),
                    style = T.bodyBold.copy(fontSize = T.small.fontSize)
                )
            }
        }

        if (legacy) {
            Card(fill = Peach) {
                Text(stringResource(R.string.legacy_fw_title), style = T.label)
                Text(stringResource(R.string.legacy_fw_body), style = T.small)
            }
        }

        // tiles
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile(stringResource(R.string.drive_title), stringResource(R.string.drive_sub), Orange, Ic.JOY, Modifier.weight(1f)) { vm.screen = Screen.DRIVE }
            Tile(stringResource(R.string.talk_title), stringResource(R.string.talk_sub), Sky, Ic.MIC, Modifier.weight(1f)) { vm.screen = Screen.TALK }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile(stringResource(R.string.games_title), stringResource(R.string.games_sub), Butter, Ic.DICE, Modifier.weight(1f)) { vm.screen = Screen.GAMES }
            Tile(stringResource(R.string.agent_title), stringResource(R.string.agent_sub), Mint, Ic.CLOCK, Modifier.weight(1f)) { vm.screen = Screen.AGENT }
        }
        Tile(stringResource(R.string.code_title), stringResource(R.string.code_sub), Pink, Ic.CODE, Modifier.fillMaxWidth()) { vm.screen = Screen.CODE }

        Card {
            Text(stringResource(R.string.home_ai_apps), style = T.label)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChunkyButton("Claude", Peach, Modifier.weight(1f), shadow = 0.dp) { vm.openApp(AiApp.CLAUDE) }
                ChunkyButton("Gemini", Ice, Modifier.weight(1f), shadow = 0.dp) { vm.openApp(AiApp.GEMINI) }
                ChunkyButton("ChatGPT", Leaf, Modifier.weight(1f), shadow = 0.dp) { vm.openApp(AiApp.CHATGPT) }
            }
        }

        RemindersCard(vm)
    }
}

@Composable
private fun Tile(title: String, sub: String, fill: Color, ic: Ic, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .heightIn(min = 136.dp)
            .chunky(fill, 24.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        KIcon(ic, Ink, 38.dp)
        Column {
            Text(title, style = T.h2)
            Text(sub, style = T.small)
        }
    }
}
