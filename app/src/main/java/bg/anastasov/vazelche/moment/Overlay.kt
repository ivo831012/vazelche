package bg.anastasov.vazelche.moment

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import bg.anastasov.vazelche.data.Kind
import bg.anastasov.vazelche.data.Store
import bg.anastasov.vazelche.ui.MomentCard

/** The card that drops over whatever is on the screen, also during a call. */
@SuppressLint("StaticFieldLeak")
object Overlay {
    private class Owner : SavedStateRegistryOwner, LifecycleOwner {
        val reg = LifecycleRegistry(this)
        private val saved = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = reg
        override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry
        init { saved.performRestore(null); reg.currentState = Lifecycle.State.RESUMED }
    }

    private var view: ComposeView? = null
    private var owner: Owner? = null
    private var kind: Kind? = null

    fun show(ctx: Context, m: Moment): Boolean {
        close()
        return runCatching {
            val o = Owner()
            val v = ComposeView(ctx)
            v.setViewTreeLifecycleOwner(o); v.setViewTreeSavedStateRegistryOwner(o)
            val ids = m.items.map { it.id }.toLongArray()
            v.setContent {
                MomentCard(m, onDone = { Store.remove(it.id); Moments.refresh(ctx, m.kind, m.who, ids) }, onClose = { close() })
            }
            @Suppress("DEPRECATION")
            val lp = WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT)
            lp.gravity = Gravity.CENTER
            ctx.getSystemService(WindowManager::class.java).addView(v, lp)
            view = v; owner = o; kind = m.kind
        }.isSuccess
    }

    fun closeIf(k: Kind) { if (kind == k) close() }

    fun close() {
        val v = view ?: return
        runCatching { v.context.getSystemService(WindowManager::class.java).removeView(v) }
        owner?.reg?.currentState = Lifecycle.State.DESTROYED
        view = null; owner = null; kind = null
    }
}
