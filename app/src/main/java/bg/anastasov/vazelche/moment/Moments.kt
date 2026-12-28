package bg.anastasov.vazelche.moment

import android.Manifest
import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import bg.anastasov.vazelche.MainActivity
import bg.anastasov.vazelche.QuickActivity
import bg.anastasov.vazelche.R
import bg.anastasov.vazelche.data.*
import java.util.Calendar

fun Context.has(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

/** One occasion that just happened, with the things that waited for it. */
data class Moment(val kind: Kind, val who: String, val items: List<Item>) {
    val heading get() = when (kind) {
        Kind.CALL -> "Преди да затвориш:"
        Kind.NONE, Kind.SHOP -> "Остана ли време?"
        else -> "Нали щеше:"
    }
    val what get() = when (kind) {
        Kind.CALL -> if (who.isBlank()) "Обаждане" else who
        Kind.CAR -> "Качи се в колата"
        Kind.PLUG -> "Телефонът се зарежда"
        else -> "Преди края на деня"
    }
}

object Moments {
    const val CH_LOUD = "moments"; const val CH_QUIET = "quiet"; const val CH_WATCH = "watch"
    private val main = Handler(Looper.getMainLooper())
    private val last = HashMap<String, Long>()

    fun channels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_LOUD, "Подсещания", NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_QUIET, "Подсещания без звук", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CH_WATCH, "Какво чака", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
    }

    /** False if the same occasion already fired within [ms]. */
    private fun fresh(key: String, ms: Long): Boolean {
        val now = android.os.SystemClock.elapsedRealtime(); val before = last[key]
        if (before != null && now - before < ms) return false
        last[key] = now; return true
    }

    fun pending(kind: Kind): List<Item> = Store.items.value.filter {
        if (kind == Kind.NONE) it.kind == Kind.NONE || it.kind == Kind.SHOP else it.kind == kind
    }

    fun call(ctx: Context, number: String, attempt: Int = 0) {
        main.removeCallbacksAndMessages(CALL_TOKEN); if (attempt == 0) Overlay.closeIf(Kind.CALL)
        val waiting = pending(Kind.CALL).ifEmpty { return }
        val name = if (number.isBlank()) "" else contactName(ctx, number)
        val hit = waiting.filter { i ->
            when {
                i.phone.isNotBlank() -> number.isNotBlank() && Names.digits(i.phone) == Names.digits(number)
                i.person.isBlank() -> true
                else -> name.isNotBlank() && Names.match(i.person, name)
            }
        }
        // No personal data in the log, only whether each step worked.
        Log.i("Vazelche", "call: number=${number.isNotBlank()} name=${name.isNotBlank()} waiting=${waiting.size} hit=${hit.size} attempt=$attempt")
        if (hit.isNotEmpty()) show(ctx, Moment(Kind.CALL, name, hit))
        // The phone book sometimes answers with nothing right after a restart or a sync, so ask again.
        else if (number.isNotBlank() && name.isBlank() && attempt < 3) later(1200) { call(ctx, number, attempt + 1) }
    }

    private val CALL_TOKEN = Any()
    private fun later(ms: Long, r: Runnable) = main.postAtTime(r, CALL_TOKEN, android.os.SystemClock.uptimeMillis() + ms)

    fun callEnded() {
        main.removeCallbacksAndMessages(CALL_TOKEN)
        later(8000) { Overlay.closeIf(Kind.CALL) }
    }

    fun plug(ctx: Context) {
        val l = pending(Kind.PLUG).ifEmpty { return }
        if (fresh("plug", 60_000)) show(ctx, Moment(Kind.PLUG, "", l))
    }

    /** The phone needs a few seconds before sound goes to the transmitter. */
    fun car(ctx: Context) {
        if (pending(Kind.CAR).isEmpty() || !fresh("car", 10 * 60_000)) return
        main.postDelayed({
            val l = pending(Kind.CAR)
            if (l.isNotEmpty()) {
                show(ctx, Moment(Kind.CAR, "", l))
                if (Prefs(ctx).carVoice) Speaker.say(ctx, spoken(l))
            }
        }, 7000)
    }

    fun evening(ctx: Context) {
        val l = pending(Kind.NONE)
        if (l.isNotEmpty()) notify(ctx, Moment(Kind.NONE, "", l), loud = true)
    }

    /** „Пробвай“ in the settings: the real thing, with a sample if nothing is waiting. */
    fun test(ctx: Context, kind: Kind) = main.postDelayed({
        val l = pending(kind).ifEmpty { listOf(Item(-1, kind, "Да пробвам Възелче")) }
        val m = Moment(kind, l.first().person, if (kind == Kind.CALL) l.filter { it.person == l.first().person } else l)
        if (kind == Kind.NONE) notify(ctx, m, loud = true) else show(ctx, m)
        if (kind == Kind.CAR && Prefs(ctx).carVoice) Speaker.say(ctx, spoken(l))
    }, 3000)

    private fun spoken(l: List<Item>) = "Нали щеше: " + l.joinToString(". ") { it.text }

    private fun show(ctx: Context, m: Moment) {
        val drawn = Settings.canDrawOverlays(ctx) && Overlay.show(ctx.applicationContext, m)
        // Except over a call, the card stays hidden until the phone is unlocked, so ring there too.
        val locked = ctx.getSystemService(KeyguardManager::class.java).isKeyguardLocked
        val ringing = m.kind == Kind.CALL && locked
        notify(ctx, m, loud = (!drawn || locked) && !ringing)
        // On a locked phone the call screen needs a moment to appear; a heads-up before that would be missed.
        if (ringing) later(2000) { notify(ctx.applicationContext, m, loud = true) }
    }

    private fun notifId(k: Kind) = 100 + k.ordinal

    fun notify(ctx: Context, m: Moment, loud: Boolean) {
        val nm = NotificationManagerCompat.from(ctx)
        val open = PendingIntent.getActivity(ctx, notifId(m.kind), Intent(ctx, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_MOMENT, m.kind.key).putExtra(MainActivity.EXTRA_WHO, m.who)
            .putExtra(MainActivity.EXTRA_IDS, m.items.map { it.id }.toLongArray())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = NotificationCompat.Builder(ctx, if (loud) CH_LOUD else CH_QUIET)
            .setSmallIcon(R.drawable.ic_notif).setColor(0xFF1F6F6B.toInt())
            .setContentTitle(if (m.kind == Kind.NONE) m.heading else "${m.what} · ${m.heading.trimEnd(':')}")
            .setContentText(m.items.joinToString(" · ") { it.text })
            .setStyle(NotificationCompat.InboxStyle().also { s -> m.items.take(6).forEach { s.addLine(it.text) } })
            .setCategory(Notification.CATEGORY_REMINDER)
            .setPriority(if (loud) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_LOW)
            .setContentIntent(open).setAutoCancel(true)
        if (m.items.size <= 3) m.items.forEach { i ->
            b.addAction(0, "✓ " + i.text, PendingIntent.getBroadcast(ctx, i.id.toInt(),
                Intent(ctx, DoneReceiver::class.java).setData(Uri.parse("item:${i.id}"))
                    .putExtra("kind", m.kind.key).putExtra("who", m.who).putExtra("ids", m.items.map { it.id }.toLongArray()),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }
        if (Build.VERSION.SDK_INT < 33 || ctx.has(Manifest.permission.POST_NOTIFICATIONS))
            runCatching { @Suppress("MissingPermission") nm.notify(notifId(m.kind), b.build()) }
    }

    /** After something is done: refresh or remove its notification. */
    fun refresh(ctx: Context, kind: Kind, who: String, ids: LongArray) {
        val left = Store.items.value.filter { it.id in ids }
        if (left.isEmpty()) NotificationManagerCompat.from(ctx).cancel(notifId(kind))
        else notify(ctx, Moment(kind, who, left), loud = false)
    }

    private fun contactName(ctx: Context, number: String): String {
        if (!ctx.has(Manifest.permission.READ_CONTACTS)) return ""
        val quick = runCatching {
            ctx.contentResolver.query(Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)),
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else "" }
        }.onFailure { Log.w("Vazelche", "lookup failed: ${it.javaClass.simpleName}") }.getOrNull().orEmpty()
        if (quick.isNotBlank()) return quick
        // Fall back to comparing the last digits of every saved number.
        val want = Names.digits(number)
        if (want.length < 6) return ""
        return runCatching {
            ctx.contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME), null, null, null)?.use { c ->
                while (c.moveToNext()) if (Names.digits(c.getString(0).orEmpty()) == want) return@use c.getString(1)
                ""
            }
        }.getOrNull().orEmpty()
    }

    fun scheduleEvening(ctx: Context) {
        val min = Prefs(ctx).evening
        val c = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, min / 60); set(Calendar.MINUTE, min % 60); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        val pi = PendingIntent.getBroadcast(ctx, 1, Intent(ctx, EveningReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        ctx.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, c.timeInMillis, pi)
    }

    fun quickIntent(ctx: Context, voice: Boolean): PendingIntent = PendingIntent.getActivity(ctx, if (voice) 11 else 10,
        Intent(ctx, QuickActivity::class.java).setAction(if (voice) "voice" else "write")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}
