package bg.anastasov.vazelche

import bg.anastasov.vazelche.data.*
import org.junit.Assert.*
import org.junit.Test

class ParserTest {
    private fun ok(s: String, k: Kind, text: String, person: String = "", note: Note = Note.NONE) =
        assertEquals(s, Parsed(k, person, text, note), Parser.parse(s))

    @Test fun calls() {
        ok("Когато се обади Мария, да я поканя за Нова година", Kind.CALL, "Да я поканя за Нова година", "Мария")
        ok("когато се обади мартин питай го за парите", Kind.CALL, "Питай го за парите", "Мартин")
        ok("Щом звънне майка ми да я питам за баницата", Kind.CALL, "Да я питам за баницата", "Майка ми")
        ok("Когато Мартин се обади, да му кажа", Kind.CALL, "Да му кажа", "Мартин")
        ok("Когато се обади някой, да съм учтив", Kind.CALL, "Да съм учтив")
        ok("Да върна бормашината като се обади Калин", Kind.CALL, "Да върна бормашината", "Калин")
        ok("Когато се обади Иван Петров, да му пратя офертата", Kind.CALL, "Да му пратя офертата", "Иван Петров")
    }
    @Test fun messy() {
        ok("Когато се обади Мартин да му кажа, че закъснявам", Kind.CALL, "Да му кажа, че закъснявам", "Мартин")
        ok("когато се обади мартин питай го дали може да дойде", Kind.CALL, "Питай го дали може да дойде", "Мартин")
        ok("когато се кача в колата зареди и да купя вода", Kind.CAR, "Зареди и да купя вода")
        ok("Когато", Kind.NONE, "Когато")
        ok("Когато се обади Мартин", Kind.NONE, "Когато се обади Мартин", note = Note.UNKNOWN)
    }
    @Test fun places() {
        ok("Когато се кача в колата, да заредя", Kind.CAR, "Да заредя")
        ok("когато се кача в колата да заредя", Kind.CAR, "Да заредя")
        ok("Когато се кача в колата зареди гориво", Kind.CAR, "Зареди гориво")
        ok("Когато сложа телефона да се зарежда, да си изпия хапчето", Kind.PLUG, "Да си изпия хапчето")
        ok("когато сложа телефона да се зарежда да пусна пералнята", Kind.PLUG, "Да пусна пералнята")
        ok("Да пусна пералнята, когато включа зарядното", Kind.PLUG, "Да пусна пералнята")
    }
    @Test fun shop() {
        ok("Да купя кафе", Kind.SHOP, "Кафе")
        ok("купи крушка E14.", Kind.SHOP, "Крушка E14")
        ok("Купя батерии като съм в магазина", Kind.SHOP, "Батерии")
    }
    @Test fun rest() {
        ok("Да запиша час за зъболекар", Kind.NONE, "Да запиша час за зъболекар")
        ok("Когато се прибера, да полея цветята", Kind.NONE, "Когато се прибера, да полея цветята", note = Note.HOME)
        ok("Когато завали, да прибера прането", Kind.NONE, "Когато завали, да прибера прането", note = Note.UNKNOWN)
        ok("", Kind.NONE, "")
        ok("идея за клипче", Kind.NONE, "Идея за клипче")
    }
    @Test fun names() {
        assertTrue(Names.match("Мартин", "Мартин Колев"))
        assertTrue(Names.match("Мартин", "Martin Kolev"))
        assertTrue(Names.match("Мария", "Maria"))
        assertTrue(Names.match("Мария", "Mariya"))
        assertTrue(Names.match("Майка ми", "Мама"))
        assertFalse(Names.match("Мартин", "Мария"))
        assertFalse(Names.match("Иво", "Иван"))
        assertEquals(Names.digits("+359 88 812 3456"), Names.digits("088 812 3456"))
    }
}
