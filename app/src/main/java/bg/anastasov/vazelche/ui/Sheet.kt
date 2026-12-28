@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package bg.anastasov.vazelche.ui

import android.app.Activity
import android.content.Intent
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import bg.anastasov.vazelche.data.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val examples = listOf("Да купя кафе", "Когато се обади Мария, да я поканя за Нова година", "Когато сложа телефона да се зарежда, да пусна пералнята")

fun speechIntent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bg-BG").putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "bg-BG")
    .putExtra(RecognizerIntent.EXTRA_PROMPT, "Какво да не забравиш?")

/** The sheet for a new knot, or for changing one ([edit]). */
@Composable
fun AddSheet(start: String, voice: Boolean, edit: Item? = null, onClose: (Item?) -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current
    val keys = LocalSoftwareKeyboardController.current; val focus = remember { FocusRequester() }
    var tv by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf((edit?.text ?: start).let { TextFieldValue(it, TextRange(it.length)) }) }
    var picked by rememberSaveable { mutableStateOf(edit?.kind?.key) }              // chosen by hand
    var person by rememberSaveable { mutableStateOf(edit?.person ?: "") }
    var phone by rememberSaveable { mutableStateOf(edit?.phone ?: "") }
    val r = remember(tv.text) { if (edit != null) Parsed(edit.kind, edit.person, tv.text.trim()) else Parser.parse(tv.text) }
    val kind = picked?.let { Kind.of(it) } ?: r.kind
    val who = person.ifBlank { if (kind == Kind.CALL) r.person else "" }
    val up = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }

    fun close(i: Item?) { if (closing) return; closing = true; keys?.hide(); scope.launch { up.animateTo(0f, tween(220)); onClose(i) } }
    fun save() {
        if (r.text.isBlank()) { focus.requestFocus(); return }
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        val i = Item(edit?.id ?: Store.newId(), kind, r.text, if (kind == Kind.CALL) who else "", if (kind == Kind.CALL) phone else "")
        Store.put(i); close(i)
    }
    fun type(s: String) { tv = TextFieldValue(s, TextRange(s.length)) }

    val mic = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val s = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (res.resultCode == Activity.RESULT_OK && !s.isNullOrBlank()) { if (edit == null) picked = null; type(s) }
    }
    fun listen() = runCatching { keys?.hide(); mic.launch(speechIntent()) }
        .onFailure { Toast.makeText(ctx, "На телефона няма гласово въвеждане", Toast.LENGTH_LONG).show() }
    val contacts = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        res.data?.data?.let { uri ->
            runCatching {
                ctx.contentResolver.query(uri, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER), null, null, null)?.use {
                    if (it.moveToFirst()) { person = it.getString(0).orEmpty(); phone = it.getString(1).orEmpty(); picked = Kind.CALL.key }
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        launch { up.animateTo(1f, tween(350, easing = CubicBezierEasing(.2f, 1.1f, .4f, 1f))) }
        if (voice) listen() else { delay(120); runCatching { focus.requestFocus() }; keys?.show() }
    }
    BackHandler { close(null) }

    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f }.background(Color.Black.copy(alpha = .53f * up.value.coerceIn(0f, 1f)))
        .clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { close(null) }
        .windowInsetsPadding(WindowInsets.statusBars), Alignment.BottomCenter) {
        Column(Modifier.fillMaxWidth().graphicsLayer { translationY = (1 - up.value).coerceAtLeast(0f) * size.height }
            .clip(RoundedCornerShape(topStart = 6.4.dp, topEnd = 6.4.dp)).background(Paper)
            .clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
            .verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 22.dp, bottom = 18.dp), Arrangement.spacedBy(14.dp)) {
            T(if (edit == null) "Какво да не забравиш?" else "Промени възела", 28.sp, 800, lh = 1.05)
            Row(Modifier.fillMaxWidth().height(96.dp).background(Color.White, R4).border(3.dp, Ink, R4)) {
                BasicTextField(tv, { if (it.text.length <= 200) tv = it.copy(text = it.text.replace("\n", " ")) },
                    Modifier.weight(1f).focusRequester(focus).padding(12.dp).fillMaxSize(),
                    textStyle = TextStyle(color = Color(0xFF111111), fontSize = 20.sp, fontFamily = Podkova, fontWeight = FontWeight(500), lineHeight = 1.3.em),
                    cursorBrush = SolidColor(Accent),
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                    decorationBox = { f -> Box { if (tv.text.isEmpty()) T("Когато се кача в колата, да заредя", 20.sp, 500, Color(0xFF766D61), lh = 1.3); f() } })
                Box(Modifier.padding(8.dp).press("Кажи го на глас", .9f) { listen() }.size(48.dp).clip(R4).background(Soft), Alignment.Center) { Icon(Ico.MIC, Accent, 26.dp) }
            }
            val hint = when {
                r.text.isBlank() -> "Пиши или кажи го както го мислиш. Сам разбирам кога."
                picked == null && r.note == Note.HOME -> "Още не усещам кога се прибираш. Подсещам те вечерта."
                picked == null && r.note == Note.UNKNOWN -> "Тази случка още не я усещам. Подсещам те вечерта или избери друга:"
                kind == Kind.NONE -> "Без случка. Подсещам те веднъж вечерта."
                kind == Kind.SHOP -> "Разбрах: за купуване. Подсещам те вечерта."
                else -> "Разбрах: ${titleOf(kind, who)}"
            }
            T(hint, 17.sp, if (r.text.isBlank()) 500 else 700)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Kind.entries.forEach { k -> Chip(k.label, k == kind && r.text.isNotBlank()) { picked = k.key } }
            }
            if (kind == Kind.CALL && r.text.isNotBlank()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(if (phone.isBlank()) "Избери човека от контактите" else "$who · смени", dashed = true) {
                    keys?.hide()
                    runCatching { contacts.launch(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI)) }
                }
            }
            if (tv.text.isEmpty() && edit == null) {
                T("Или пробвай пример:", 17.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    examples.forEach { e -> Chip(e, dashed = true) { scope.launch { var n = 0; while (n < e.length) { n = minOf(n + 2, e.length); type(e.take(n)); delay(30) } } } }
                }
            }
            Go("Запомни", Modifier.fillMaxWidth()) { save() }
            Box(Modifier.fillMaxWidth().press { close(null) }.defaultMinSize(minHeight = 44.dp), Alignment.Center) { T("Затвори", 17.sp, 700) }
        }
    }
}

@Composable
fun Quick(shared: String, voice: Boolean, onEnd: (Boolean) -> Unit) = AddSheet(shared, voice) { onEnd(it != null) }
