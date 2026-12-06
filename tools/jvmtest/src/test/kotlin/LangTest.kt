import app.flarebelt.scan.*
import kotlin.test.*
import java.io.File
import java.io.RandomAccessFile

class LangTest {
    @Test fun nombres() {
        assertEquals("Español", langName("spa")); assertEquals("Inglés", langName("eng"))
        assertEquals("Húngaro", langName("hun")); assertEquals("Griego", langBase("gre")); assertEquals("Griego", langBase("ell"))
        assertEquals("Checo", langName("cze")); assertEquals("Checo", langName("ces")); assertEquals("Francés", langName("fre"))
        assertEquals("Español (Latinoamérica)", langName("es-419")); assertEquals("Portugués (Brasil)", langName("pob"))
        assertEquals("Español", langBase("es-419")); assertEquals("ESP", langShort("es-419")); assertEquals("ING", langShort("en"))
        assertEquals("", langName("und")); assertEquals("", langName(""))
        assertEquals("Tailandés", langName("tha")); assertEquals("Hebreo", langName("heb"))
    }
    @Test fun sinMarca() {
        assertEquals("eng", trackLang("", "", "eng"))
        assertEquals("spa", trackLang("", "Español Latino", "eng"))
        assertEquals("eng", trackLang("eng", "Latino", "eng"))
        assertEquals("", trackLang("und", "", ""))
    }
    @Test fun mkvSubtitulos() {
        val f = File(javaClass.getResource("/e.mkv")!!.toURI())
        val t = RandomAccessFile(f, "r").use { r -> analyze({ off, len -> val b = ByteArray(minOf(len.toLong(), f.length() - off).toInt()); r.seek(off); r.readFully(b); b }, f.length(), "e.mkv") }
        println(t.subs.map { "${it.lang}|${it.name}" })
        val names = t.subs.map { langName(it.lang) }
        assertEquals("Húngaro", names[1]); assertEquals("Griego", names[2].substringBefore(" (")); assertEquals("Español (Latinoamérica)", names[3]); assertEquals("Español", names[4])
    }
}
