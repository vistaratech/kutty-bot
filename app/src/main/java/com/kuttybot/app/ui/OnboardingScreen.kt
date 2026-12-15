package com.kuttybot.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kuttybot.app.AppViewModel
import com.kuttybot.app.R
import com.kuttybot.app.robot.Conn

/** First-run setup: language, find the robot, wheel test, calibration, names. Every robot step can be skipped. */
@Composable
fun OnboardingScreen(vm: AppViewModel) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val conn by vm.robot.conn.collectAsState()
    val info by vm.robot.info.collectAsState()
    val last = 4
    BackHandler(enabled = step > 0) { step-- }

    Box(Modifier.fillMaxSize().background(Cream)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // progress dots
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                for (i in 0..last) Box(Modifier.width(if (i == step) 26.dp else 10.dp).height(10.dp).background(if (i <= step) Orange else InkSoft.copy(alpha = 0.3f), RoundedCornerShape(5.dp)))
            }

            when (step) {
                0 -> {
                    Box(Modifier.fillMaxWidth().height(170.dp).chunky(FaceBg, 24.dp, 5.dp, 2.5.dp, Orange), contentAlignment = Alignment.Center) {
                        Row(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                            Box(Modifier.size(38.dp, 52.dp).background(Color(vm.eyeColor), RoundedCornerShape(6.dp)))
                            Box(Modifier.size(38.dp, 52.dp).background(Color(vm.eyeColor), RoundedCornerShape(6.dp)))
                        }
                    }
                    Text(stringResource(R.string.onb_welcome_title, vm.robotName), style = T.h1)
                    Text(stringResource(R.string.onb_welcome_body), style = T.body)
                    Text(stringResource(R.string.settings_language), style = T.label)
                    LanguagePicker(vm.lang) { vm.setLanguage(it) }
                    ChunkyButton(stringResource(R.string.next), Orange, Modifier.fillMaxWidth()) { step = 1 }
                }
                1 -> {
                    Text(stringResource(R.string.onb_connect_title), style = T.h1)
                    Text(stringResource(R.string.onb_connect_body), style = T.body)
                    RobotList(vm)
                    if (conn == Conn.CONNECTED) Text(stringResource(R.string.onb_connected, vm.robot.robotName), style = T.bodyBold.copy(color = Good))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChunkyButton(stringResource(R.string.onb_skip), Paper, Modifier.weight(1f)) { vm.robot.stopPicker(); step = last }
                        ChunkyButton(stringResource(R.string.next), Orange, Modifier.weight(1f), enabled = conn == Conn.CONNECTED) { step = 2 }
                    }
                }
                2 -> {
                    Text(stringResource(R.string.onb_wheel_title), style = T.h1)
                    Text(stringResource(R.string.onb_wheel_body), style = T.body)
                    WheelTestCard(vm)
                    ChunkyButton(stringResource(R.string.next), Orange, Modifier.fillMaxWidth()) { step = 3 }
                }
                3 -> {
                    Text(stringResource(R.string.onb_cal_title), style = T.h1)
                    if (info?.calibrated == true) Text(stringResource(R.string.onb_already_calibrated), style = T.bodyBold.copy(color = Good))
                    CalibrationCard(vm)
                    Text(stringResource(R.string.onb_cal_body), style = T.small.copy(color = InkSoft))
                    ChunkyButton(stringResource(R.string.next), Orange, Modifier.fillMaxWidth()) { step = 4 }
                }
                else -> {
                    Text(stringResource(R.string.onb_names_title), style = T.h1)
                    KField(stringResource(R.string.settings_robot_name), vm.robotName) { vm.robotName = it.take(20) }
                    KField(stringResource(R.string.settings_your_name), vm.ownerName) { vm.ownerName = it.take(30) }
                    Card {
                        Text(stringResource(R.string.settings_privacy), style = T.label)
                        Text(stringResource(R.string.privacy_summary), style = T.small)
                    }
                    ChunkyButton(stringResource(R.string.onb_done), Orange, Modifier.fillMaxWidth()) { vm.finishOnboarding() }
                }
            }
        }
    }
}
