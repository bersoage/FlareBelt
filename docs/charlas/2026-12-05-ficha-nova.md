# Charla del 5 dic 2026: ficha de NOVA → decisiones para FlareBelt

Registro de la charla entre Ber y Claude, desde que Ber mandó las capturas de la ficha de película de NOVA. Los mensajes de Ber van textuales; las respuestas de Claude, resumidas.

---

## 1. Captura: "Fuentes" con 2 versiones (22:55)

**Ber:** *(captura de NOVA: ficha con "Fuentes", dos versiones de la misma peli: 1080, 9,54 MB, Local y SD AV1 Opus 2.0, 2,23 MB, Local. Botones: Reproducir, Marcar como visto, Eliminar de la biblioteca, Eliminar información, Eliminar. Sección Subtítulo: "Obtener subtítulos online" y "Seleccionar subtítulos en almacenamiento")*

**Claude:** propuso llevarlo a FlareBelt así:

- Una sola ficha por peli, con una fila **"Versiones"** de tarjetas: resolución, HDR o DV, códec, audio, tamaño y fuente.
- "Reproducir" elige la mejor versión disponible (4K > 1080, DV > HDR10).
- Lo visto es de la peli y no del archivo.
- Esto **resuelve el pendiente del reemplazo de versión**: si se baja la 4K y se borra la 1080, la peli conserva todo y no aparece como recién agregada.

Le preguntó dos cosas a Ber: si "Eliminar" tenía que borrar el archivo del disco, y si quería subtítulos online.

## 2. Captura: "El botín" con 3 versiones (22:56)

**Ber:** "Acá una con 3" *(captura: El botín / The Rip. Fuentes: 4K HEVC 2,69 GB SMB, 1080 HEVC 5.1 AAC 1,69 GB Local y 1080 HEVC 1,69 GB SMB. Subtítulos integrados: más de 50 idiomas en lista)*

**Claude:** marcó tres fallas de NOVA que FlareBelt tiene que evitar:

1. **Las dos de 1080 son el mismo archivo** (mismo tamaño, una local y otra por SMB). FlareBelt, con la huella, las muestra como **una sola tarjeta** "Local y PC-BER", y reproduce desde la local.
2. **A las versiones por SMB les falta el audio**: NOVA no termina de analizar por red. En FlareBelt queda como **prueba obligatoria** que el análisis dé lo mismo por SMB que en local.
3. **La lista de 50 subtítulos no sirve.** Primero van los idiomas preferidos (Español latino, Español, Inglés y forzados) y el resto queda plegado en "+N idiomas más".

Detalle visual: el título se parte en dos líneas ("El / botín") y las insignias tapan el año.

## 3. Capturas: resto de la ficha (22:57)

**Ber:** *(dos capturas: Información del archivo `The.Rip.2026.1080p.10bit.WEBRip.6CH.x265.HEVC-PSA.mkv`, ruta `/storage/emulated/0/Movies/…`, 1,69 GB, HEVC 1920x808 24 fps, Inglés AAC 5.1 48 kHz; Argumento, Géneros, Director, Reparto en texto, Carteles, Fondos y Enlaces)*

**Claude:** propuso tomar:

- **Carteles y fondos elegibles** (por ejemplo, el póster en castellano), con la elección guardada aunque el archivo se renombre.
- **Información del archivo por versión.**
- Argumento, géneros y director.
- **Enlaces** a TMDb, IMDb y Simkl. El de Simkl es obligatorio por las reglas de su API.

Y propuso cambiar:

- **Reparto** con fotos, nombre y personaje, navegable con el control. Al tocar un actor, sus otras pelis que estén en el disco.
- **Orden de la ficha:** primero lo que se usa (reproducir, versiones, audio y subtítulos) y después el resto.

## 4. Subtítulos online (22:58)

**Ber:** "Dejemos subtitulos como pendiente para el final. Supongo que es otra api"

**Claude:** confirmó que es otra API (por ejemplo OpenSubtitles, con su clave y sus límites). Quedó en **REQUISITOS §14 "Para el final"**. Actualizó los documentos del proyecto con todo lo de las capturas (REQUISITOS §13).

## 5. Quitar o eliminar (22:59)

**Ber:** "Ambas"

**Claude:** quedaron las dos opciones:

- **"Quitar de la biblioteca":** el archivo queda en el disco, su huella va a una lista de **Excluidos** para que el escaneo no lo vuelva a agregar, y se puede deshacer en Ajustes.
- **"Eliminar archivo":** borra del disco con **doble confirmación**. La primera muestra nombre, ruta, tamaño y fuente; la segunda avisa "No se puede deshacer". Se elige qué versión borrar, nunca todas de una. Lo visto en Simkl no se toca.

## 6. Solo lectura (23:00)

**Ber:** "Igual recordá que delmdisco solo si no es compartir como solo lectura"

**Claude:** "Eliminar archivo" **solo se ofrece si se puede escribir en esa fuente**. En una carpeta de solo lectura el botón aparece apagado con "Carpeta de solo lectura". Se comprueba al conectar la fuente y otra vez justo antes de borrar.

## 7. Fecha de estreno (23:00)

**Ber:** "Estreno siempre mundial"

**Claude:** **siempre la fecha mundial** (`release_date` de TMDb). No hay opción en Ajustes. Pendiente resuelto.

## 8. Nombre del interruptor de próximos capítulos (23:01)

**Ber:** "No sería agendar sería algo como "Lo que de viene...""
**Ber:** "Próximamente"
**Ber:** "Soon en ingles"

**Claude:** nombre final **"Próximamente"** (en inglés **"Soon"**), el mismo para el interruptor de cada serie, la sección de capítulos en gris de la ficha y la pantalla del menú. Reemplaza a "Agendar serie" y "Agenda" en todos los documentos. La maqueta de la serie todavía dice "Agendar serie" y hay que actualizarla.

## 9. Próximos pasos (23:02)

**Ber:** "Entonces?"

**Claude:** armó el zip final (`FlareBelt-docs.zip`) y dejó los próximos pasos:

1. Adjuntar el zip en la charla de Code, con un mensaje para que lo suba a `bersoage/FlareBelt`, lea CLAUDE.md y docs/ y proponga la beta 1. Recomendación: **un solo APK** para TV y teléfono, y probar en la beta cómo abre JustAnotherPlayer los archivos de la PC.
2. Sacar la **clave de TMDb** (themoviedb.org → Ajustes → API) y el **`client_id` de Simkl** (simkl.com → Settings → Developer → app "FlareBelt"). No pegarlos en el chat ni en el repo.
3. Decir **"hacelo"** cuando guste la propuesta. La beta 1 es el esqueleto con el actualizador desde GitHub.

---

## Decisiones de esta charla (resumen)

| Tema | Decisión |
|---|---|
| Versiones de una peli | Una ficha, fila "Versiones". El mismo archivo en dos fuentes es una sola tarjeta |
| Reemplazo de versión | Conserva todo y no aparece como recién agregada |
| Análisis por SMB | Tiene que dar lo mismo que en local (prueba obligatoria) |
| Subtítulos en la ficha | Primero los idiomas preferidos, el resto plegado |
| Subtítulos online | Al final de todo |
| Póster y fondo | Elegibles y guardados |
| Reparto | Con fotos y navegable |
| Quitar o eliminar | Las dos. Eliminar con doble confirmación y solo si la fuente se puede escribir |
| Fecha de estreno | Siempre la mundial |
| Próximos capítulos | "Próximamente" / "Soon" |
