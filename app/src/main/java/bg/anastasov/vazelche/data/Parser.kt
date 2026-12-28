package bg.anastasov.vazelche.data

/** What a sentence means: when to remind, who is involved, and what to do. */
data class Parsed(val kind: Kind, val person: String, val text: String, val note: Note = Note.NONE)

/** Things the user asked for that the app can't sense yet. */
enum class Note { NONE, HOME, UNKNOWN }

/** Understands sentences like „Когато се обади Мартин, да го питам за парите“. */
object Parser {
    // Matching runs on the lower-cased text, so no locale or unicode regex flags are needed.
    private const val W = "(?:когато|щом|като)"
    private const val CALL = "(?:обади|обажда|обадя|звънне|звъни|звънна)"
    private val starts = Regex("^$W\\s+")
    private val breaks = Regex("\\s*,\\s*|\\s+(?=да\\s)")
    private val placeEnd = Regex("(?:колата|кола|зарядното|зарядно|зарежда|магазина|магазин|пазара|пазар)$")
    private val callNoBreak = Regex("^$W\\s+(.*?$CALL(?:\\s+на)?\\s+[^\\s,]+(?:\\s+(?:ми|си))?)\\s+(.+)$")
    private val placeNoBreak = Regex("^$W\\s+(.*?(?:колата|кола|зарядното|зарядно|зарежда|магазина|магазин|пазара|пазар|прибера|вкъщи))\\s+(.+)$")
    private val reversed = Regex("^(.+?)\\s*,?\\s+$W\\s+(.+)$")
    private val buy = Regex("^(?:да\\s+)?(?:купя|купи)\\s+(.+)$")
    private val buyInside = Regex("(?:^|\\s)(?:да\\s+)?(?:купя|купи)(?:\\s|$)")
    private val nameAfter = Regex("$CALL\\s+(?:на\\s+)?(.+)$")
    private val nameBefore = Regex("^(.+?)\\s+(?:ми\\s+)?(?:се\\s+)?$CALL\\s*(?:ми)?$")

    private fun kindOf(cond: String): Kind? = when {
        Regex("обад|обажд|звън").containsMatchIn(cond) -> Kind.CALL
        Regex("кола|карам|шофир").containsMatchIn(cond) -> Kind.CAR
        Regex("заряд|зарежд").containsMatchIn(cond) -> Kind.PLUG
        Regex("магазин|пазар").containsMatchIn(cond) -> Kind.SHOP
        else -> null
    }

    private fun isHome(cond: String) = Regex("прибер|вкъщи|у дома").containsMatchIn(cond)

    private fun cap(s: String) = s.trim().replaceFirstChar { it.uppercaseChar() }

    private fun person(low: String, orig: String): String {
        val g = (nameAfter.find(low) ?: nameBefore.find(low))?.groups?.get(1) ?: return ""
        val p = orig.substring(g.range.first, g.range.last + 1).trim()
        return if (p.lowercase() in setOf("някой", "ми", "се", "телефонът", "телефона")) "" else cap(p)
    }

    fun parse(input: String): Parsed {
        val s = input.trim().trimEnd('.', '!', ' ').replace(Regex("\\s+"), " ")
        if (s.isEmpty()) return Parsed(Kind.NONE, "", "")
        val low = s.lowercase()
        if (low.length != s.length) return Parsed(Kind.NONE, "", cap(s))

        fun build(cond: IntRange, text: IntRange): Parsed? {
            val c = low.substring(cond)
            val k = kindOf(c) ?: return null
            val t = s.substring(text)
            return Parsed(k, if (k == Kind.CALL) person(c, s.substring(cond)) else "", cap(t))
        }

        val head = starts.find(low)
        if (head != null) {
            val from = head.range.last + 1
            fun loose(): Parsed? {
                for (r in listOf(callNoBreak, placeNoBreak)) {
                    val m = r.find(low) ?: continue
                    build(m.groups[1]!!.range, m.groups[2]!!.range)?.let { return it }
                    if (isHome(m.groupValues[1])) return Parsed(Kind.NONE, "", cap(s), Note.HOME)
                }
                return null
            }
            // The first break after which the part before it already names an occasion.
            var any = false
            for (m in breaks.findAll(low, from)) {
                if (m.range.first <= from || m.range.last + 1 >= s.length) continue
                any = true
                val c = low.substring(from, m.range.first)
                if (isHome(c)) return Parsed(Kind.NONE, "", cap(s), Note.HOME)
                val p = build(from until m.range.first, m.range.last + 1 until s.length) ?: continue
                // Words of the task itself slipped in before the break: „…в колата зареди и да купя вода“.
                val messy = if (p.kind == Kind.CALL) p.person.count { it == ' ' } > 2 else !placeEnd.containsMatchIn(c) && placeNoBreak.containsMatchIn(low.substring(0, m.range.first))
                return (if (messy) loose() else null) ?: p
            }
            return (if (any) null else loose()) ?: Parsed(Kind.NONE, "", cap(s), Note.UNKNOWN)
        }
        reversed.find(low)?.let { m ->
            build(m.groups[2]!!.range, m.groups[1]!!.range)?.let { p ->
                val g = buy.find(p.text.lowercase())
                return if (p.kind == Kind.SHOP && g != null) p.copy(text = cap(p.text.substring(g.groups[1]!!.range))) else p
            }
            if (isHome(m.groupValues[2])) return Parsed(Kind.NONE, "", cap(s), Note.HOME)
        }
        buy.find(low)?.let { return Parsed(Kind.SHOP, "", cap(s.substring(it.groups[1]!!.range))) }
        if (buyInside.containsMatchIn(low)) return Parsed(Kind.SHOP, "", cap(s))
        return Parsed(Kind.NONE, "", cap(s))
    }
}

/** Matches the name the user said to the name in the phone book. */
object Names {
    private val map = mapOf('а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "e", 'ж' to "zh", 'з' to "z",
        'и' to "i", 'й' to "i", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s",
        'т' to "t", 'у' to "u", 'ф' to "f", 'х' to "h", 'ц' to "ts", 'ч' to "ch", 'ш' to "sh", 'щ' to "sht", 'ъ' to "a",
        'ь' to "i", 'ю' to "iu", 'я' to "ia")
    private val family = listOf(setOf("maika", "mama", "mami", "mom"), setOf("bashta", "tatko", "tate", "tati", "dad"))
    private val skip = setOf("mi", "si", "ot", "na", "s")

    fun tokens(s: String): List<String> = s.lowercase().map { map[it] ?: if (it.isLetterOrDigit()) it.toString() else " " }
        .joinToString("").replace('y', 'i').replace('w', 'v').replace("ph", "f").replace(Regex("i+"), "i")
        .split(' ').filter { it.isNotBlank() && it !in skip }

    private fun same(a: String, b: String): Boolean =
        a == b || family.any { a in it && b in it } || (minOf(a.length, b.length) >= 4 && (a.startsWith(b) || b.startsWith(a)))

    fun match(said: String, contact: String): Boolean {
        val a = tokens(said); val b = tokens(contact)
        return a.isNotEmpty() && b.isNotEmpty() && a.all { x -> b.any { same(x, it) } }
    }

    /** The last digits, so +359 88… and 088… count as the same number. */
    fun digits(n: String): String = n.filter { it.isDigit() }.takeLast(8)
}
