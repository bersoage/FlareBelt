package app.flarebelt.scan

import app.flarebelt.data.SourceRow

/*
 * Carpetas anidadas (beta 40): una carpeta indexada adentro de otra también indexada.
 * Cada archivo tiene que contar una sola vez: la de adentro manda y la de afuera la saltea.
 */

/** Dónde vive la fuente: la misma memoria/USB o el mismo recurso de la misma PC. */
fun placeOf(s: SourceRow): String =
    if (s.kind == "smb") "smb|" + (if (s.pcId > 0) "pc${s.pcId}" else s.host.lowercase()) + "|" + s.share.lowercase()
    else "vol|" + s.volume

/** Ruta para comparar: sin barras de más; en la PC sin mayúsculas (Windows no las distingue). */
fun pathKey(s: SourceRow, path: String): String = path.trim('/').let { if (s.kind == "smb") it.lowercase() else it }

/**
 * Si [inner] está adentro de [outer]: la ruta de [inner] relativa a la raíz de [outer] ("" = la misma carpeta).
 * Null si no tienen nada que ver.
 */
fun insideOf(inner: SourceRow, outer: SourceRow): String? {
    if (inner.id == outer.id || placeOf(inner) != placeOf(outer)) return null
    val i = pathKey(inner, inner.root)
    val o = pathKey(outer, outer.root)
    return when {
        o.isEmpty() -> i
        i == o -> ""
        i.startsWith("$o/") -> i.removePrefix("$o/")
        else -> null
    }
}

/** Subcarpetas de [s] (claves de [pathKey], relativas a su raíz) que tienen fuente propia: se saltean al escanear [s]. */
fun skipDirs(s: SourceRow, all: List<SourceRow>): Set<String> =
    all.mapNotNull { insideOf(it, s) }.filter { it.isNotEmpty() }.toSet()

/** ¿[path] (relativo a la raíz de [s]) cae en alguna de [skip]? */
fun underSkip(s: SourceRow, path: String, skip: Set<String>): Boolean {
    if (skip.isEmpty()) return false
    val k = pathKey(s, path)
    return skip.any { k == it || k.startsWith("$it/") }
}

/** ¿Las dos filas son el mismo archivo del disco (vistas desde dos fuentes anidadas)? */
fun samePlace(a: SourceRow, pathA: String, b: SourceRow, pathB: String): Boolean =
    placeOf(a) == placeOf(b) && pathKey(a, joinPath(a.root, pathA)) == pathKey(b, joinPath(b.root, pathB))

/**
 * Al agregar [s]: la fuente ya indexada con la que se pisa, si hay. [first] true = [s] queda adentro de esa;
 * false = [s] la contiene.
 */
fun overlapping(s: SourceRow, all: List<SourceRow>): Pair<SourceRow, Boolean>? {
    all.firstOrNull { insideOf(s, it) != null }?.let { return it to true }
    all.firstOrNull { insideOf(it, s) != null }?.let { return it to false }
    return null
}

/** El escaneo de [fs] sin entrar en las subcarpetas [skip] (claves de [pathKey] de [s]). */
class SkipFs(private val fs: SourceFs, private val s: SourceRow, private val skip: Set<String>) : SourceFs by fs {
    override fun list(dir: String): Pair<List<String>, List<Listed>> {
        if (underSkip(s, dir, skip)) return emptyList<String>() to emptyList()
        val (dirs, files) = fs.list(dir)
        return dirs.filter { !underSkip(s, it, skip) } to files
    }

    /** Con la delegación, [walk] usaría el [list] de [fs] y no este: se usa el de la interfaz. */
    override fun walk(): List<Listed> = super<SourceFs>.walk()
}
