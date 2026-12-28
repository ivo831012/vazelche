package bg.anastasov.vazelche

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import bg.anastasov.vazelche.data.Kind
import bg.anastasov.vazelche.data.Store
import bg.anastasov.vazelche.moment.Moment
import bg.anastasov.vazelche.moment.Moments
import bg.anastasov.vazelche.moment.Overlay
import bg.anastasov.vazelche.moment.WatchService
import bg.anastasov.vazelche.ui.App
import bg.anastasov.vazelche.ui.MomentCard
import bg.anastasov.vazelche.ui.Quick

class MainActivity : ComponentActivity() {
    companion object { const val EXTRA_MOMENT = "moment"; const val EXTRA_WHO = "who"; const val EXTRA_IDS = "ids" }
    private var moment by mutableStateOf<Moment?>(null)
    private var resumed by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        val bars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handle(intent)
        setContent { App(moment, resumed) { moment = null } }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); handle(intent) }

    override fun onResume() { super.onResume(); resumed++; WatchService.sync(this) }

    /** A tapped notification opens the same card inside the app. */
    private fun handle(i: Intent?) {
        val k = i?.getStringExtra(EXTRA_MOMENT) ?: return
        val ids = i.getLongArrayExtra(EXTRA_IDS) ?: return
        val l = Store.items.value.filter { it.id in ids }
        if (l.isNotEmpty()) moment = Moment(Kind.of(k), i.getStringExtra(EXTRA_WHO).orEmpty(), l)
    }
}

/** Only the „Какво да не забравиш?“ sheet, over whatever was on the screen. */
class QuickActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(bars, SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        val shared = if (intent.action == Intent.ACTION_SEND) intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty() else ""
        val voice = savedInstanceState == null && intent.action == "voice"
        setContent {
            Quick(shared, voice) { saved ->
                if (saved) Toast.makeText(applicationContext, "Вързах възел", Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }
}

/** The card above the call screen of a locked phone. Touches outside it go to the call. */
class LockActivity : ComponentActivity() {
    companion object {
        var moment: Moment? = null
        private var open: java.lang.ref.WeakReference<LockActivity>? = null
        fun close() { open?.get()?.finish(); open = null }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val m = moment ?: run { finish(); return }
        open = java.lang.ref.WeakReference(this)
        if (android.os.Build.VERSION.SDK_INT >= 27) setShowWhenLocked(true)
        else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        window.setGravity(Gravity.CENTER)
        val ids = m.items.map { it.id }.toLongArray()
        setContent {
            MomentCard(m, { Store.remove(it.id); Moments.refresh(applicationContext, m.kind, m.who, ids) }, { Overlay.closeIf(m.kind); finish() })
        }
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
    }
}
