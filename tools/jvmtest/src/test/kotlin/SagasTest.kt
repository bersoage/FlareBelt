import app.flarebelt.scan.Movie
import app.flarebelt.scan.sagaName
import app.flarebelt.scan.sagas
import kotlin.test.Test
import kotlin.test.assertEquals

class SagasTest {
    private fun m(id: Long, title: String, date: String, col: Long, name: String = "") =
        Movie("m$id", id, title, title, "", date, "", 0.0, id, emptyList(), collectionId = col, collection = name)

    @Test fun nombres() {
        assertEquals("John Wick", sagaName("John Wick - Colección"))
        assertEquals("Harry Potter", sagaName("Colección Harry Potter"))
        assertEquals("Iron Man", sagaName("Iron Man Collection"))
        assertEquals("El Caballero de la Noche", sagaName("El Caballero de la Noche: Colección"))
    }

    @Test fun agrupa() {
        val l = listOf(
            m(4, "John Wick 4", "2023-03-24", 404609, "John Wick - Colección"),
            m(1, "John Wick", "2014-10-24", 404609, "John Wick - Colección"),
            m(2, "Batman Begins", "2005-06-15", 263, "El Caballero de la Noche: Colección"),
            m(3, "Suelta", "2020-01-01", 0),
            m(5, "Ávatar", "2009-12-18", 87096, "Avatar - Colección"),
            m(6, "Ávatar 2", "2022-12-16", 87096, "Avatar - Colección"),
        )
        val s = sagas(l)
        // Batman tiene una sola: no va. Orden por nombre sin acentos.
        assertEquals(listOf("Avatar", "John Wick"), s.map { it.name })
        assertEquals(listOf("John Wick", "John Wick 4"), s[1].movies.map { it.title })
    }

    @Test fun universos() {
        val l = listOf(
            m(1726, "Iron Man", "2008-04-30", 131292, "Iron Man - Colección"),
            m(10138, "Iron Man 2", "2010-04-28", 131292, "Iron Man - Colección"),
            m(299534, "Avengers: Endgame", "2019-04-24", 86311),
            m(209112, "Batman v Superman", "2016-03-23", 0),
            m(3, "Suelta", "2020-01-01", 0),
        )
        val u = mapOf(-1L to setOf(1726L, 10138L, 299534L, 999L), -2L to setOf(209112L))
        val s = sagas(l, u)
        // Marvel primero (3 en el disco, en orden de estreno); DC con una sola no va; la colección de Iron Man sigue.
        assertEquals(listOf("Universo Marvel", "Iron Man"), s.map { it.name })
        assertEquals(-1L, s[0].id)
        assertEquals(listOf("Iron Man", "Iron Man 2", "Avengers: Endgame"), s[0].movies.map { it.title })
        assertEquals(listOf("Iron Man"), sagas(l).map { it.name })
    }
}
