package app.flarebelt.scan

/** Un archivo que ya está en el índice. */
data class Known(val id: Long, val path: String, val size: Long, val fingerprint: String)

/**
 * Qué cambió en una fuente desde el último escaneo (docs/ARQUITECTURA.md, "Huella"):
 * - [added]: archivos nuevos, con su huella.
 * - [moved]: rutas nuevas con la huella de una ruta que desapareció = el mismo archivo movido o renombrado
 *   (se conserva todo: fecha de agregado, visto, posición…).
 * - [changed]: misma ruta pero otro tamaño (se reemplazó el archivo): huella nueva.
 * - [seen]: siguen igual.
 * - [missing]: estaban y ya no aparecen. Qué se hace con ellos lo decide quien llama (preguntar o limpiar).
 */
data class Plan(
    val added: List<Pair<Listed, String>>,
    val moved: List<Pair<Long, Listed>>,
    val changed: List<Triple<Long, Listed, String>>,
    val seen: List<Long>,
    val missing: List<Long>,
)

/**
 * Arma el [Plan]. [fp] calcula la huella; si no se puede leer el archivo devuelve null y ese archivo
 * se saltea en esta vuelta (si ya estaba indexado se da por visto: "no lo puedo leer" no es "no está").
 */
fun plan(known: List<Known>, listed: List<Listed>, fp: (Listed) -> String?): Plan {
    val byPath = known.associateBy { it.path }
    val listedPaths = listed.mapTo(HashSet()) { it.path }
    val added = ArrayList<Pair<Listed, String>>()
    val moved = ArrayList<Pair<Long, Listed>>()
    val changed = ArrayList<Triple<Long, Listed, String>>()
    val seen = ArrayList<Long>()

    val fresh = ArrayList<Listed>()
    for (l in listed) {
        val k = byPath[l.path]
        when {
            k == null -> fresh += l
            k.size == l.size -> seen += k.id
            else -> {
                val f = fp(l)
                if (f == null) seen += k.id else changed += Triple(k.id, l, f)
            }
        }
    }

    // Los que desaparecieron, agrupados por huella, para reconocer movidos y renombrados.
    val vanished = known.filter { it.path !in listedPaths }
    val vanishedByFp = vanished.groupByTo(HashMap()) { it.fingerprint }.mapValues { ArrayDeque(it.value) }
    val reused = HashSet<Long>()
    for (l in fresh) {
        val f = fp(l) ?: continue
        val v = vanishedByFp[f]?.removeFirstOrNull()
        if (v != null) { moved += v.id to l; reused += v.id } else added += l to f
    }
    val missing = vanished.filter { it.id !in reused }.map { it.id }
    return Plan(added, moved, changed, seen, missing)
}
