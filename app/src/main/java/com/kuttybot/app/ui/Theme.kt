package com.kuttybot.app.ui

import android.content.Context
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Palette: warm cream ground, chunky ink outline, colourful tiles
val Cream = Color(0xFFFEF5E1)
val Paper = Color(0xFFFFFBF2)
val Ink = Color(0xFF221C17)
val InkSoft = Color(0xFF5E5247)
val FaceBg = Color(0xFF17120E)
val Orange = Color(0xFFFF6B2C)
val Sky = Color(0xFF9ED8FF)
val Butter = Color(0xFFFFD95A)
val Mint = Color(0xFFA8E6B8)
val Pink = Color(0xFFFFB8CB)
val Peach = Color(0xFFFFE3D6)
val Ice = Color(0xFFDCE9FF)
val Leaf = Color(0xFFDDF5E3)
val Good = Color(0xFF1F9D55)
val Blush = Color(0xFFFF6B8A)
val EyeAmber = Color(0xFFFFC857)
val EyeCyan = Color(0xFF7FE3FF)

/** Fredoka (UI) + Silkscreen (pixel labels). Loaded from assets/fonts if present, else system font. */
object Fonts {
    var ui: FontFamily = FontFamily.Default
    var pixel: FontFamily = FontFamily.Monospace

    @OptIn(ExperimentalTextApi::class)
    fun load(ctx: Context) {
        val files = try { ctx.assets.list("fonts")?.toSet() ?: emptySet() } catch (e: Exception) { emptySet() }
        if ("Fredoka.ttf" in files) {
            ui = FontFamily(
                listOf(400, 500, 600, 700).map { w ->
                    Font(path = "fonts/Fredoka.ttf", assetManager = ctx.assets, weight = FontWeight(w))
                }
            )
        }
        if ("Silkscreen-Regular.ttf" in files) {
            pixel = FontFamily(Font(path = "fonts/Silkscreen-Regular.ttf", assetManager = ctx.assets))
        }
    }
}

object T {
    val h1 get() = TextStyle(fontFamily = Fonts.ui, fontWeight = FontWeight.Bold, fontSize = 30.sp, color = Ink)
    val h2 get() = TextStyle(fontFamily = Fonts.ui, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Ink)
    val body get() = TextStyle(fontFamily = Fonts.ui, fontWeight = FontWeight.Normal, fontSize = 16.sp, color = Ink)
    val bodyBold get() = TextStyle(fontFamily = Fonts.ui, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Ink)
    val small get() = TextStyle(fontFamily = Fonts.ui, fontWeight = FontWeight.Normal, fontSize = 14.sp, color = Ink)
    val label get() = TextStyle(fontFamily = Fonts.pixel, fontSize = 13.sp, color = Ink, letterSpacing = 0.5.sp)
}

/** Chunky card look: fill + ink outline + hard offset shadow. */
fun Modifier.chunky(
    fill: Color,
    radius: Dp = 22.dp,
    shadow: Dp = 5.dp,
    border: Dp = 2.5.dp,
    shadowColor: Color = Ink
): Modifier = this
    .drawBehind {
        val r = radius.toPx()
        val s = shadow.toPx()
        if (s > 0f) drawRoundRect(shadowColor, topLeft = Offset(0f, s), size = size, cornerRadius = CornerRadius(r, r))
        drawRoundRect(fill, size = size, cornerRadius = CornerRadius(r, r))
    }
    .border(border, Ink, RoundedCornerShape(radius))

@Composable
fun KuttyTheme(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    remember { Fonts.load(ctx); true }
    MaterialTheme(
        colorScheme = lightColorScheme(primary = Orange, onPrimary = Ink, background = Cream, surface = Paper, onSurface = Ink),
        content = content
    )
}
