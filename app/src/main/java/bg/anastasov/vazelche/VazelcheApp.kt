package bg.anastasov.vazelche

import android.app.Application
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import bg.anastasov.vazelche.data.Store
import bg.anastasov.vazelche.moment.Moments
import bg.anastasov.vazelche.moment.WatchService

class VazelcheApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Moments.channels(this)
        Store.onChange = { WatchService.sync(this) }
        Moments.scheduleEvening(this)
    }
}

/** The home-screen button: one half writes, the other listens. */
class QuickWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) {
        val v = RemoteViews(ctx.packageName, R.layout.widget)
        v.setOnClickPendingIntent(R.id.write, Moments.quickIntent(ctx, false))
        v.setOnClickPendingIntent(R.id.say, Moments.quickIntent(ctx, true))
        v.setOnClickPendingIntent(R.id.band, PendingIntent.getActivity(ctx, 3, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
        ids.forEach { m.updateAppWidget(it, v) }
    }
}
