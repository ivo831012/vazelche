package bg.anastasov.vazelche.moment

import android.app.Service
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.telephony.TelephonyManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import bg.anastasov.vazelche.MainActivity
import bg.anastasov.vazelche.R
import bg.anastasov.vazelche.data.*

/** Incoming and outgoing calls. The number comes only with the call-log permission. */
class CallReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        if (i.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val state = i.getStringExtra(TelephonyManager.EXTRA_STATE)
        if (state == TelephonyManager.EXTRA_STATE_IDLE) {
            if (busy) { busy = false; Moments.callEnded() }
            return
        }
        @Suppress("DEPRECATION")
        val hasNumber = i.hasExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
        val number = @Suppress("DEPRECATION") i.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
        android.util.Log.i("Vazelche", "phone: $state extra=$hasNumber number=${!number.isNullOrBlank()} busy=$busy")
        // The number can come with a later broadcast than the first one.
        if (busy || !hasNumber) return
        busy = !number.isNullOrBlank()
        Moments.call(ctx.applicationContext, number.orEmpty())
    }
    companion object { private var busy = false }
}

/** The chosen Bluetooth device (the car's transmitter) just connected. */
class CarReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        if (i.action != BluetoothDevice.ACTION_ACL_CONNECTED) return
        val d = IntentCompat.getParcelableExtra(i, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java) ?: return
        val car = Prefs(ctx).carAddress
        if (car.isNotBlank() && d.address == car) Moments.car(ctx.applicationContext)
    }
}

class EveningReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) { Moments.evening(ctx); Moments.scheduleEvening(ctx) }
}

/** The „✓“ buttons in a notification. */
class DoneReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val id = i.data?.schemeSpecificPart?.toLongOrNull() ?: return
        Store.remove(id)
        Moments.refresh(ctx, Kind.of(i.getStringExtra("kind")), i.getStringExtra("who").orEmpty(), i.getLongArrayExtra("ids") ?: longArrayOf())
    }
}

/** After a restart, an update or a clock change. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) { Moments.scheduleEvening(ctx); WatchService.sync(ctx) }
}

/**
 * Runs only while something waits for a call, the car or the charger. Android tells
 * about the charger only to running apps, and the service keeps the phone from stopping us.
 */
class WatchService : Service() {
    private val power = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, i: Intent) = Moments.plug(applicationContext)
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ContextCompat.registerReceiver(this, power, IntentFilter(Intent.ACTION_POWER_CONNECTED), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        val n = Store.items.value.size
        val open = android.app.PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java), android.app.PendingIntent.FLAG_IMMUTABLE)
        val notif = NotificationCompat.Builder(this, Moments.CH_WATCH).setSmallIcon(R.drawable.ic_notif).setColor(0xFF1F6F6B.toInt())
            .setContentTitle(countText(n)).setContentText("Ще те подсетя, когато му дойде времето.")
            .setOngoing(true).setShowWhen(false).setSilent(true).setContentIntent(open)
            .addAction(0, "Сетих се за нещо", Moments.quickIntent(this, false))
            .addAction(0, "Кажи го", Moments.quickIntent(this, true)).build()
        runCatching {
            ServiceCompat.startForeground(this, 1, notif, if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        }.onFailure { stopSelf() }
        if (!needed()) stopSelf()
        return START_STICKY
    }

    override fun onDestroy() { runCatching { unregisterReceiver(power) }; super.onDestroy() }

    companion object {
        private fun needed() = Store.items.value.any { it.kind == Kind.CALL || it.kind == Kind.CAR || it.kind == Kind.PLUG }
        fun sync(ctx: Context) {
            val i = Intent(ctx, WatchService::class.java)
            runCatching { if (needed()) ContextCompat.startForegroundService(ctx, i) else ctx.stopService(i) }
        }
    }
}
