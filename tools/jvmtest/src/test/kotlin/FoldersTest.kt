import app.flarebelt.scan.FolderRule
import app.flarebelt.scan.episodeOfName
import app.flarebelt.scan.folderItem
import app.flarebelt.scan.ruleFor
import app.flarebelt.scan.seasonOfFolder
import app.flarebelt.scan.unresolvedSubs
import kotlin.test.Test
import kotlin.test.assertEquals

class FoldersTest {
    @Test fun seasonFolders() {
        assertEquals(5, seasonOfFolder("Temporada 5"))
        assertEquals(5, seasonOfFolder("Season 05"))
        assertEquals(12, seasonOfFolder("S12"))
        assertEquals(3, seasonOfFolder("T3"))
        assertEquals(7, seasonOfFolder("7"))
        assertEquals(2, seasonOfFolder("The Big Bang Theory Season 2 [1080p]"))
        assertEquals(0, seasonOfFolder("Especiales"))
        assertEquals(null, seasonOfFolder("Los Simpsons"))
        assertEquals(null, seasonOfFolder("Extras"))
    }

    @Test fun episodeNames() {
        assertEquals(5 to 3, episodeOfName("The.Big.Bang.Theory.S05E03.1080p.x264.mkv", null))
        assertEquals(5 to 3, episodeOfName("Los Simpsons 5x03 - Homero va a la universidad.avi", null))
        assertEquals(5 to 3, episodeOfName("Los Simpsons 503.mkv", 5))
        assertEquals(12 to 3, episodeOfName("Simpsons 1203 [720p].mkv", 12))
        assertEquals(5 to 3, episodeOfName("Simpsons - 503 - Titulo.mkv", null))
        assertEquals(4 to 7, episodeOfName("07 - El que sea.mkv", 4))
        assertEquals(4 to 7, episodeOfName("Capitulo 7.mp4", 4))
        assertEquals(1 to 2, episodeOfName("E02 (2007) 1080p.mkv", 1))
        assertEquals(4 to null, episodeOfName("Homero.mkv", 4))
    }

    private val rule = FolderRule(1, "Disco", "Series/Los Simpsons", 456, "Los Simpson")

    @Test fun rules() {
        val other = FolderRule(1, "Disco", "Series", 1, "x")
        assertEquals(rule, ruleFor(listOf(other, rule), 1, "Series/Los Simpsons/Temporada 1/01.mkv"))
        assertEquals(other, ruleFor(listOf(other, rule), 1, "Series/Otra/01.mkv"))
        assertEquals(null, ruleFor(listOf(rule), 2, "Series/Los Simpsons/Temporada 1/01.mkv"))
        assertEquals(null, ruleFor(listOf(rule), 1, "Series/Los Simpsons 2/01.mkv"))
    }

    @Test fun items() {
        val a = folderItem(rule, "Series/Los Simpsons/Temporada 05/Los Simpsons 503 - Titulo.avi")
        assertEquals(5 to 3, a.season to a.episode)
        // La carpeta manda sobre el archivo.
        val b = folderItem(rule, "Series/Los Simpsons/Temporada 6/1x04.avi")
        assertEquals(6 to 4, b.season to b.episode)
        val c = folderItem(rule, "Series/Los Simpsons/Temporada 2/Disco 1/03.avi")
        assertEquals(2 to 3, c.season to c.episode)
        val d = folderItem(rule, "Series/Los Simpsons/S07E10.mkv")
        assertEquals(7 to 10, d.season to d.episode)
        val e = folderItem(rule, "Series/Los Simpsons/Pelicula/Los Simpson la pelicula.mkv")
        assertEquals(null, e.season)
        assertEquals(listOf("Pelicula"), unresolvedSubs(rule, listOf(a, b, c, d, e)))
        val r2 = rule.copy(seasons = mapOf("Pelicula" to -1))
        assertEquals(null to null, folderItem(r2, e.path).let { it.season to it.episode })
        assertEquals(emptyList(), unresolvedSubs(r2, listOf(folderItem(r2, e.path))))
        // Sueltos en la raíz, sin temporada en el nombre: temporada 1 (beta 52).
        val tb = FolderRule(1, "Disco", "03 - Series/Three Body Problem (San Ti)", 2, "x")
        val f = folderItem(tb, "03 - Series/Three Body Problem (San Ti)/The Three Body Problem (三体无水印版) - 07 [2022.4K.HEVC.8bit.AAC].mkv")
        assertEquals(1 to 7, f.season to f.episode)
        val g = folderItem(tb, "03 - Series/Three Body Problem (San Ti)/The Three Body Problem (三体无水印版) - 14 [2022 4K HEVC 8bit AAC].mkv")
        assertEquals(1 to 14, g.season to g.episode)
    }
}
