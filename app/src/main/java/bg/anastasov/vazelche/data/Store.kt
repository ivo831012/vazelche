package bg.anastasov.vazelche.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class Kind(val key: String, val label: String) {
    CALL("call", "Звъни"), CAR("car", "Кола"), PLUG("plug", "Зарядно"), SHOP("shop", "Пазар"), NONE("none", "Вечер");
    companion object { fun of(k: String?) = entries.find { it.key == k } ?: NONE }
}

data class Item(val id: Long, val kind: Kind, val text: String, val person: String = "", val phone: String = "")

/** Heading for a group of things that wait for the same moment. */
fun titleOf(k: Kind, person: String): String = when (k) {
    Kind.CALL -> "Когато се обади ${person.ifBlank { "някой" }}"
    Kind.CAR -> "Когато се кача в колата"
    Kind.PLUG -> "Когато сложа телефона да се зарежда"
    Kind.SHOP -> "Когато съм в магазина"
    Kind.NONE -> "Просто да не забравя"
}

fun countText(n: Int) = if (n == 1) "1 нещо чака" else "$n неща чакат"

object Store {
    private val state = MutableStateFlow<List<Item>>(emptyList())
    val items: StateFlow<List<Item>> = state
    private var file: File? = null
    /** Runs after every change, so the watcher service and the widget keep up. */
    var onChange: (() -> Unit)? = null

    @Synchronized fun init(ctx: Context) {
        if (file != null) return
        val f = File(ctx.filesDir, "items.json")
        file = f
        state.value = read(f) ?: read(File(f.path + ".bak")) ?: emptyList()
    }

    private fun read(f: File): List<Item>? = runCatching {
        val a = JSONArray(f.readText())
        (0 until a.length()).map { a.getJSONObject(it) }.map {
            Item(it.getLong("id"), Kind.of(it.getString("kind")), it.getString("text"), it.optString("person"), it.optString("phone"))
        }
    }.getOrNull()

    @Synchronized private fun set(l: List<Item>) {
        state.value = l
        val f = file ?: return
        runCatching {
            val a = JSONArray()
            l.forEach { a.put(JSONObject().put("id", it.id).put("kind", it.kind.key).put("text", it.text).put("person", it.person).put("phone", it.phone)) }
            val tmp = File(f.path + ".tmp"); tmp.writeText(a.toString())
            if (f.exists()) f.copyTo(File(f.path + ".bak"), overwrite = true)
            tmp.renameTo(f)
        }
        onChange?.invoke()
    }

    @Synchronized fun newId() = maxOf(System.currentTimeMillis(), (state.value.maxOfOrNull { it.id } ?: 0) + 1)
    @Synchronized fun put(i: Item) = set(if (state.value.any { it.id == i.id }) state.value.map { if (it.id == i.id) i else it } else state.value + i)
    @Synchronized fun remove(id: Long) { if (state.value.any { it.id == id }) set(state.value.filter { it.id != id }) }
    @Synchronized fun restore(i: Item, at: Int) { if (state.value.none { it.id == i.id }) set(state.value.toMutableList().apply { add(at.coerceIn(0, size), i) }) }
}

class Prefs(ctx: Context) {
    private val p = ctx.applicationContext.getSharedPreferences("prefs", Context.MODE_PRIVATE)
    var evening: Int get() = p.getInt("evening", 20 * 60); set(v) = p.edit().putInt("evening", v).apply()
    var carAddress: String get() = p.getString("car", "")!!; set(v) = p.edit().putString("car", v).apply()
    var carName: String get() = p.getString("carName", "")!!; set(v) = p.edit().putString("carName", v).apply()
    var carVoice: Boolean get() = p.getBoolean("carVoice", true); set(v) = p.edit().putBoolean("carVoice", v).apply()
}

fun timeText(min: Int) = "%02d:%02d".format(min / 60, min % 60)
