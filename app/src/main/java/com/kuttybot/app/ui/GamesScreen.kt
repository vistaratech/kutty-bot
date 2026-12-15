package com.kuttybot.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kuttybot.app.AppViewModel
import com.kuttybot.app.Mood
import com.kuttybot.app.R
import com.kuttybot.app.Screen
import com.kuttybot.app.brain.Moves
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun GamesScreen(vm: AppViewModel) {
    val owner = LocalLifecycleOwner.current
    val runner = rememberPermissionRunner()
    ScreenFrame(vm, Screen.GAMES) {
        Header(stringResource(R.string.games_title), { vm.screen = Screen.HOME })

        Card {
            Text(stringResource(R.string.games_mood, vm.robotName.uppercase()), style = T.label)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf(
                    Mood.HAPPY to R.string.mood_happy, Mood.LOVE to R.string.mood_love, Mood.SLEEPY to R.string.mood_sleepy,
                    Mood.ANGRY to R.string.mood_angry, Mood.NORMAL to R.string.mood_normal
                ).forEach { (m, label) ->
                    val on = vm.mood == m
                    Column(
                        Modifier.size(62.dp).clip(RoundedCornerShape(18.dp)).background(FaceBg)
                            .border(if (on) 3.dp else 2.5.dp, if (on) Orange else Ink, RoundedCornerShape(18.dp))
                            .clickable(role = Role.RadioButton) { vm.mood = m; vm.touch(); vm.screen = Screen.FACE },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                    ) {
                        MiniEyes(m, Color(vm.eyeColor))
                        Gap(4.dp)
                        Text(stringResource(label), style = T.small.copy(color = Cream, fontSize = T.small.fontSize * 0.8f), maxLines = 1)
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GameTile(
                stringResource(if (vm.following) R.string.games_follow_on else R.string.games_follow),
                stringResource(R.string.games_follow_sub), Sky, Ic.PERSON, Modifier.weight(1f)
            ) {
                if (vm.following) vm.toggleFollow(owner)
                else runner.run(Perms.cam) { vm.toggleFollow(owner); vm.screen = Screen.FACE }
            }
            GameTile(
                stringResource(if (vm.partyOn) R.string.games_party_on else R.string.games_party),
                stringResource(R.string.games_party_sub), Pink, Ic.MUSIC, Modifier.weight(1f)
            ) {
                if (vm.partyOn) vm.stopParty()
                else runner.run(Perms.mic, onDenied = { vm.danceParty(false); vm.screen = Screen.FACE }) { vm.danceParty(true); vm.screen = Screen.FACE }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GameTile(
                stringResource(if (vm.peekaboo) R.string.games_peekaboo_on else R.string.games_peekaboo),
                stringResource(R.string.games_peekaboo_sub), Butter, Ic.EYE_OFF, Modifier.weight(1f)
            ) {
                if (vm.peekaboo) vm.togglePeekaboo(owner)
                else runner.run(Perms.cam) { vm.togglePeekaboo(owner); vm.screen = Screen.FACE }
            }
            SimonTile(vm, Modifier.weight(1f))
        }
        Text(stringResource(R.string.privacy_camera_note), style = T.small.copy(color = InkSoft))
    }
}

@Composable
private fun MiniEyes(m: Mood, eye: Color) {
    Canvas(Modifier.size(32.dp, 12.dp)) {
        val w = size.width; val h = size.height
        when (m) {
            Mood.HAPPY -> {
                for (x0 in listOf(0f, w * 0.6f)) {
                    drawRect(eye, Offset(x0, h * 0.5f), Size(w * 0.1f, h * 0.5f))
                    drawRect(eye, Offset(x0 + w * 0.1f, 0f), Size(w * 0.2f, h * 0.4f))
                    drawRect(eye, Offset(x0 + w * 0.3f, h * 0.5f), Size(w * 0.1f, h * 0.5f))
                }
            }
            Mood.LOVE -> {
                for (x0 in listOf(0f, w * 0.6f)) {
                    drawCircle(Blush, h * 0.3f, Offset(x0 + w * 0.12f, h * 0.35f))
                    drawCircle(Blush, h * 0.3f, Offset(x0 + w * 0.28f, h * 0.35f))
                    drawRect(Blush, Offset(x0 + w * 0.12f, h * 0.35f), Size(w * 0.16f, h * 0.6f))
                }
            }
            Mood.SLEEPY -> { for (x0 in listOf(0f, w * 0.6f)) drawRect(eye, Offset(x0, h * 0.45f), Size(w * 0.4f, h * 0.22f)) }
            Mood.ANGRY -> { for (x0 in listOf(0f, w * 0.6f)) drawRect(Orange, Offset(x0, h * 0.2f), Size(w * 0.4f, h * 0.8f)) }
            else -> { for (x0 in listOf(w * 0.05f, w * 0.65f)) drawRect(eye, Offset(x0, 0f), Size(w * 0.25f, h)) }
        }
    }
}

@Composable
private fun GameTile(title: String, sub: String, fill: Color, ic: Ic, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.heightIn(min = 128.dp).chunky(fill, 24.dp).clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button, onClick = onClick).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        KIcon(ic, Ink, 34.dp)
        Column {
            Text(title, style = T.h2.copy(fontSize = T.h2.fontSize * 0.86f))
            Text(sub, style = T.small.copy(fontSize = T.small.fontSize * 0.93f))
        }
    }
}

/** Simon says: the robot does moves, you repeat them with the arrows. */
@Composable
private fun SimonTile(vm: AppViewModel, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val seq = remember { mutableStateListOf<Int>() }
    var pos by remember { mutableIntStateOf(0) }
    var showing by remember { mutableStateOf(false) }
    var level by remember { mutableIntStateOf(0) }
    val moves = listOf(Moves.FORWARD to R.string.move_forward, Moves.BACK to R.string.move_back, Moves.LEFT to R.string.move_left, Moves.RIGHT to R.string.move_right)

    fun play() {
        scope.launch {
            showing = true; pos = 0
            vm.say(ctx.getString(R.string.reply_simon_watch))
            delay(1200)
            for (i in seq) { val (m, name) = moves[i]; vm.say(ctx.getString(name)); vm.move(m.speed, m.turn, m.ms); delay(1300) }
            showing = false
            vm.say(ctx.getString(R.string.reply_simon_your_turn))
        }
    }

    Column(
        modifier.height(if (level == 0) 128.dp else 232.dp).chunky(Mint, 24.dp).clip(RoundedCornerShape(24.dp)).padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        if (level == 0) {
            Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { seq.clear(); repeat(3) { seq.add((0..3).random()) }; level = 1; vm.touch(); play() }) {
                KIcon(Ic.GRID, Ink, 34.dp)
                Gap(30.dp)
                Text(stringResource(R.string.simon_title), style = T.h2.copy(fontSize = T.h2.fontSize * 0.86f))
                Text(stringResource(R.string.simon_sub), style = T.small.copy(fontSize = T.small.fontSize * 0.93f))
            }
        } else {
            Text(if (showing) stringResource(R.string.simon_watch) else stringResource(R.string.simon_level, level, pos, seq.size), style = T.bodyBold)
            listOf(0, 2, 3, 1).chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { i ->
                        ChunkyButton(stringResource(moves[i].second), Paper, Modifier.weight(1f).height(44.dp), style = T.small, shadow = 3.dp) {
                            if (showing) return@ChunkyButton
                            if (seq.getOrNull(pos) == i) {
                                pos++
                                if (pos == seq.size) {
                                    vm.mood = Mood.HAPPY; vm.say(ctx.getString(R.string.reply_simon_super)); vm.robot.trick("happy")
                                    level++; seq.add((0..3).random()); play()
                                }
                            } else {
                                vm.mood = Mood.ANGRY; vm.say(ctx.getString(R.string.reply_simon_over))
                                level = 0
                            }
                        }
                    }
                }
            }
            Text(stringResource(R.string.simon_stop), style = T.small.copy(color = InkSoft), modifier = Modifier.clickable(role = Role.Button) { level = 0 }.padding(4.dp))
        }
    }
}
