package app.flarebelt.scan

import app.flarebelt.data.FileRow
import app.flarebelt.data.SourceRow
import java.text.Collator
import java.util.Locale

/**
 * Lo que se muestra: un video aunque esté en varias fuentes (misma huella = misma copia, aparece una sola vez).
 * Todavía sin TMDb: el título sale del nombre del archivo.
 */
data class Item(
    val fingerprint: String,
    val title: String,
    val fileName: String,
    val size: Long,
    val addedAt: Long,
    val series: Boolean,
    val sources: List<String>,
    val available: Boolean,
)

private val SERIES = Regex("""(?i)(\bS\d{1,2}\s?E\d{1,3}\b|\b\d{1,2}x\d{2}\b)""")
private val collator = Collator.getInstance(Locale("es")).apply { strength = Collator.PRIMARY }

fun cleanTitle(fileName: String): String =
    fileName.substringBeforeLast('.').replace(Regex("[._]+"), " ").replace(Regex("\\s+"), " ").trim()

fun buildItems(sources: List<SourceRow>, files: List<FileRow>): List<Item> {
    val src = sources.associateBy { it.id }
    return files.filter { it.sourceId in src }
        .groupBy { it.fingerprint }
        .map { (fp, copies) ->
            val ok = copies.filter { !it.missing && src[it.sourceId]?.connected == true }
            val main = ok.firstOrNull() ?: copies.first()
            val name = main.path.substringAfterLast('/')
            Item(
                fingerprint = fp,
                title = cleanTitle(name),
                fileName = name,
                size = main.size,
                addedAt = copies.minOf { it.addedAt },
                series = SERIES.containsMatchIn(main.path),
                sources = copies.mapNotNull { src[it.sourceId]?.name }.distinct(),
                available = ok.isNotEmpty(),
            )
        }
        .sortedWith { a, b -> collator.compare(a.title, b.title) }
}

fun humanSize(b: Long): String = when {
    b >= 1L shl 30 -> "%.1f GB".format(Locale("es"), b / (1L shl 30).toDouble())
    b >= 1L shl 20 -> "%.0f MB".format(Locale("es"), b / (1L shl 20).toDouble())
    else -> "${b / 1024} KB"
}
