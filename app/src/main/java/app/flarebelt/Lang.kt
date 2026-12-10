package app.flarebelt

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.annotation.StringRes
import java.util.Locale

/**
 * Idioma de la app (2026-12-10). Todo el texto sale de strings.xml con [t].
 * Android 13+: el idioma por app lo guarda el sistema (LocaleManager) y aparece también en
 * Ajustes del sistema. Antes de 13: se guarda en preferencias y se aplica con createConfigurationContext.
 */
object Lang {
    /** "" = igual que el sistema. Etiquetas BCP-47; "in" en values = indonesio ("id"). */
    val CODES = listOf("", "en", "es", "pt-BR", "zh-CN", "ja", "ko", "de", "fr", "it", "ru", "tr", "id", "hi")
    val NATIVE = listOf("", "English", "Español", "Português (Brasil)", "简体中文", "日本語", "한국어",
        "Deutsch", "Français", "Italiano", "Русский", "Türkçe", "Bahasa Indonesia", "हिन्दी")

    private lateinit var app: Context
    @Volatile private var cached: Context? = null

    fun init(c: Context) { app = c.applicationContext; cached = null }

    fun current(): String =
        if (Build.VERSION.SDK_INT >= 33) {
            app.getSystemService(LocaleManager::class.java).applicationLocales.let { if (it.isEmpty) "" else it[0].toLanguageTag() }
                .let { tag -> CODES.firstOrNull { it.isNotEmpty() && tag.startsWith(it) } ?: tag }
        } else app.getSharedPreferences("lang", 0).getString("tag", "") ?: ""

    /** Cambia el idioma. En Android 13+ el sistema reabre las pantallas solo; antes hay que llamar a recreate(). */
    fun set(tag: String) {
        if (Build.VERSION.SDK_INT >= 33) {
            app.getSystemService(LocaleManager::class.java).applicationLocales =
                if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
        } else app.getSharedPreferences("lang", 0).edit().putString("tag", tag).apply()
        cached = null
    }

    /** Llamar si cambia el idioma del sistema. */
    fun reset() { cached = null }

    /** Contexto con el idioma elegido (para textos, widgets y notificaciones). */
    fun ctx(): Context = cached ?: run {
        val tag = current()
        val c = if (Build.VERSION.SDK_INT >= 33 || tag.isEmpty()) app
        else app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) })
        cached = c; c
    }

    /** El idioma en uso (para fechas, números y nombres de idiomas). */
    fun locale(): Locale = ctx().resources.configuration.locales[0]

    @Volatile private var coll: Pair<Locale, java.text.Collator>? = null

    /** Para ordenar por nombre sin mirar tildes ni mayúsculas, en el idioma en uso (uno por idioma, no uno por comparación). */
    fun collator(): java.text.Collator {
        val l = locale()
        coll?.let { if (it.first == l) return it.second }
        return java.text.Collator.getInstance(l).apply { strength = java.text.Collator.PRIMARY }.also { coll = l to it }
    }

    /** Para attachBaseContext de las actividades (solo hace falta antes de Android 13). */
    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= 33) return base
        val tag = base.getSharedPreferences("lang", 0).getString("tag", "") ?: ""
        if (tag.isEmpty()) return base
        return base.createConfigurationContext(Configuration(base.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) })
    }
}

/** Texto traducido. Sirve en composables y fuera de ellos. */
fun t(@StringRes id: Int, vararg args: Any?): String = Lang.ctx().getString(id, *args)

/** Plural traducido. */
fun tp(id: Int, n: Int, vararg args: Any?): String = Lang.ctx().resources.getQuantityString(id, n, *args)
