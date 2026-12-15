package com.kuttybot.app.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuttybot.app.AppViewModel
import com.kuttybot.app.Mood
import com.kuttybot.app.R
import com.kuttybot.app.Screen
import kotlinx.coroutines.delay
import kotlin.random.Random

private val PATTERNS = mapOf(
    Mood.NORMAL to listOf(".11111.", "1111111", "1111111", "1111111", "1111111", "1111111", "1111111", ".11111."),
    Mood.HAPPY to listOf(".......", ".......", "..111..", ".11111.", "11...11", "1.....1", ".......", "......."),
    Mood.LOVE to listOf(".11.11.", "1111111", "1111111", "1111111", ".11111.", "..111..", "...1...", "......."),
    Mood.SLEEPY to listOf(".......", ".......", ".......", ".......", "1111111", ".11111.", ".......", "......."),
    Mood.ANGRY to listOf("1......", "111....", "11111..", "1111111", "1111111", "1111111", ".11111.", "......."),
    Mood.SEARCH to listOf(".11111.", "1111111", "1111111", "1111111", "1111111", "1111111", "1111111", ".11111.")
)

/**
 * Robot face. Only the top part of the screen shows above the pod (faceArea), so the eyes live there.
 * Tap = talk to the robot. Long press = open the menu.
 */
@Composable
fun FaceScreen(vm: AppViewModel) {
    val listening by vm.voice.listening.collectAsState()
    val speaking by vm.voice.speaking.collectAsState()
    val partial by vm.voice.partial.collectAsState()
    val telem by vm.robot.telem.collectAsState()
    val face by vm.tracker.face.collectAsState()
    val runner = rememberPermissionRunner()

    var blink by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2500L + Random.nextLong(2500))
            blink = 0.12f; delay(110); blink = 1f
        }
    }
    var hint by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(4000); hint = false }

    val tr = rememberInfiniteTransition(label = "face")
    val wobble by tr.animateFloat(-1f, 1f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "look")
    val talk by tr.animateFloat(0.2f, 1f, infiniteRepeatable(tween(180), RepeatMode.Reverse), label = "talk")

    val mood = vm.mood
    val eye = if (listening) EyeCyan else Color(vm.eyeColor)
    // eyes follow your face a little when the camera is on
    val lookX = when {
        mood == Mood.SEARCH || vm.thinking -> wobble * 0.8f   // looks around while the AI thinks
        face != null && System.currentTimeMillis() - (face?.at ?: 0L) < 1500 -> (face?.x ?: 0f) * 0.6f
        else -> 0f
    }
    val talkDesc = stringResource(R.string.face_desc)

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(FaceBg)
            .semantics { contentDescription = talkDesc }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { vm.touch(); runner.run(Perms.mic) { vm.listen() } },
                    onLongPress = { vm.screen = Screen.HOME }
                )
            }
    ) {
        val areaH = maxHeight * vm.faceArea
        Canvas(Modifier.fillMaxSize()) {
            val areaPx = size.height * vm.faceArea
            val rows = PATTERNS[mood] ?: PATTERNS.getValue(Mood.NORMAL)
            val cell = size.width * 0.042f
            val gap = cell * 0.18f
            val eyeW = 7 * cell + 6 * gap
            val eyeH = 8 * cell + 7 * gap
            val spacing = size.width * 0.14f
            val cx = size.width / 2f + lookX * size.width * 0.06f
            val cy = areaPx * 0.5f
            val sy = if (mood == Mood.SLEEPY) 1f else blink
            for (side in 0..1) {
                val left = if (side == 0) cx - spacing / 2f - eyeW else cx + spacing / 2f
                for (r in 0 until 8) for (c in 0 until 7) {
                    val col = if (side == 0 || mood != Mood.ANGRY) c else 6 - c
                    if (rows[r][col] != '1') continue
                    val y0 = cy - eyeH / 2f + r * (cell + gap)
                    val yy = cy + (y0 - cy) * sy
                    drawRect(eye.copy(alpha = 0.25f), Offset(left + c * (cell + gap) - gap, yy - gap), Size(cell + 2 * gap, cell * sy + 2 * gap))
                    drawRect(eye, Offset(left + c * (cell + gap), yy), Size(cell, cell * sy))
                }
            }
            // blush
            if (mood == Mood.HAPPY || mood == Mood.LOVE) {
                val by = cy + eyeH * 0.55f
                drawRect(Blush.copy(alpha = 0.75f), Offset(cx - spacing / 2f - eyeW * 0.9f, by), Size(cell * 2.4f, cell * 0.8f))
                drawRect(Blush.copy(alpha = 0.75f), Offset(cx + spacing / 2f + eyeW * 0.9f - cell * 2.4f, by), Size(cell * 2.4f, cell * 0.8f))
            }
            // talking mouth / listening bars
            if (speaking || listening) {
                val n = 5
                val bw = cell * 0.7f
                val baseY = cy + eyeH * 0.85f
                for (i in 0 until n) {
                    val h = cell * (0.6f + 1.6f * (if (speaking) talk else 0.5f) * ((i % 3) + 1) / 3f)
                    drawRect(eye, Offset(cx - (n * bw * 1.6f) / 2f + i * bw * 1.6f, baseY - h / 2f), Size(bw, h))
                }
            }
        }
        // tiny status strip at the top (robot battery / connection)
        val link = telem.at != 0L && System.currentTimeMillis() - telem.at < 3000
        Text(
            if (link && telem.vbat > 0) "${vm.robotName.uppercase()}  ${telem.batteryPct}%" else vm.robotName.uppercase(),
            style = T.label.copy(color = Color(0xFF8C7F70), fontSize = 12.sp),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp)
        )
        // what the robot hears, or a first-time hint, at the bottom of the visible area
        val bottomText = when {
            listening && partial.isNotBlank() -> partial
            hint -> stringResource(R.string.face_hint)
            else -> null
        }
        if (bottomText != null) {
            Text(
                bottomText,
                style = T.label.copy(color = Color(0xFFCFE9F5), fontSize = 13.sp, textAlign = TextAlign.Center),
                modifier = Modifier.fillMaxWidth().offset(y = areaH - 34.dp).padding(horizontal = 24.dp)
            )
        }
    }
}
