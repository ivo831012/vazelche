@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package bg.anastasov.vazelche.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.bluetooth.BluetoothManager
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bg.anastasov.vazelche.QuickWidget
import bg.anastasov.vazelche.data.*
import bg.anastasov.vazelche.moment.Moments
import bg.anastasov.vazelche.moment.has
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What the phone still has to allow, so the reminders really show up. */
object Needs {
    val callPerms = arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_CONTACTS)
    fun calls(c: Context) = callPerms.all { c.has(it) }
    fun bluetooth(c: Context) = Build.VERSION.SDK_INT < 31 || c.has(Manifest.permission.BLUETOOTH_CONNECT)
    fun notif(c: Context) = androidx.core.app.NotificationManagerCompat.from(c).areNotificationsEnabled()
    fun overlay(c: Context) = Settings.canDrawOverlays(c)
    fun battery(c: Context) = c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)
    val xiaomi get() = Build.MANUFACTURER.lowercase().let { "xiaomi" in it || "redmi" in it || "poco" in it }

    /** One sentence for the home screen, or null when all is well. */
    fun missing(c: Context, l: List<Item>): String? = when {
        l.isEmpty() -> null
        !notif(c) -> "Не мога да те подсетя, докато не ми разрешиш известия."
        l.any { it.kind == Kind.CALL } && !calls(c) -> "Още не виждам кой ти се обажда."
        l.any { it.kind == Kind.CAR } && (Prefs(c).carAddress.isBlank() || !bluetooth(c)) -> "Още не знам кой Bluetooth е колата ти."
        l.any { it.kind != Kind.NONE && it.kind != Kind.SHOP } && !overlay(c) -> "Картичката още не може да изскача на екрана."
        else -> null
    }
}

private fun Context.activity(): Activity? { var c: Context? = this; while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }; return null }

private fun Context.open(vararg tries: Intent) {
    for (i in tries) if (runCatching { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
    Toast.makeText(this, "Отвори Настройки → Приложения → Възелче", Toast.LENGTH_LONG).show()
}

@SuppressLint("BatteryLife", "MissingPermission")
@Composable
fun SettingsScreen(resumed: Int, upd: UpdateState, scope: CoroutineScope, onBack: () -> Unit) {
    val ctx = LocalContext.current; val prefs = remember { Prefs(ctx) }
    var tick by remember { mutableIntStateOf(0) }
    var pickCar by remember { mutableStateOf(false) }
    var evening by remember { mutableIntStateOf(prefs.evening) }
    var voice by remember { mutableStateOf(prefs.carVoice) }
    val pkg = Uri.parse("package:${ctx.packageName}")
    val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)
    var asked by remember { mutableStateOf("") }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        tick++
        if (r.values.any { !it } && r.keys.none { ctx.activity()?.shouldShowRequestPermissionRationale(it) == true && !ctx.has(it) }) {
            Toast.makeText(ctx, "Разреши го от „Разрешения“", Toast.LENGTH_LONG).show(); ctx.open(details)
        } else if (asked == "car" && r.values.all { it }) pickCar = true
    }
    // Permissions change outside the app, so read them again on every return.
    val calls = remember(resumed, tick) { Needs.calls(ctx) }
    val bt = remember(resumed, tick) { Needs.bluetooth(ctx) }
    val notif = remember(resumed, tick) { Needs.notif(ctx) }
    val overlay = remember(resumed, tick) { Needs.overlay(ctx) }
    val battery = remember(resumed, tick) { Needs.battery(ctx) }
    val car = remember(resumed, tick) { if (prefs.carAddress.isBlank()) "" else prefs.carName }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.navigationBars)) {
        Row(Modifier.padding(start = 6.dp, end = 18.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.press("Назад", .88f, onBack).size(48.dp), Alignment.Center) { Icon(Ico.BACK, Accent, 28.dp) }
            T("Настройки", 34.sp, 800, Accent, Modifier.padding(start = 4.dp), lh = 1.0)
        }
        Column(Modifier.padding(horizontal = 18.dp), Arrangement.spacedBy(10.dp)) {
            Title("Кога да те подсещам")
            Line(Kind.CALL, "При обаждане", if (calls) "Готово. Виждам кой звъни." else "Трябва да видя кой ти се обажда.", calls, "Разреши") { asked = "call"; ask.launch(Needs.callPerms) }
            Line(Kind.CAR, "В колата", if (car.isNotBlank() && bt) "Когато се свърже „$car“." else "Избери Bluetooth трансмитера.", car.isNotBlank() && bt, if (car.isBlank()) "Избери" else "Разреши", always = true) {
                if (!bt) { asked = "car"; ask.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT)) } else pickCar = !pickCar
            }
            if (pickCar && bt) Column(Modifier.fillMaxWidth().animateContentSize().clip(R4).background(Soft).padding(12.dp), Arrangement.spacedBy(8.dp)) {
                val devices = remember(resumed, tick) { runCatching { ctx.getSystemService(BluetoothManager::class.java)?.adapter?.bondedDevices?.toList() }.getOrNull().orEmpty() }
                if (devices.isEmpty()) T("Не виждам сдвоени устройства. Включи Bluetooth и свържи телефона с трансмитера веднъж.", 16.sp)
                else T("Кое устройство е в колата?", 16.sp, 700)
                devices.forEach { d ->
                    val name = d.name ?: d.address
                    Box(Modifier.fillMaxWidth().press { prefs.carAddress = d.address; prefs.carName = name; pickCar = false; tick++ }.clip(R4).background(Paper).defaultMinSize(minHeight = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp), Alignment.CenterStart) {
                        T(name, 17.sp, 700, if (d.address == prefs.carAddress) Accent else Ink)
                    }
                }
            }
            Toggle("Казвай ми го на глас в колата", voice) { voice = it; prefs.carVoice = it }
            Line(Kind.PLUG, "На зарядното", "Готово. Работи веднага.", true, "") {}
            Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = 62.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Stitch(Kind.NONE, 40.dp)
                Column(Modifier.weight(1f)) { T("Вечерта", 19.sp, 800, lh = 1.2); T("За всичко без случка.", 15.sp, lh = 1.25) }
                fun move(by: Int) { evening = (evening + by + 1440) % 1440; prefs.evening = evening; Moments.scheduleEvening(ctx) }
                Step("−") { move(-30) }
                T(timeText(evening), 19.sp, 800)
                Step("+") { move(30) }
            }

            Title("За да изскача навреме")
            Line(null, "Известия", if (notif) "Разрешени." else "Без тях не мога да те подсетя.", notif, "Разреши") {
                if (Build.VERSION.SDK_INT >= 33) { asked = "notif"; ask.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS)) }
                else ctx.open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName), details)
            }
            Line(null, "Картичка върху екрана", if (overlay) "Разрешена, и докато говориш." else "За да се вижда, докато ти звънят.", overlay, "Разреши") {
                ctx.open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg), Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION), details)
            }
            Line(null, "Без пестене на батерия", if (battery) "Готово." else "За да не ме приспива телефонът.", battery, "Разреши") {
                ctx.open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg), Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS), details)
            }
            if (Needs.xiaomi) {
                Line(null, "Xiaomi: автоматично стартиране", "Включи Възелче в списъка.", false, "Отвори") {
                    ctx.open(Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")), details)
                }
                Line(null, "Xiaomi: заключен екран", "Включи „Показване на заключен екран“ и „Изскачащи прозорци на заден план“.", false, "Отвори") {
                    ctx.open(Intent("miui.intent.action.APP_PERM_EDITOR").setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
                        .putExtra("extra_pkgname", ctx.packageName), details)
                }
            }

            Title("Пробвай")
            T("Натисни и изчакай 3 секунди. Можеш да излезеш от приложението.", 16.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Kind.CALL, Kind.CAR, Kind.PLUG, Kind.NONE).forEach { k -> Chip(k.label) { Moments.test(ctx.applicationContext, k) } }
            }

            Title("Бутон на началния екран")
            T("„Сетих се“ и микрофон, без да отваряш приложението.", 16.sp)
            Go("Сложи бутона", Modifier.fillMaxWidth()) {
                val m = AppWidgetManager.getInstance(ctx)
                val ok = m.isRequestPinAppWidgetSupported && runCatching { m.requestPinAppWidget(ComponentName(ctx, QuickWidget::class.java), null, null) }.getOrDefault(false)
                if (!ok) Toast.makeText(ctx, "Задръж пръст на началния екран → Уиджети → Възелче", Toast.LENGTH_LONG).show()
            }

            Title("Обновяване")
            upd.info?.let { UpdateBox(it, upd, scope, compact = false) } ?: run {
                T(if (upd.checking) "Проверявам…" else if (upd.failed) "Не успях да проверя. Има ли интернет?" else "Имаш последната версия.", 16.sp)
                Box(Modifier.fillMaxWidth().press { scope.launch { upd.check(ctx) } }.clip(R4).background(Soft).defaultMinSize(minHeight = 50.dp), Alignment.Center) { T("Провери за нова версия", 17.sp, 800, Accent) }
            }
            Spacer(Modifier.height(10.dp))
            Band(animate = false)
            val v = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull().orEmpty() }
            T("Възелче $v\nРазработено от Ивайло Анастасов\nВсичко се пази само в телефона ти.", 15.sp, modifier = Modifier.padding(bottom = 24.dp))
        }
    }
}

@Composable private fun Title(s: String) = T(s, 24.sp, 800, modifier = Modifier.padding(top = 20.dp, bottom = 2.dp), lh = 1.1)

@Composable
private fun Step(s: String, onClick: () -> Unit) =
    Box(Modifier.press(if (s == "+") "По-късно" else "По-рано", .88f, onClick).size(44.dp).clip(R4).background(Soft), Alignment.Center) { T(s, 24.sp, 800, Accent, lh = 1.0) }

@Composable
private fun Line(k: Kind?, title: String, sub: String, ok: Boolean, action: String, always: Boolean = false, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().then(if (!ok || always) Modifier.press(onClick = onClick) else Modifier).defaultMinSize(minHeight = 62.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        if (k != null) Stitch(k, 40.dp)
        Column(Modifier.weight(1f)) { T(title, 19.sp, 800, lh = 1.2); T(sub, 15.sp, lh = 1.25) }
        if (ok) Box(Modifier.size(44.dp), Alignment.Center) { Icon(Ico.CHECK, Accent, 28.dp, 3f) }
        else Box(Modifier.clip(R4).background(Accent).defaultMinSize(minHeight = 44.dp).padding(horizontal = 14.dp), Alignment.Center) { T(action, 16.sp, 800, Color.White) }
    }

@Composable
private fun Toggle(s: String, on: Boolean, set: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().press { set(!on) }.defaultMinSize(minHeight = 48.dp).padding(start = 52.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        T(s, 16.sp, 700, modifier = Modifier.weight(1f), lh = 1.25)
        val x by androidx.compose.animation.core.animateDpAsState(if (on) 24.dp else 2.dp, androidx.compose.animation.core.spring(dampingRatio = .6f), label = "x")
        Box(Modifier.size(54.dp, 32.dp).clip(R4).background(if (on) Accent else Color(0xFFC9BCA4))) { Box(Modifier.offset(x, 2.dp).size(28.dp).clip(R4).background(Paper)) }
    }

// ---------- updates ----------

class UpdateState {
    var info by mutableStateOf<UpdateInfo?>(null)
    var checking by mutableStateOf(false)
    var failed by mutableStateOf(false)
    var progress by mutableStateOf<Float?>(null)

    suspend fun check(ctx: Context) {
        if (checking) return
        checking = true
        val r = Updater.check(ctx)
        failed = r.isFailure; if (r.isSuccess) info = r.getOrNull()
        checking = false
    }

    fun install(ctx: Context, scope: CoroutineScope) {
        val u = info ?: return
        if (progress != null) return
        if (!Updater.canInstall(ctx)) {
            Toast.makeText(ctx, "Разреши на Възелче да инсталира и натисни пак", Toast.LENGTH_LONG).show()
            Updater.openInstallPermission(ctx); return
        }
        scope.launch {
            progress = 0f
            val f = Updater.download(ctx, u) { progress = it }
            progress = null
            if (f != null) Updater.install(ctx, f) else Toast.makeText(ctx, "Свалянето не успя. Провери интернета.", Toast.LENGTH_LONG).show()
        }
    }
}

@Composable
fun UpdateBox(u: UpdateInfo, st: UpdateState, scope: CoroutineScope, compact: Boolean) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth().press { st.install(ctx, scope) }.clip(R4).background(Accent).padding(14.dp), Arrangement.spacedBy(6.dp)) {
        T("Нова версия ${u.version}", 19.sp, 800, Color.White, lh = 1.2)
        val p = st.progress
        T(if (p != null) "Свалям… ${(p * 100).toInt()}%" else "Докосни, за да обновиш. Възлите остават.", 16.sp, 700, Color.White, lh = 1.25)
        val notes = remember(u) { u.notes.lines().filterNot { it.startsWith("Co-Authored-By") || it.startsWith("Claude-Session") || it.startsWith("Свали Vazelche.apk") }.joinToString("\n").trim() }
        if (!compact && notes.isNotBlank()) T(notes, 15.sp, 500, Color.White)
        if (p != null) Box(Modifier.fillMaxWidth().height(6.dp).clip(R4).background(Color(0x55FFFFFF))) { Box(Modifier.fillMaxWidth(p).fillMaxHeight().background(Color.White)) }
    }
}
