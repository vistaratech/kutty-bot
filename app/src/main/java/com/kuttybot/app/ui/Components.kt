package com.kuttybot.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.kuttybot.app.R
import com.kuttybot.app.Screen
import com.kuttybot.app.i18n.Lang
import com.kuttybot.app.robot.Telemetry

enum class Ic {
    HOME, JOY, MIC, GRID, FACE, GEAR, BACK, SPIN, MUSIC, NOD, WIGGLE, CLOCK, DICE, PERSON, EYE_OFF, PLUS, TRASH, BLE,
    UP, DOWN, LEFT, RIGHT, CODE, CHAT, PLAY, HEART, MOON, SMILE, CLOSE
}

/** Small stroke icon set drawn on a 24x24 grid (no icon library needed). */
@Composable
fun KIcon(ic: Ic, tint: Color = Ink, size: Dp = 24.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val k = this.size.width / 24f
        val st = Stroke(width = 2.3f * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(vararg pts: Float, close: Boolean = false): Path = Path().apply {
            moveTo(pts[0] * k, pts[1] * k)
            var i = 2
            while (i < pts.size) { lineTo(pts[i] * k, pts[i + 1] * k); i += 2 }
            if (close) close()
        }
        fun circle(cx: Float, cy: Float, r: Float, fill: Boolean = false) =
            if (fill) drawCircle(tint, r * k, Offset(cx * k, cy * k)) else drawCircle(tint, r * k, Offset(cx * k, cy * k), style = st)
        fun rect(x: Float, y: Float, w: Float, h: Float, fill: Boolean = false) =
            if (fill) drawRect(tint, Offset(x * k, y * k), Size(w * k, h * k)) else drawRect(tint, Offset(x * k, y * k), Size(w * k, h * k), style = st)
        when (ic) {
            Ic.HOME -> drawPath(p(3f, 11f, 12f, 4f, 21f, 11f, 21f, 20f, 3f, 20f, close = true), tint, style = st)
            Ic.JOY -> { circle(12f, 12f, 9f); circle(12f, 12f, 3.5f, true) }
            Ic.MIC -> { drawRoundRect(tint, Offset(9f * k, 3f * k), Size(6f * k, 11f * k), androidx.compose.ui.geometry.CornerRadius(3f * k), style = st)
                drawArc(tint, 0f, 180f, false, Offset(5.5f * k, 4.5f * k), Size(13f * k, 13f * k), style = st)
                drawPath(p(12f, 17.5f, 12f, 21f), tint, style = st) }
            Ic.GRID -> { rect(3f, 3f, 7f, 7f); rect(14f, 3f, 7f, 7f); rect(3f, 14f, 7f, 7f); rect(14f, 14f, 7f, 7f) }
            Ic.FACE -> { rect(3f, 4f, 18f, 16f); rect(8f, 9f, 2.5f, 4f, true); rect(13.5f, 9f, 2.5f, 4f, true) }
            Ic.GEAR -> { circle(12f, 12f, 3.2f)
                drawPath(p(12f, 2.5f, 12f, 5.5f), tint, style = st); drawPath(p(12f, 18.5f, 12f, 21.5f), tint, style = st)
                drawPath(p(2.5f, 12f, 5.5f, 12f), tint, style = st); drawPath(p(18.5f, 12f, 21.5f, 12f), tint, style = st)
                drawPath(p(5.3f, 5.3f, 7.4f, 7.4f), tint, style = st); drawPath(p(16.6f, 16.6f, 18.7f, 18.7f), tint, style = st)
                drawPath(p(5.3f, 18.7f, 7.4f, 16.6f), tint, style = st); drawPath(p(16.6f, 7.4f, 18.7f, 5.3f), tint, style = st) }
            Ic.BACK -> drawPath(p(15f, 5f, 8f, 12f, 15f, 19f), tint, style = st)
            Ic.SPIN -> { drawArc(tint, -40f, 300f, false, Offset(4f * k, 4f * k), Size(16f * k, 16f * k), style = st)
                drawPath(p(15f, 3f, 19f, 6f, 15f, 9f), tint, style = st) }
            Ic.MUSIC -> { drawPath(p(9f, 18f, 9f, 5f, 20f, 3f, 20f, 16f), tint, style = st); circle(6.5f, 18f, 2.5f); circle(17.5f, 16f, 2.5f) }
            Ic.NOD -> { drawPath(p(12f, 3f, 12f, 21f), tint, style = st); drawPath(p(7f, 8f, 12f, 3f, 17f, 8f), tint, style = st); drawPath(p(7f, 16f, 12f, 21f, 17f, 16f), tint, style = st) }
            Ic.WIGGLE -> drawPath(Path().apply {
                moveTo(3f * k, 12f * k); cubicTo(5f * k, 8f * k, 7f * k, 8f * k, 9f * k, 12f * k)
                cubicTo(11f * k, 16f * k, 13f * k, 16f * k, 15f * k, 12f * k); cubicTo(17f * k, 8f * k, 19f * k, 8f * k, 21f * k, 12f * k)
            }, tint, style = st)
            Ic.CLOCK -> { circle(12f, 13f, 8f); drawPath(p(12f, 9f, 12f, 13f, 14.5f, 15f), tint, style = st); drawPath(p(9f, 2.5f, 15f, 2.5f), tint, style = st) }
            Ic.DICE -> { rect(3f, 3f, 18f, 18f); circle(8f, 8f, 1.4f, true); circle(12f, 12f, 1.4f, true); circle(16f, 16f, 1.4f, true) }
            Ic.PERSON -> { circle(12f, 9f, 4f); drawArc(tint, 180f, 180f, false, Offset(4f * k, 15f * k), Size(16f * k, 12f * k), style = st) }
            Ic.EYE_OFF -> { drawOval(tint, Offset(2f * k, 6f * k), Size(20f * k, 12f * k), style = st); circle(12f, 12f, 2.5f); drawPath(p(4f, 4f, 20f, 20f), tint, style = st) }
            Ic.PLUS -> { drawPath(p(12f, 5f, 12f, 19f), tint, style = st); drawPath(p(5f, 12f, 19f, 12f), tint, style = st) }
            Ic.TRASH -> { drawPath(p(4f, 7f, 20f, 7f), tint, style = st); drawPath(p(6f, 7f, 7f, 20f, 17f, 20f, 18f, 7f), tint, style = st); drawPath(p(9f, 7f, 10f, 4f, 14f, 4f, 15f, 7f), tint, style = st) }
            Ic.BLE -> drawPath(p(6f, 7f, 17f, 16f, 12f, 20f, 12f, 4f, 17f, 8f, 6f, 17f), tint, style = st)
            Ic.UP -> { drawPath(p(12f, 20f, 12f, 4f), tint, style = st); drawPath(p(6f, 10f, 12f, 4f, 18f, 10f), tint, style = st) }
            Ic.DOWN -> { drawPath(p(12f, 4f, 12f, 20f), tint, style = st); drawPath(p(6f, 14f, 12f, 20f, 18f, 14f), tint, style = st) }
            Ic.LEFT -> { drawPath(p(20f, 12f, 4f, 12f), tint, style = st); drawPath(p(10f, 6f, 4f, 12f, 10f, 18f), tint, style = st) }
            Ic.RIGHT -> { drawPath(p(4f, 12f, 20f, 12f), tint, style = st); drawPath(p(14f, 6f, 20f, 12f, 14f, 18f), tint, style = st) }
            Ic.CODE -> { drawPath(p(8f, 6f, 2.5f, 12f, 8f, 18f), tint, style = st); drawPath(p(16f, 6f, 21.5f, 12f, 16f, 18f), tint, style = st); drawPath(p(14f, 4f, 10f, 20f), tint, style = st) }
            Ic.CHAT -> drawPath(p(3f, 5f, 21f, 5f, 21f, 16f, 10f, 16f, 5f, 20f, 6f, 16f, 3f, 16f, close = true), tint, style = st)
            Ic.PLAY -> drawPath(p(7f, 4f, 19f, 12f, 7f, 20f, close = true), tint, style = st)
            Ic.HEART -> drawPath(Path().apply {
                moveTo(12f * k, 20f * k); cubicTo(2f * k, 13f * k, 3f * k, 4f * k, 8f * k, 4.5f * k)
                cubicTo(10f * k, 4.7f * k, 11.3f * k, 6f * k, 12f * k, 7.5f * k)
                cubicTo(12.7f * k, 6f * k, 14f * k, 4.7f * k, 16f * k, 4.5f * k)
                cubicTo(21f * k, 4f * k, 22f * k, 13f * k, 12f * k, 20f * k); close()
            }, tint, style = st)
            Ic.MOON -> drawPath(Path().apply {
                moveTo(15f * k, 3f * k); cubicTo(6f * k, 3f * k, 4f * k, 15f * k, 10f * k, 19.5f * k)
                cubicTo(14f * k, 22f * k, 19f * k, 20f * k, 21f * k, 16f * k)
                cubicTo(14f * k, 17f * k, 10f * k, 9f * k, 15f * k, 3f * k); close()
            }, tint, style = st)
            Ic.SMILE -> { circle(12f, 12f, 9f); circle(9f, 10f, 1.2f, true); circle(15f, 10f, 1.2f, true); drawArc(tint, 20f, 140f, false, Offset(7.5f * k, 9f * k), Size(9f * k, 7f * k), style = st) }
            Ic.CLOSE -> { drawPath(p(6f, 6f, 18f, 18f), tint, style = st); drawPath(p(18f, 6f, 6f, 18f), tint, style = st) }
        }
    }
}

/** Chunky pill / tile button. */
@Composable
fun ChunkyButton(
    text: String,
    fill: Color,
    modifier: Modifier = Modifier,
    textColor: Color = Ink,
    style: TextStyle = T.bodyBold,
    radius: Dp = 22.dp,
    shadow: Dp = 4.dp,
    icon: Ic? = null,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier
            .chunky(if (enabled) fill else fill.copy(alpha = 0.45f), radius, shadow)
            .clip(RoundedCornerShape(radius))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (icon != null) KIcon(icon, textColor, 22.dp)
            if (text.isNotEmpty()) Text(text, style = style.copy(color = textColor))
        }
    }
}

@Composable
fun SquareIconButton(ic: Ic, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(46.dp)
            .chunky(Paper, 14.dp, 3.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) { KIcon(ic, Ink, 22.dp) }
}

@Composable
fun Header(title: String, onBack: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SquareIconButton(Ic.BACK, stringResource(R.string.back), onBack)
        Text(title, style = T.h1, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, fill: Color = Paper, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().chunky(fill).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
}

@Composable
fun BottomNav(current: Screen, go: (Screen) -> Unit) {
    val items = listOf(
        Triple(Screen.HOME, Ic.HOME, R.string.nav_home), Triple(Screen.DRIVE, Ic.JOY, R.string.nav_drive),
        Triple(Screen.TALK, Ic.MIC, R.string.nav_talk), Triple(Screen.GAMES, Ic.GRID, R.string.nav_games),
        Triple(Screen.FACE, Ic.FACE, R.string.nav_face)
    )
    Row(
        Modifier
            .fillMaxWidth()
            .height(64.dp)
            .background(Ink, RoundedCornerShape(22.dp)),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { (s, ic, label) ->
            val active = s == current
            val desc = stringResource(label)
            Box(
                Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (active) Orange else Color.Transparent)
                    .clickable(role = Role.Tab) { go(s) }
                    .semantics { contentDescription = desc },
                contentAlignment = Alignment.Center
            ) { KIcon(ic, if (active) Ink else Cream, 24.dp) }
        }
    }
}

/** The original square checkbox row, used for on/off settings. */
@Composable
fun CheckRow(label: String, checked: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Switch, onClick = onToggle),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.size(26.dp).border(2.5.dp, Ink, RoundedCornerShape(7.dp)).background(if (checked) Ink else Paper, RoundedCornerShape(7.dp)))
        Text(label, style = T.body, modifier = Modifier.weight(1f))
    }
}

/** Pill chips where one is selected. */
@Composable
fun <V> ChipRow(options: List<Pair<V, String>>, selected: V, modifier: Modifier = Modifier, onPick: (V) -> Unit) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { (v, label) ->
            val on = v == selected
            Box(
                Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(22.dp))
                    .background(if (on) Butter else Paper).border(2.5.dp, Ink, RoundedCornerShape(22.dp))
                    .clickable(role = Role.RadioButton) { onPick(v) },
                contentAlignment = Alignment.Center
            ) { Text(label, style = T.bodyBold.copy(fontSize = T.small.fontSize), maxLines = 1) }
        }
    }
}

@Composable
fun LanguagePicker(selected: Lang, onPick: (Lang) -> Unit) =
    ChipRow(Lang.entries.map { it to it.nativeName }, selected, onPick = onPick)

@Composable
fun KField(label: String, value: String, secret: Boolean = false, placeholder: String = "", onChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (label.isNotEmpty()) Text(label, style = T.bodyBold)
        Box(Modifier.fillMaxWidth().height(48.dp).border(2.5.dp, Ink, RoundedCornerShape(16.dp)).background(Cream, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty() && placeholder.isNotEmpty()) Text(placeholder, style = T.body.copy(color = InkSoft))
            BasicTextField(
                value, onChange, singleLine = true, textStyle = T.body, modifier = Modifier.fillMaxWidth(),
                visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None
            )
        }
    }
}

/** Chunky dialog in the app's own look. */
@Composable
fun KDialog(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().chunky(Cream, 24.dp, 6.dp).padding(18.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp), content = content
        )
    }
}

@Composable
fun stateLabel(state: Int): String = stringResource(
    when (state) {
        Telemetry.BALANCE -> R.string.state_balancing
        Telemetry.FALLEN -> R.string.state_fallen
        Telemetry.STANDUP -> R.string.state_standing_up
        Telemetry.LOW_BAT -> R.string.state_low_battery
        Telemetry.NEEDS_CAL -> R.string.state_needs_cal
        else -> R.string.state_ready
    }
)

@Composable
fun Dot(color: Color, size: Dp = 10.dp) = Box(Modifier.size(size).background(color, RoundedCornerShape(size / 2)))

@Composable
fun Gap(h: Dp) = Spacer(Modifier.height(h))

@Composable
fun HGap(w: Dp) = Spacer(Modifier.width(w))
