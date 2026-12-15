package com.kuttybot.app.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kuttybot.app.AppViewModel
import com.kuttybot.app.R
import com.kuttybot.app.Screen
import com.kuttybot.app.program.Block
import com.kuttybot.app.program.ProgramCodec

private fun Block.icon(): Ic = when (this) {
    Block.FORWARD -> Ic.UP; Block.BACK -> Ic.DOWN; Block.LEFT -> Ic.LEFT; Block.RIGHT -> Ic.RIGHT
    Block.SPIN -> Ic.SPIN; Block.DANCE -> Ic.MUSIC; Block.NOD -> Ic.NOD; Block.WIGGLE -> Ic.WIGGLE
    Block.HAPPY -> Ic.SMILE; Block.LOVE -> Ic.HEART; Block.SLEEPY -> Ic.MOON; Block.WAIT -> Ic.CLOCK; Block.SAY -> Ic.CHAT
}

private fun Block.color(): Color = when (this) {
    Block.FORWARD, Block.BACK, Block.LEFT, Block.RIGHT -> Orange
    Block.SPIN, Block.DANCE, Block.NOD, Block.WIGGLE -> Sky
    Block.HAPPY, Block.LOVE, Block.SLEEPY -> Pink
    Block.WAIT -> Butter
    Block.SAY -> Mint
}

private fun Block.label(): Int = when (this) {
    Block.FORWARD -> R.string.block_forward; Block.BACK -> R.string.block_back; Block.LEFT -> R.string.block_left; Block.RIGHT -> R.string.block_right
    Block.SPIN -> R.string.block_spin; Block.DANCE -> R.string.block_dance; Block.NOD -> R.string.block_nod; Block.WIGGLE -> R.string.block_wiggle
    Block.HAPPY -> R.string.block_happy; Block.LOVE -> R.string.block_love; Block.SLEEPY -> R.string.block_sleepy
    Block.WAIT -> R.string.block_wait; Block.SAY -> R.string.block_say
}

/** Block coding: tap blocks to add them, then press Run. */
@Composable
fun CodeScreen(vm: AppViewModel) {
    val running = vm.runningStep >= 0
    ScreenFrame(vm, Screen.CODE) {
        Header(stringResource(R.string.code_title), { vm.stopProgram(); vm.screen = Screen.HOME })

        Card {
            Text(stringResource(R.string.code_palette), style = T.label)
            Block.entries.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { b ->
                        Column(
                            Modifier.weight(1f).height(70.dp).chunky(b.color(), 16.dp, 3.dp).clip(RoundedCornerShape(16.dp))
                                .clickable(enabled = !running && vm.program.size < ProgramCodec.MAX_STEPS, role = Role.Button) { vm.addBlock(b) },
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                        ) {
                            KIcon(b.icon(), Ink, 22.dp)
                            Text(stringResource(b.label()), style = T.small.copy(fontSize = T.small.fontSize * 0.85f), maxLines = 1)
                        }
                    }
                    repeat(4 - row.size) { Box(Modifier.weight(1f)) }
                }
            }
        }

        Card {
            Text(stringResource(R.string.code_program, vm.program.size, ProgramCodec.MAX_STEPS), style = T.label)
            if (vm.program.isEmpty()) Text(stringResource(R.string.code_empty), style = T.small.copy(color = InkSoft))
            vm.program.forEachIndexed { i, s ->
                val active = i == vm.runningStep
                Row(
                    Modifier.fillMaxWidth().border(if (active) 3.dp else 2.dp, if (active) Orange else Ink, RoundedCornerShape(14.dp))
                        .background(if (active) Butter else Cream, RoundedCornerShape(14.dp)).padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("${i + 1}", style = T.bodyBold, modifier = Modifier.width(26.dp))
                    Box(Modifier.size(32.dp).background(s.block.color(), RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) { KIcon(s.block.icon(), Ink, 20.dp) }
                    if (s.block == Block.SAY) {
                        Box(Modifier.weight(1f).height(38.dp).border(2.dp, Ink, RoundedCornerShape(12.dp)).padding(horizontal = 8.dp), contentAlignment = Alignment.CenterStart) {
                            BasicTextField(s.text, { vm.setSayText(i, it) }, singleLine = true, textStyle = T.body, modifier = Modifier.fillMaxWidth(), enabled = !running)
                        }
                    } else {
                        Text(stringResource(s.block.label()), style = T.body, modifier = Modifier.weight(1f))
                    }
                    if (!running) {
                        SmallIcon(Ic.UP, stringResource(R.string.code_move_up)) { vm.moveBlock(i, -1) }
                        SmallIcon(Ic.DOWN, stringResource(R.string.code_move_down)) { vm.moveBlock(i, 1) }
                        SmallIcon(Ic.CLOSE, stringResource(R.string.delete)) { vm.removeBlock(i) }
                    }
                }
            }
            CheckRow(stringResource(R.string.code_repeat), vm.programRepeat) { vm.programRepeat = !vm.programRepeat }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChunkyButton(stringResource(R.string.code_clear), Paper, Modifier.weight(1f), enabled = !running && vm.program.isNotEmpty()) { vm.clearProgram() }
                ChunkyButton(
                    stringResource(if (running) R.string.stop else R.string.code_run), if (running) Ink else Orange, Modifier.weight(2f),
                    textColor = if (running) Cream else Ink, icon = if (running) null else Ic.PLAY, enabled = vm.program.isNotEmpty()
                ) { vm.runProgram() }
            }
        }
        Text(stringResource(R.string.code_tip), style = T.small.copy(color = InkSoft))
    }
}

@Composable
private fun SmallIcon(ic: Ic, desc: String, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = desc },
        contentAlignment = Alignment.Center
    ) { KIcon(ic, InkSoft, 18.dp) }
}
