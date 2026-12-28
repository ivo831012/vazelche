@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package bg.anastasov.vazelche.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bg.anastasov.vazelche.data.*
import bg.anastasov.vazelche.moment.Moment
import bg.anastasov.vazelche.moment.Moments
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun App(moment: Moment?, resumed: Int, onMomentEnd: () -> Unit) {
    val ctx = LocalContext.current
    var settings by rememberSaveable { mutableStateOf(false) }
    val upd = remember { UpdateState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { upd.check(ctx) }
    Box(Modifier.fillMaxSize().background(Paper)) {
        AnimatedContent(settings, transitionSpec = {
            val d = if (targetState) 1 else -1
            (slideInHorizontally(tween(320)) { it / 3 * d } + fadeIn(tween(260))) togetherWith (slideOutHorizontally(tween(320)) { -it / 3 * d } + fadeOut(tween(200)))
        }, label = "screen") { s ->
            if (s) SettingsScreen(resumed, upd, scope) { settings = false } else Home(resumed, upd, scope) { settings = true }
        }
        if (settings) BackHandler { settings = false }
        AnimatedVisibility(moment != null, enter = fadeIn(), exit = fadeOut()) {
            val m = remember { moment }
            if (m != null) Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(remember { MutableInteractionSource() }, null) { onMomentEnd() }, Alignment.Center) {
                val ids = remember { m.items.map { it.id }.toLongArray() }
                MomentCard(m, { Store.remove(it.id); Moments.refresh(ctx, m.kind, m.who, ids) }, onMomentEnd)
                BackHandler { onMomentEnd() }
            }
        }
    }
}

private class Group(val kind: Kind, val person: String, val items: List<Item>)

@Composable
private fun Home(resumed: Int, upd: UpdateState, scope: kotlinx.coroutines.CoroutineScope, onSettings: () -> Unit) {
    val ctx = LocalContext.current; val haptic = LocalHapticFeedback.current
    val items by Store.items.collectAsState()
    var off by remember { mutableStateOf(setOf<Long>()) }
    var fresh by remember { mutableStateOf<Long?>(null) }
    var undo by remember { mutableStateOf<Pair<Item, Int>?>(null) }
    var sheet by rememberSaveable { mutableIntStateOf(0) }          // 0 closed, 1 write, 2 say
    var edit by remember { mutableStateOf<Item?>(null) }
    val list = rememberLazyListState()
    val groups = remember(items) {
        Kind.entries.flatMap { k -> items.filter { it.kind == k }.groupBy { it.person.lowercase() }.values.map { Group(k, it.first().person, it) } }
    }
    val missing = remember(items, resumed) { Needs.missing(ctx, items) }
    LaunchedEffect(undo) { if (undo != null) { delay(5000); undo = null } }

    fun untie(i: Item) {
        if (i.id in off) return
        haptic.performHapticFeedback(HapticFeedbackType.LongPress); off = off + i.id
        scope.launch {
            delay(800)
            val at = Store.items.value.indexOfFirst { it.id == i.id }
            if (at >= 0) { Store.remove(i.id); undo = i to at }
            off = off - i.id
        }
    }
    LaunchedEffect(fresh, groups) {
        val id = fresh ?: return@LaunchedEffect
        var n = 1 + (if (upd.info != null) 1 else 0) + (if (missing != null) 1 else 0)
        for (g in groups) { n++; for (i in g.items) { if (i.id == id) { list.animateScrollToItem((n - 2).coerceAtLeast(0)); return@LaunchedEffect }; n++ } }
    }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, contentPadding = PaddingValues(bottom = 24.dp)) {
            item("head") {
                Column(Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
                    Band()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        T("Възелче", 44.sp, 800, Accent, Modifier.weight(1f).padding(start = 18.dp, top = 18.dp, bottom = 2.dp), lh = 1.0)
                        Box(Modifier.padding(end = 8.dp, top = 12.dp).press("Настройки", .88f, onSettings).size(48.dp), Alignment.Center) { Icon(Ico.TUNE, Accent, 28.dp) }
                    }
                    if (items.isNotEmpty()) T("${countText(items.size)}. Докосни възел, за да го развържеш.", 17.sp, modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 12.dp))
                }
            }
            upd.info?.let { u -> item("upd") { Box(Modifier.padding(horizontal = 18.dp, vertical = 6.dp)) { UpdateBox(u, upd, scope, compact = true) } } }
            missing?.let { m -> item("need") {
                Row(Modifier.padding(horizontal = 18.dp, vertical = 6.dp).fillMaxWidth().press(onClick = onSettings).clip(R4).background(Soft).padding(14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    T(m, 16.sp, 700, modifier = Modifier.weight(1f), lh = 1.25); T("Настрой", 16.sp, 800, Accent)
                }
            } }
            groups.forEach { g ->
                item("g-${g.kind.key}-${g.person.lowercase()}") {
                    Row(Modifier.animateItem().padding(start = 10.dp).threadBehind(threadOf(g.kind)).defaultMinSize(minHeight = 78.dp).fillMaxWidth().padding(end = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(64.dp), Alignment.Center) { Stitch(g.kind, 54.dp, Modifier.background(Paper)) }
                        T(titleOf(g.kind, g.person), 21.sp, 800, modifier = Modifier.weight(1f).padding(start = 6.dp), lh = 1.15)
                    }
                }
                g.items.forEach { i -> item(i.id) {
                    KnotRow(i, i.id in off, i.id == fresh, Modifier.animateItem(), onClick = { untie(i) }, onLong = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress); edit = i; sheet = 1 })
                } }
            }
            if (items.isEmpty()) item("empty") {
                T("Нищо не чака. Сети се за нещо.", 22.sp, 700, modifier = Modifier.padding(horizontal = 18.dp, vertical = 30.dp))
            } else item("needle") { Needle(threadOf(groups.lastOrNull()?.kind ?: Kind.NONE), Modifier.padding(start = 10.dp)) }
        }
        Box {
            Row(Modifier.fillMaxWidth().shadow(14.dp).background(Paper).windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 14.dp, vertical = 12.dp), Arrangement.spacedBy(10.dp)) {
                Go("Сетих се за нещо", Modifier.weight(1f)) { edit = null; sheet = 1 }
                Box(Modifier.press("Кажи го на глас", .92f) { edit = null; sheet = 2 }.size(58.dp).clip(R4).background(Soft), Alignment.Center) { Icon(Ico.MIC, Accent, 28.dp) }
            }
        }
    }
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 94.dp, start = 14.dp, end = 14.dp), Alignment.BottomCenter) {
        AnimatedVisibility(undo != null, enter = slideInVertically { it } + fadeIn(), exit = fadeOut()) {
            val u = remember { undo }
            Row(Modifier.fillMaxWidth().clip(R4).background(Ink).padding(start = 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                T("Развързано", 17.sp, 700, Color.White, Modifier.weight(1f))
                Box(Modifier.press { (undo ?: u)?.let { (i, at) -> fresh = i.id; Store.restore(i, at) }; undo = null }.defaultMinSize(minHeight = 50.dp).padding(horizontal = 12.dp), Alignment.Center) {
                    T("Върни", 17.sp, 800, Color(0xFFA9DDD8))
                }
            }
        }
    }
    // Rows slide under the clock, so keep a clean strip there.
    Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(Paper))
    if (sheet != 0) key(edit?.id) { AddSheet("", sheet == 2, edit) { saved -> if (saved != null) fresh = saved.id; sheet = 0; edit = null } }
}

/** The thread that runs through every row. */
private fun Modifier.threadBehind(color: Color) = drawBehind { drawRect(color, Offset(30.dp.toPx(), 0f), Size(4.dp.toPx(), size.height)) }

@Composable
private fun KnotRow(i: Item, off: Boolean, fresh: Boolean, modifier: Modifier, onClick: () -> Unit, onLong: () -> Unit) {
    val t = remember { Animatable(if (fresh) 1f else 0f) }
    LaunchedEffect(off) { if (!off && t.value == 1f) delay(250); t.animateTo(if (off) 1f else 0f, tween(550, easing = KnotEase)) }
    val a by androidx.compose.animation.core.animateFloatAsState(if (off) .25f else 1f, tween(400), label = "a")
    Row(modifier.padding(start = 10.dp).threadBehind(threadOf(i.kind)).fillMaxWidth().defaultMinSize(minHeight = 62.dp)
        .combinedClickable(remember { MutableInteractionSource() }, null, onClickLabel = "Развържи", onLongClickLabel = "Промени", onLongClick = onLong, onClick = onClick)
        .padding(end = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(64.dp, 62.dp).background(Paper)) { knotThread(t.value, threadOf(i.kind)) }
        T(i.text, 19.sp, 500, modifier = Modifier.weight(1f).padding(horizontal = 6.dp, vertical = 8.dp).alpha(a), strike = off)
    }
}
