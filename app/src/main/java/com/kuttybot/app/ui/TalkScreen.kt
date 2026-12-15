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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.kuttybot.app.AppViewModel
import com.kuttybot.app.R
import com.kuttybot.app.Screen
import com.kuttybot.app.brain.AiApp

@Composable
fun TalkScreen(vm: AppViewModel) {
    val listening by vm.voice.listening.collectAsState()
    val partial by vm.voice.partial.collectAsState()
    var typed by remember { mutableStateOf("") }
    val runner = rememberPermissionRunner()
    val micDesc = stringResource(R.string.talk_mic)

    fun send() { if (typed.isNotBlank()) { vm.onUtterance(typed); typed = "" } }

    ScreenFrame(vm, Screen.TALK) {
        Header(stringResource(R.string.talk_title), { vm.screen = Screen.HOME })
        LanguagePicker(vm.lang) { vm.setLanguage(it) }

        // mini face
        Column(
            Modifier.fillMaxWidth().height(150.dp).chunky(FaceBg, 24.dp, 5.dp, 2.5.dp, Orange),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
        ) {
            val eye = if (listening) EyeCyan else Color(vm.eyeColor)
            Row(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                Box(Modifier.size(34.dp, 46.dp).background(eye, RoundedCornerShape(6.dp)))
                Box(Modifier.size(34.dp, 46.dp).background(eye, RoundedCornerShape(6.dp)))
            }
            Gap(14.dp)
            Text(
                when {
                    listening -> partial.ifBlank { stringResource(R.string.talk_listening) }
                    vm.thinking -> stringResource(R.string.talk_thinking)
                    !vm.voice.canListen -> stringResource(R.string.talk_no_mic_service)
                    else -> stringResource(R.string.talk_tap_mic)
                },
                style = T.label.copy(color = Color(0xFFCFE9F5)),
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        // chat
        vm.chat.takeLast(12).forEach { m ->
            Box(Modifier.fillMaxWidth(), contentAlignment = if (m.fromMe) Alignment.CenterEnd else Alignment.CenterStart) {
                Column(
                    Modifier.widthIn(max = 300.dp)
                        .border(2.5.dp, Ink, RoundedCornerShape(20.dp))
                        .background(if (m.fromMe) Orange else Paper, RoundedCornerShape(20.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (m.ai) {
                        Text(
                            stringResource(R.string.talk_ai_badge),
                            style = T.label.copy(color = Cream),
                            modifier = Modifier.background(Ink, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                    Text(m.text, style = T.body)
                    if (m.offerApps) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ChunkyButton("Claude", Peach, Modifier.weight(1f), shadow = 3.dp) { vm.openApp(AiApp.CLAUDE) }
                            ChunkyButton("Gemini", Paper, Modifier.weight(1f), shadow = 0.dp) { vm.openApp(AiApp.GEMINI) }
                            ChunkyButton("ChatGPT", Paper, Modifier.weight(1f), shadow = 0.dp) { vm.openApp(AiApp.CHATGPT) }
                        }
                        Text(
                            stringResource(R.string.talk_ai_key_hint, vm.robotName),
                            style = T.small.copy(color = InkSoft, textDecoration = TextDecoration.Underline),
                            modifier = Modifier.clickable(role = Role.Button) { vm.screen = Screen.SETTINGS }
                        )
                    }
                }
            }
        }
        if (vm.chat.isEmpty()) {
            Text(stringResource(R.string.talk_examples), style = T.small.copy(color = InkSoft))
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.weight(1f).height(54.dp).border(2.5.dp, Ink, RoundedCornerShape(27.dp)).background(Paper, RoundedCornerShape(27.dp)).padding(horizontal = 18.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (typed.isEmpty()) Text(stringResource(R.string.talk_type_hint), style = T.body.copy(color = InkSoft))
                BasicTextField(
                    typed, { typed = it }, singleLine = true, textStyle = T.body, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { send() })
                )
            }
            Box(
                Modifier.size(72.dp).chunky(if (listening) EyeCyan else Orange, 36.dp, 5.dp, 3.dp).clip(RoundedCornerShape(36.dp))
                    .clickable(role = Role.Button) { if (typed.isNotBlank()) send() else runner.run(Perms.mic) { vm.listen() } }
                    .semantics { contentDescription = micDesc },
                contentAlignment = Alignment.Center
            ) { KIcon(if (typed.isNotBlank()) Ic.RIGHT else Ic.MIC, Ink, 30.dp) }
        }
        Box(Modifier.width(1.dp).height(1.dp))
    }
}
