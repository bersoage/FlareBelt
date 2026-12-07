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
}
