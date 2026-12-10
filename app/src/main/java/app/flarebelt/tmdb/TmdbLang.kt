package app.flarebelt.tmdb

/**
 * Idioma de los datos de TMDb (2026-12-10): sigue al de la app.
 * Devuelve las etiquetas a probar en orden ("es-AR", "es-MX"...). La primera es la que se pide;
 * las demás son para completar lo que falte. Al final, inglés de EE. UU. (salvo que ya esté).
 * Español queda como antes: Argentina, latino (México) y España.
 */
object TmdbLang {
    private val COUNTRY = mapOf(
        "en" to "US", "pt" to "BR", "zh" to "CN", "ja" to "JP", "ko" to "KR", "de" to "DE", "fr" to "FR",
        "it" to "IT", "ru" to "RU", "tr" to "TR", "id" to "ID", "hi" to "IN",
    )

    fun chain(language: String, country: String): List<String> {
        // Java llama "in" al indonesio.
        val lang = language.lowercase().let { if (it == "in") "id" else it }.ifBlank { "es" }
        val out = when (lang) {
            "es" -> listOf("es-AR", "es-MX", "es-ES")
            "pt" -> listOf("pt-BR", "pt-PT")
            else -> listOf("$lang-" + (country.uppercase().takeIf { it.length == 2 } ?: COUNTRY[lang] ?: lang.uppercase()))
        }
        return if (lang == "en") (out + "en-US").distinct() else out + "en-US"
    }

    /** "es-AR" -> ("AR", "es"), como vienen en las traducciones de TMDb. */
    fun split(tag: String): Pair<String, String> = tag.substringAfter('-') to tag.substringBefore('-')

    fun sameLanguage(a: String, b: String) = a.substringBefore('-') == b.substringBefore('-')
}
