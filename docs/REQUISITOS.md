# FlareBelt: requisitos

Este documento es la especificación funcional completa. Lo que dice acá lo pidió el dueño del proyecto (Ber). Si algo no está, se pregunta antes de inventarlo.

## 0. Qué es y qué no es

- **Es** una biblioteca de videos locales (pelis y series en mkv y mp4) para **Android TV**, que es la prioridad, y también para **teléfonos Android**.
- **No es** un reproductor. Reproduce mandando el archivo a un reproductor externo. El recomendado es [JustAnotherPlayer](https://github.com/bersoage/JustAnotherPlayer), del mismo autor, pero se puede elegir otro.
- Toma como modelo la biblioteca de **NOVA Video Player** (ver [NOVA-REFERENCIA.md](NOVA-REFERENCIA.md)): hace lo mismo, sin sus fallas y con mejoras.
- Lo visto se sincroniza en las dos direcciones con **Simkl**.

## 1. Fuentes de video

| Tipo | Detalle |
|---|---|
| Memoria interna de la TV o el teléfono | Carpetas elegidas por el usuario |
| USB o disco externo | Se reconoce por el **número de serie o UUID del volumen**, nunca por la ruta de montaje, que en Android cambia |
| Carpeta de red (SMB) | PC, NAS. La ruta (host o IP) se puede **editar** si cambia la IP, sin perder nada |

- Formatos: `.mkv` y `.mp4`.
- La misma película o capítulo en dos fuentes aparece **una sola vez** y se reproduce desde la que esté disponible.

## 2. Indexado y limpieza

Regla de oro: **"no está" no es lo mismo que "no lo puedo ver"**.

| Situación | Qué hace FlareBelt |
|---|---|
| Fuente desconectada (PC apagada, sin red, USB afuera) | **No borra nada.** Muestra la biblioteca igual, con el aviso "fuente desconectada" |
| Fuente conectada y la carpeta está, pero falta un archivo puntual | Durante el escaneo automático, **pregunta** antes de sacarlo del índice |
| Fuente conectada pero falta la carpeta entera | Pregunta (puede ser un disco desenchufado) |
| Botón **"Reindexar y limpiar"** (lo aprieta el usuario) | Saca del índice **sin preguntar** lo que ya no está, **solo en las fuentes conectadas en ese momento**. Si una fuente no responde, para esa fuente no se limpia nada y se avisa |

- Antes de cada "Reindexar y limpiar" se hace un **backup automático**.
- El índice se guarda en el dispositivo. No se recorre la red cada vez que se abre la app.
- Escaneo automático: al abrir la app y periódicamente en segundo plano. Agrega lo nuevo.

## 2b. Tres grupos: Pelis, Series y Otros videos

Pedido de Ber (2026-12-06), para la etapa de TMDb:

- **Pelis:** lo que TMDb reconoce como película.
- **Series:** lo que TMDb reconoce como capítulo de una serie.
- **Otros videos:** lo que no está en ninguna base de datos (videos del perro, personales, etc.). Tienen **sección propia en el menú**, ordenados por carpeta y fecha, y se pueden pasar a mano a Peli o Serie si TMDb no los reconoció.

## 3. Huella de archivo: renombrar y mover sin duplicar

Problema de NOVA: si cambiás el nombre de un archivo o lo movés de carpeta, lo toma como nuevo y aparece en "recién agregados".

Solución:

- Cada archivo tiene una **huella** = tamaño exacto + hash de los **primeros 64 KB** + hash de los **últimos 64 KB** (estilo OpenSubtitles hash). Lee unos 128 KB por archivo, así que es rápida aunque el archivo esté en la red.
- Al escanear, una ruta nueva cuya huella coincide con la de una ruta indexada que desapareció es **el mismo archivo movido o renombrado**: se actualiza la ruta.
- Se conserva todo: **fecha en que se agregó** (no aparece en "recién agregados"), estado de visto, posición para retomar, correcciones manuales y análisis técnico.
- Ejemplo: `avenger.endgame.1080p.hdr.acc.dv.atmos.psa.mkv` → `Avenger Endgame.mkv`, o de una carpeta de sueltos a `Pelis/Avengers/`. Sigue siendo el mismo.
- **Pendiente de decidir:** cuando se *reemplaza* un archivo por otra versión de la misma peli (de 1080p a 4K), la huella cambia. Hay que definir si conserva la fecha de agregada (se reconoce como la misma peli por su ID de TMDb) o si aparece como recién agregada. Ver [PENDIENTES.md](PENDIENTES.md).

## 4. Metadatos (TMDb)

- Fuente: **TMDb**. Pósters, fondos, fechas, duración, géneros, actores con foto, sinopsis **en español**, temporadas, episodios con título e imagen, puntaje y fecha del próximo episodio.
- Identificación por nombre de archivo: `Serie S02E05.mkv` o `Película (2021).mkv`. Las palabras técnicas del nombre (1080p, hdr, dv, atmos, etc.) se ignoran para buscar.
- Si no reconoce algo o lo reconoce mal, **corrección manual**, que queda guardada y sobrevive a renombres gracias a la huella.
- **Pendiente:** qué fecha de estreno usar (mundial, la de Argentina o elegible en Ajustes).

## 5. Análisis técnico de cada archivo

Se hace una sola vez al indexar, leyendo solo los encabezados del contenedor.

- **Video:** códec, perfil, nivel, resolución, relación de aspecto, fps, bitrate, profundidad (8 o 10 bits), **HDR10, HDR10+, HLG, Dolby Vision con su perfil (5, 7 u 8)** y 3D.
- **Audio, por pista:** códec (AC3, E-AC3, DTS, TrueHD, AAC…), canales (2.0, 5.1, 7.1), Atmos si se puede detectar, idioma, nombre de la pista y pista por defecto.
- **Subtítulos:** internos (formato SRT, ASS o PGS, idioma, forzados) y externos (archivos `.srt` al lado del video).
- **Uso en la interfaz:** insignias en tarjetas y fichas (`4K` `DV` `HDR10` `5.1` `ESP·ING` `SUB ESP`) y filtros ("con audio en español", "Dolby Vision").

## 6. Orden y filtros

**Filtro** (el "ojito"): **Todas / No vistas / Empezadas**, para pelis y series.

**Pelis**, todo en las dos direcciones:
- Nombre
- **Fecha de estreno exacta (día, mes y año)**. NOVA solo ordena por año en la vista principal de TV, y dentro del mismo año queda desordenado. Esto es lo más importante.
- Año, fecha agregada, última reproducción, duración, puntaje y tamaño

**Series**, todo en las dos direcciones:
- Nombre
- Fecha de estreno de la serie (su primer capítulo)
- **Último capítulo emitido**, según TMDb: el último que salió en el mundo, no el último que está en el disco
- Último capítulo que hay en el disco
- **Empezadas primero** (seguir viendo): ordenadas por la última vez que se vio algo
- Fecha agregada y puntaje

El orden y el filtro de cada pantalla **se guardan** y no se pierden al reiniciar.

## 7. Qué se muestra: el disco manda

- La biblioteca muestra **solo lo que está en el disco**. Simkl es el índice virtual y el historial: lo que se vio y no se tiene no aparece en FlareBelt.
- **Única excepción:** los **próximos capítulos** de las series agendadas (sección 9).

## 8. Simkl: sincronización bidireccional

- **Login con código (PIN o código de dispositivo):** la TV muestra un código y se carga desde el teléfono. Nada de tipear la contraseña con el control remoto.
- Al indexar un archivo de algo que **ya figura como visto en Simkl**, aparece marcado como visto, aunque se haya visto en el cine o en otro lado.
- Marcar o desmarcar en Simkl actualiza FlareBelt, y al revés. Ante un conflicto **gana el cambio más reciente**. Para traer solo lo que cambió se usa el endpoint de actividades de Simkl.
- **Sin conexión:** los cambios quedan en una cola local y se suben después.
- Si el token se vence, **se renueva solo**. Si falla, **se avisa** en vez de desconectarse sin decir nada, que es una falla conocida de NOVA con Trakt.
- Requisitos de la API de Simkl: mostrar la marca y enlazar a la página de Simkl de cada título, y respetar los límites de pedidos. Detalle en [ARQUITECTURA.md](ARQUITECTURA.md).
- Trakt, como opción a futuro y no ahora: una cuenta gratis permite una sola app conectada. Bingers queda descartado porque su API es paga.

## 9. Series: marcar en bloque y agenda

**Marcar en bloque**, al agregar una serie nueva o desde su ficha:
- **"Al día"**: todo lo emitido hasta hoy queda como visto. Pide confirmación y se puede deshacer.
- **"Temporada vista"**: se elige cuál o cuáles.
- **"Hasta acá"**: parado en un capítulo, se marcan como vistos ese y todos los anteriores.
- Se marca en FlareBelt y en Simkl al mismo tiempo.
- Si no falta ningún capítulo emitido, la ficha muestra la insignia **"Al día"** en lugar de "17 de 25 vistos".

**Agenda (próximos capítulos):**
- Cada serie tiene un interruptor, **apagado de entrada**. Nombre propuesto: **"Agendar serie"** (nombre final pendiente).
- Prendido: en la ficha de la serie, debajo de los capítulos que se tienen, aparece la sección **"Próximos"** con los que todavía no salieron, **apagados y en gris**:
  - con nombre si TMDb lo tiene: `E10 · La tormenta · 11 dic 2026 · en 7 días`
  - sin nombre: `E11 · 18 dic 2026`
  - sin fecha: `E12 · Fecha a confirmar`
  - no se pueden reproducir ni marcar como vistos
- La serie también entra en la pantalla **Agenda** del menú (Hoy, Esta semana, Más adelante).
- Cuando un capítulo se estrena y el archivo aparece en el disco, se "enciende" y pasa a la lista normal.
- Si TMDb marca la serie como finalizada, el interruptor se apaga solo y avisa "Serie finalizada".

## 10. Reproducción

- **Reproductor elegible** en Ajustes. Se recomienda JustAnotherPlayer.
- Se abre con un intent `ACTION_VIEW` **pidiendo resultado** (API de MX Player: extra `return_result=true`, y `position` para retomar).
- Al volver, el reproductor devuelve `end_by` (`playback_completion` o `user`), `position` y `duration` en milisegundos. JustAnotherPlayer ya lo hace: ver `PlayerActivity.finish()` en su repo.
- VLC devuelve el resultado en su propio formato, que también hay que leer.
- **Umbral de visto: 90%** por defecto, configurable entre 80% y 95% en Ajustes.
  - Mayor o igual al umbral, o `end_by=playback_completion`: **vista**, se marca en Simkl.
  - Menor al umbral: **empezada**, con la posición guardada en FlareBelt y en Simkl (playback), para retomar desde cualquier dispositivo.
- **Con Simkl:** al abrir el video, `scrobble/start` con el porcentaje desde donde se retoma. Al volver, se informa cómo terminó. Si se cruzó el umbral propio, se agrega al historial directamente, porque el umbral de Simkl es un 80% fijo.
- Si el reproductor elegido no devuelve nada: marcar a mano o estimar por el tiempo que estuvo abierto, **y avisar de esa limitación**.

## 11. Datos, backup y actualizaciones

- **Base de datos y configuración en una carpeta accesible** (por ejemplo `Documents/FlareBelt`), no en las carpetas privadas de la app. La carpeta se configura **dentro de la app**: muchas Android TV no traen el selector de archivos del sistema.
- **Exportar e importar** la configuración completa (fuentes, correcciones, ajustes, estado local) para no perder nada tras un formateo.
- **Copia automática del backup** en una carpeta de red elegida, por ejemplo en la PC. Si la TV se resetea, al reconectar se ofrece restaurar.
- **Actualización desde GitHub Releases** de `bersoage/FlareBelt`: al abrir se fija si hay versión nueva y avisa con la lista de cambios. Al aceptar, baja el APK y abre el instalador de Android. Además hay un botón "Buscar actualizaciones" en Ajustes. El pendrive solo hace falta la primera vez.
  - Se necesita el permiso de instalar apps (`REQUEST_INSTALL_PACKAGES`), que se acepta una sola vez.
  - **Todas las versiones firmadas con la misma clave.**
  - Cada beta lleva su número en el nombre del APK y de la versión (beta N).

## 12. Plataformas e interfaz

- **Android TV:** manejo completo con control remoto (D-pad), foco siempre visible, ícono y **banner de 320×180** para el lanzador.
- **Teléfono:** la misma app con interfaz táctil. La lógica (índice, Simkl, huella) se comparte.
- Pantallas y estilo: ver [UI.md](UI.md).
- Idioma de la interfaz: **español (rioplatense)**.
- En Ajustes, sección "Acerca de" con la firma: **«@Sr.BernS - Bernardo Soage - Corrientes Argentina»**.
