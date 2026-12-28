@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
package bg.anastasov.vazelche.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import bg.anastasov.vazelche.R
import bg.anastasov.vazelche.data.Kind

// „Черга“: linen, a teal accent, and a thread colour for every occasion.
val Accent = Color(0xFF1F6F6B)
val Ink = Color(0xFF2E2A25)
val Soft = Color(0xFFE8DCC4)
val Paper = Color(0xFFF6EEDF)

fun threadOf(k: Kind) = when (k) {
    Kind.CALL -> Color(0xFFB4502C)
    Kind.CAR -> Accent
    Kind.PLUG -> Color(0xFF7A3B5E)
    Kind.SHOP -> Color(0xFFA06C0C)
    Kind.NONE -> Color(0xFF3F5273)
}
val R4 = RoundedCornerShape(4.dp)

private fun podkova(w: Int) = Font(R.font.podkova, FontWeight(w), FontStyle.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(w)))
val Podkova = FontFamily(podkova(500), podkova(700), podkova(800))

@Composable
fun T(s: String, size: TextUnit, w: Int = 500, color: Color = Ink, modifier: Modifier = Modifier, lh: Double = 1.35,
      align: TextAlign = TextAlign.Start, strike: Boolean = false) =
    BasicText(s, modifier, TextStyle(color = color, fontSize = size, fontWeight = FontWeight(w), fontFamily = Podkova, lineHeight = lh.em,
        textAlign = align, textDecoration = if (strike) TextDecoration.LineThrough else null))

/** Tap with a soft springy press. */
@Composable
fun Modifier.press(label: String? = null, to: Float = .97f, onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val down by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (down) to else 1f, spring(dampingRatio = .5f, stiffness = 900f), label = "press")
    return graphicsLayer { scaleX = s; scaleY = s }.then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
        .clickable(src, null, role = Role.Button, onClick = onClick)
}

@Composable
fun Go(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Box(modifier.press(onClick = onClick).clip(R4).background(Accent).defaultMinSize(minHeight = 58.dp).padding(horizontal = 14.dp, vertical = 8.dp), Alignment.Center) {
        T(text, 20.sp, 800, Color.White, align = TextAlign.Center, lh = 1.15)
    }

@Composable
fun Chip(text: String, on: Boolean = false, dashed: Boolean = false, onClick: () -> Unit) =
    Box(Modifier.press(to = .94f, onClick = onClick).clip(R4)
        .then(if (dashed) Modifier.drawBehind {
            val sw = 2.dp.toPx()
            drawRoundRect(Ink, Offset(sw / 2, sw / 2), Size(size.width - sw, size.height - sw), CornerRadius(4.dp.toPx()),
                Stroke(sw, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))))
        } else Modifier.background(if (on) Ink else Soft))
        .defaultMinSize(minHeight = 44.dp).padding(PaddingValues(horizontal = 13.dp, vertical = 8.dp)), Alignment.CenterStart) {
        T(text, 15.sp, 700, if (on) Color.White else Ink, lh = 1.2)
    }

// ---------- embroidery ----------

private val patterns = mapOf(
    Kind.CALL to listOf(".XX...XX.", "XXX...XXX", "XX.....XX", "XX.......", ".XX......", ".XXX...X.", "..XXXXXXX", "....XXXXX", "......XX."),
    Kind.CAR to listOf(".........", "..XXXXX..", ".XX.X..X.", ".X..X..XX", "XXXXXXXXX", "XXXXXXXXX", "X.XX.XX.X", "..XX.XX..", "........."),
    Kind.PLUG to listOf("..X...X..", "..X...X..", ".XXXXXXX.", ".XXXXXXX.", ".XXXXXXX.", "..XXXXX..", "....X....", "....X....", "....XXX.."),
    Kind.SHOP to listOf("...XXX...", "..X...X..", "..X...X..", "XXXXXXXXX", "XXXXXXXXX", "XX.XXX.XX", "XXX...XXX", "XXXXXXXXX", "XXXXXXXXX"),
    Kind.NONE to listOf("...XXX...", "..XX.....", ".XX......", "XXX....X.", "XXX...XXX", "XXX....X.", ".XXX...X.", "..XXXXX..", "...XXX..."))

/** Kilim diamonds: three filled ones in turn, each in a dark outline. Twelve stitches per diamond. */
private fun diamond(i: Int, j: Int) = kotlin.math.abs(i % 12 - 5.5f) + kotlin.math.abs(j - 4)
private fun bandRows(f: (Int, Int) -> Boolean) = List(9) { j -> String(CharArray(72) { i -> if (f(i, j)) 'X' else '.' }) }
private val bandLayers = listOf(Kind.CALL, Kind.CAR, Kind.SHOP).mapIndexed { n, k -> bandRows { i, j -> diamond(i, j) < 2.6f && i / 12 % 3 == n } to threadOf(k) } +
    (bandRows { i, j -> diamond(i, j) > 4f && diamond(i, j) < 5f } to Ink)

private fun DrawScope.stitches(rows: List<String>, u: Float, color: Color, upTo: Float = 1f) {
    val total = rows[0].length
    rows.forEachIndexed { y, r -> r.forEachIndexed { x, c ->
        if (c == 'X' && x < total * upTo) {
            val a = (x * 6 + 1) * u; val b = (y * 6 + 1) * u; val d = 4 * u
            drawLine(color, Offset(a, b), Offset(a + d, b + d), 2.1f * u, StrokeCap.Round)
            drawLine(color, Offset(a, b + d), Offset(a + d, b), 2.1f * u, StrokeCap.Round)
        }
    } }
}

@Composable
fun Stitch(k: Kind, size: Dp, modifier: Modifier = Modifier) = Canvas(modifier.size(size)) {
    val u = this.size.width / 60f
    translate(3 * u, 3 * u) { stitches(patterns.getValue(k), u, threadOf(k)) }
}

/** The border on top; it embroiders itself when the app opens. */
@Composable
fun Band(modifier: Modifier = Modifier, animate: Boolean = true) {
    val p = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) { p.animateTo(1f, tween(1100)) }
    Canvas(modifier.fillMaxWidth().padding(top = 8.dp).aspectRatio(8f)) {
        val u = size.width / 432f
        bandLayers.forEach { (rows, c) -> stitches(rows, u, c, p.value) }
    }
}

private val knot = floatArrayOf(32f, 0f, 32f, 16f, 8f, 16f, 9f, 34f, 30f, 52f, 40f, 38f, 54f, 12f, 40f, 12f, 14f, 26f, 24f, 42f, 32f, 50f, 32f, 62f)
private val straight = floatArrayOf(32f, 0f, 32f, 8f, 32f, 10f, 32f, 14f, 32f, 20f, 32f, 26f, 32f, 32f, 32f, 38f, 32f, 44f, 32f, 48f, 32f, 54f, 32f, 62f)
val KnotEase = CubicBezierEasing(.5f, -.3f, .4f, 1.2f)

/** The thread through one row: 0 = a tied knot, 1 = pulled straight. */
fun DrawScope.knotThread(t: Float, color: Color) {
    val u = 1.dp.toPx()
    val v = FloatArray(knot.size) { (knot[it] + (straight[it] - knot[it]) * t) * u }
    val p = Path()
    p.moveTo(v[0], v[1])
    p.cubicTo(v[2], v[3], v[4], v[5], v[6], v[7])
    var i = 8
    while (i < v.size) {
        // the first control point mirrors the previous one, as in an SVG „S“ command
        p.cubicTo(2 * v[i - 2] - v[i - 4], 2 * v[i - 1] - v[i - 3], v[i], v[i + 1], v[i + 2], v[i + 3]); i += 4
    }
    drawPath(p, color, style = Stroke(4.5f * u, cap = StrokeCap.Round))
}

private val needleThread by lazy { PathParser().parsePathString("M32 0c0 10-8 12-5 18").toPath() }
private val needleBody by lazy { PathParser().parsePathString("M32 12c5 0 5 8 4 18l-4 56-4-56c-1-10-1-18 4-18z").toPath() }

@Composable
fun Needle(color: Color, modifier: Modifier = Modifier) = Canvas(modifier.size(64.dp, 90.dp)) {
    scale(1.dp.toPx(), Offset.Zero) {
        drawPath(needleThread, color, style = Stroke(4f))
        drawPath(needleBody, Color(0xFF9AA3B5))
        drawLine(Color.White, Offset(32f, 17f), Offset(32f, 27f), 2.5f, StrokeCap.Round)
    }
}

object Ico {
    const val MIC = "M12 3a3 3 0 0 1 3 3v6a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3zM5.5 11.5a6.5 6.5 0 0 0 13 0M12 18v3.5M8.5 21.5h7"
    const val BACK = "M20 12H5M11 5.5L4.5 12l6.5 6.5"
    const val TUNE = "M4 7h9M18.5 7H20M4 17h1.5M11 17h9M13 7a2.7 2.7 0 1 0 5.4 0a2.7 2.7 0 1 0-5.4 0M5.6 17a2.7 2.7 0 1 0 5.4 0a2.7 2.7 0 1 0-5.4 0"
    const val CHECK = "M5 12.5l5 5L19.5 7"
}

@Composable
fun Icon(d: String, color: Color, size: Dp = 24.dp, stroke: Float = 2.4f) {
    val p = remember(d) { PathParser().parsePathString(d).toPath() }
    Canvas(Modifier.size(size)) {
        scale(this.size.width / 24f, Offset.Zero) { drawPath(p, color, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    }
}
