import app.flarebelt.tmdb.TmdbLang
import kotlin.test.Test
import kotlin.test.assertEquals

class TmdbLangTest {
    @Test fun spanishKeepsOldOrder() = assertEquals(listOf("es-AR", "es-MX", "es-ES", "en-US"), TmdbLang.chain("es", "ES"))
    @Test fun english() = assertEquals(listOf("en-US"), TmdbLang.chain("en", ""))
    @Test fun englishUk() = assertEquals(listOf("en-GB", "en-US"), TmdbLang.chain("en", "GB"))
    @Test fun brazil() = assertEquals(listOf("pt-BR", "pt-PT", "en-US"), TmdbLang.chain("pt", "BR"))
    @Test fun german() = assertEquals(listOf("de-DE", "en-US"), TmdbLang.chain("de", ""))
    @Test fun indonesianJavaCode() = assertEquals(listOf("id-ID", "en-US"), TmdbLang.chain("in", ""))
    @Test fun split() = assertEquals("AR" to "es", TmdbLang.split("es-AR"))
    @Test fun same() { assertEquals(true, TmdbLang.sameLanguage("es-AR", "es-ES")); assertEquals(false, TmdbLang.sameLanguage("es-AR", "en-US")) }
}
