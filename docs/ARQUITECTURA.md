# FlareBelt: arquitectura propuesta

Es una **propuesta** para arrancar. Las decisiones grandes se confirman con Ber antes de escribir código. Todo lo que dependa de una API externa se verifica contra su documentación actual, porque estas notas pueden haber quedado viejas.

## Stack sugerido

| Parte | Propuesta | Por qué |
|---|---|---|
| Lenguaje | Kotlin | Estándar actual en Android |
| UI TV | Jetpack Compose para TV (`androidx.tv`) | Foco y D-pad nativos |
| UI teléfono | Jetpack Compose (Material 3) | Comparte modelos y lógica con TV |
| Módulos | `core` (índice, huella, Simkl, TMDb), `app-tv`, `app-phone` o un solo APK con dos interfaces | **A decidir con Ber**: un APK es más simple para las actualizaciones |
| Base de datos | Room (SQLite) | Ubicada o copiada en la carpeta accesible: ver Datos |
| SMB | smbj o jcifs-ng | Leer listados y rangos de bytes (huella, encabezados) |
| Análisis técnico | **Lector propio** de encabezados MKV (EBML) y MP4 (cajas), sin dependencias (`scan/Tech.kt`, beta 18). DV por `dvcC`/`dvvC` | Validar con archivos reales DV y Atmos; HDR10+ pendiente |
| Tareas de fondo | WorkManager | Escaneo periódico, cola de sincronización y backups |
| Red | OkHttp + Retrofit o Ktor | TMDb, Simkl y GitHub |
| Imágenes | Coil | Pósters y fondos con caché |

## Modelo de datos (borrador)

- **Fuente:** id, tipo (`local` / `usb` / `smb`), identificador estable (UUID del volumen para USB, host editable para SMB), raíz, último estado (conectada / desconectada / cuándo).
- **Archivo:** id, fuente, ruta relativa, tamaño, **huella**, fecha de agregado, análisis técnico (JSON o tablas), último visto en el disco.
- **Título:** tipo (peli o episodio), IDs (TMDb, IMDb, Simkl), serie, temporada, episodio y si la coincidencia es manual.
- **Estado:** visto (sí o no, fecha), posición, porcentaje y cambio pendiente de subir.
- **Serie:** IDs, "Próximamente" prendido (sí o no), estado en TMDb (en emisión o finalizada) y próximos episodios en caché.
- **Ajustes:** reproductor, umbral, orden y filtro por pantalla, carpeta de datos, destino de backup y fecha de estreno a usar.

## Huella

```
huella = sha1( tamaño_en_bytes || primeros_64KB || últimos_64KB )
```

Al escanear: rutas nuevas sin coincidencia → archivo nuevo. Ruta nueva con la huella de una ruta que desapareció → **mover o renombrar** (se actualiza la ruta y se conserva todo). Dos rutas vivas con la misma huella → copias: se muestran una vez.

## Escaneo y limpieza (pseudocódigo)

```
para cada fuente:
  si no responde → marcar desconectada; NO tocar sus archivos; seguir
  listar archivos de video
  emparejar por ruta; lo que no empareja, por huella (mover o renombrar)
  nuevos → analizar + identificar (TMDb) + consultar Simkl
  faltantes:
    escaneo automático → preguntar al usuario
    "Reindexar y limpiar" → borrar del índice (con backup previo)
```

## TMDb

- API v3 con clave propia, guardada fuera del repo (`local.properties` o similar, nunca commiteada).
- Idioma de los datos: `es-AR` con respaldo en `es` y después en `en`.
- Fecha de estreno: **siempre la mundial**, el `release_date` del detalle de la película. No hace falta `release_dates` por país.
- Uso gratuito para fines no comerciales. Si algún día se vende la app, hay que revisar las condiciones.

## Simkl

Documentación: https://api.simkl.org

- **Login en TV (beta 24):** AUTH V2, `POST /oauth2/device` con `scope=media:read media:write` y se consulta `POST /oauth2/token` (grant device_code) cada `interval`. App registrada como "TV, devices & command line": no tiene `client_secret`. El `client_id` es público (Simkl dice que se puede publicar); está en `app/build.gradle.kts` (se puede pisar con el secreto `SIMKL_CLIENT_ID` o `simkl.clientId` en `local.properties`). Los tokens de usuario quedan solo en el equipo; Simkl revoca los que aparezcan en GitHub. Token de acceso 7 días, de refresco 180 (se renueva con `grant_type=refresh_token`, un solo dueño: `simkl/Simkl.kt`). Todos los pedidos llevan `client_id`, `app-name=flarebelt`, `app-version` y `User-Agent`.
- **Sincronización:**
  - consultar `sync/activities` para saber si algo cambió
  - traer solo lo nuevo (`sync/all-items` con fecha desde)
  - subir con `sync/history` y `sync/history/remove`
- **Durante la reproducción:** `scrobble/start` al abrir el video y `scrobble/stop` (o `pause`) al volver, con el progreso. Simkl marca vista con 80% o más. Como FlareBelt usa su propio umbral (90% por defecto), si el progreso cruza el umbral propio se agrega con `sync/history`.
- **Seguir viendo entre dispositivos:** `sync/playback`.
- **Límites:** 10 GET por segundo y 1 POST por segundo por `client_id` y por usuario. Hay que respetarlos para que no suspendan el `client_id`.
- **Atribución:** mostrar la marca Simkl y enlazar a la página de Simkl de cada título.
- **Gratis** para apps no comerciales, y para comerciales con menos de 150 USD por mes de ingresos.

## Reproductor externo

```kotlin
val intent = Intent(Intent.ACTION_VIEW).apply {
    setDataAndType(uri, "video/*")
    setPackage(reproductorElegido)           // ej. el paquete de JustAnotherPlayer
    putExtra("return_result", true)
    putExtra("position", posicionMs.toInt())  // para retomar
    putExtra("title", titulo)
}
// startActivityForResult / registerForActivityResult
// resultado: "end_by" = "playback_completion" | "user", "position", "duration" (ms)
```

- **Resuelto (beta 16):** todos los archivos (tele, USB y SMB) se le pasan al reproductor por un servidor HTTP propio en `127.0.0.1` (`play/StreamServer.kt`), con saltos (Range) y una clave al azar en la dirección, como hace NOVA. JustAnotherPlayer abre `http` sin nada especial.
- VLC usa sus propios extras de resultado: implementar un adaptador por reproductor.

## Datos y backup

- Carpeta pública configurable (por defecto `Documents/FlareBelt/`). Ojo con el almacenamiento con alcance (scoped storage) de Android: probar en la TV real qué permiso o método funciona, porque muchas TV no traen el selector de archivos del sistema.
- Backup: un `.zip` con la base de datos y los ajustes, con fecha. Se guarda en la carpeta local y se copia opcionalmente en una carpeta SMB.

## Actualizaciones

- `GET https://api.github.com/repos/bersoage/FlareBelt/releases/latest` (sin token, porque el repo es público).
- Comparar con la versión instalada, bajar el APK del release y abrir el instalador (`FileProvider` + `ACTION_VIEW` o `PackageInstaller`).
- **Clave de firma única** para todas las versiones (keystore fuera del repo).
