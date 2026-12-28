package bg.anastasov.vazelche.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bg.anastasov.vazelche.data.Item
import bg.anastasov.vazelche.moment.Moment
import kotlinx.coroutines.delay

/** „Нали щеше:“ — the same card over a call, over any app and inside ours. */
@Composable
fun MomentCard(m: Moment, onDone: (Item) -> Unit, onClose: () -> Unit) {
    var off by remember { mutableStateOf(setOf<Long>()) }
    val drop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { drop.animateTo(1f, spring(dampingRatio = .55f, stiffness = 260f)) }
    LaunchedEffect(off) { if (off.size == m.items.size) { delay(900); onClose() } }
    val shape = RoundedCornerShape(10.dp)
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 24.dp)
        .graphicsLayer { val p = drop.value; translationY = (p - 1) * 90.dp.toPx(); rotationZ = (p - 1) * 5; alpha = p.coerceIn(0f, 1f) }
        .shadow(18.dp, shape).background(Paper, shape).padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Stitch(m.kind, 28.dp); T(m.heading, 17.sp, 800, lh = 1.2)
        }
        Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
            m.items.forEach { i -> CardRow(i, i.id in off) { if (i.id !in off) { off = off + i.id; onDone(i) } } }
        }
        Box(Modifier.fillMaxWidth().press(onClick = onClose).defaultMinSize(minHeight = 48.dp), Alignment.Center) { T("После", 16.sp, 700, Red) }
    }
}

@Composable
private fun CardRow(i: Item, done: Boolean, onClick: () -> Unit) {
    val h = LocalHapticFeedback.current
    val a by animateFloatAsState(if (done) .45f else 1f, label = "a")
    val c by animateFloatAsState(if (done) 1f else 0f, spring(dampingRatio = .45f), label = "c")
    Row(Modifier.fillMaxWidth().press("Готово") { h.performHapticFeedback(HapticFeedbackType.LongPress); onClick() }.defaultMinSize(minHeight = 54.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Box(Modifier.size(32.dp).border(3.dp, Ink, R4), Alignment.Center) {
            Box(Modifier.graphicsLayer { scaleX = c; scaleY = c; alpha = c.coerceIn(0f, 1f) }) { Icon(Ico.CHECK, Red, 24.dp, 3.4f) }
        }
        T(i.text, 23.sp, 800, modifier = Modifier.weight(1f).alpha(a), lh = 1.1, strike = done)
    }
}
