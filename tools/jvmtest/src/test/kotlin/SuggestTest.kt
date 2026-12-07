import app.flarebelt.scan.Candidate
import app.flarebelt.scan.pickSuggestion
import app.flarebelt.scan.queryVariants
import app.flarebelt.scan.spelling
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SuggestTest {
    @Test fun variantes() {
        assertEquals(listOf("piter acending", "acending", "piter"), queryVariants("Piter Acending"))
        assertEquals(listOf("matrix"), queryVariants("Matrix"))
        val v = queryVariants("El señor de los anillos")
        assertEquals("el senor de los anillos", v[0])
        assertTrue("senor de los anillos" in v && "el senor de los" in v)
        assertTrue(v.size <= 5)
    }

    @Test fun ortografia() {
        assertTrue(spelling("Piter Acending", "Jupiter Ascending") > 0.75)
        assertTrue(spelling("Piter Acending", "Ascending") < 0.7)
        assertEquals(1.0, spelling("Matrix", "matrix"))
        assertEquals(0.0, spelling("", "algo"))
    }

    @Test fun elige() {
        // Lo que trae TMDb al buscar "acending" (en es-AR el título es otro; gana el original).
        val list = listOf(
            Candidate("Ascending", "Ascending", "2019-12-09"),
            Candidate("Trending", "Trending", "2024-12-07"),
            Candidate("El destino de Júpiter", "Jupiter Ascending", "2015-02-04"),
        )
        assertEquals(2, pickSuggestion("Piter Acending", null, list))
        assertNull(pickSuggestion("perro jugando en el patio", null, list))
        assertNull(pickSuggestion("cumple", null, emptyList()))
    }
}
