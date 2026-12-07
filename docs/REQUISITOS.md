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

**Carpetas anidadas (beta 40):** si una carpeta indexada está adentro de otra también indexada, cada archivo cuenta una sola vez: la de afuera saltea la subcarpeta con fuente propia y los repetidos se limpian en su próximo escaneo. «Eliminar archivo» saca todas las filas del mismo archivo. Al agregar una carpeta que se pisa con otra, se avisa y se pregunta.

## 2b. Tres grupos: Pelis, Series y Otros videos

Pedido de Ber (2026-12-06). **Hecho en la beta 11.**

- **Pelis:** lo que TMDb reconoce como película.
- **Series:** lo que TMDb reconoce como capítulo de una serie.
- **Otros videos:** lo que no está en ninguna base de datos (videos del perro, personales, etc.). Tienen **sección propia en el menú**, ordenados por carpeta y fecha, y se pueden pasar a mano a Peli o Serie si TMDb no los reconoció. Si TMDb encuentra algo parecido, pregunta «¿Es esta?» (beta 37); nunca lo asigna solo.

## 2c. Indexación en paralelo, pausable (beta 12)

Pedido de Ber (2026-12-06):
- Las fuentes se escanean **en paralelo** y TMDb identifica **a la par** (no espera a que termine el escaneo).
- Se puede **pausar, seguir donde quedó y cancelar** (discos con millones de archivos). Se guarda qué carpetas faltan.
- Pausada queda pausada; al abrir, pregunta "¿Seguir o Más tarde?". Cortada sin pausar: sigue sola.
- Reindexación **automática o manual**, a elección en Ajustes.
- Un archivo que tarda más de 30 s en leerse se saltea y se reintenta en la próxima pasada.
- Solo una pasada **completa** puede marcar faltantes.
- **Segundo plano (beta 14):** si se cierra la app, la indexación y TMDb siguen con un aviso de Android ("FlareBelt está indexando", con botón "Pausar"). El aviso se va solo cuando termina.
- **En modo Automática (beta 14):** cada unas 6 horas busca cambios aunque la app esté cerrada, y al enchufar un USB busca en la memoria de la tele y los USB. Las pausadas no se tocan. En Manual no hace nada solo.
- **Ruta completa (beta 14):** cada archivo muestra una tercera línea con la carpeta completa, una por fuente: `//NOMBRE-PC/compartida/carpeta/…/archivo` o `/storage/…/archivo`.

## 3. Huella de archivo: renombrar y mover sin duplicar

Problema de NOVA: si cambiás el nombre de un archivo o lo movés de carpeta, lo toma como nuevo y aparece en "recién agregados".

Solución:

- Cada archivo tiene una **huella** = tamaño exacto + hash de los **primeros 64 KB** + hash de los **últimos 64 KB** (estilo OpenSubtitles hash). Lee unos 128 KB por archivo, así que es rápida aunque el archivo esté en la red.
- Al escanear, una ruta nueva cuya huella coincide con la de una ruta indexada que desapareció es **el mismo archivo movido o renombrado**: se actualiza la ruta.
- Se conserva todo: **fecha en que se agregó** (no aparece en "recién agregados"), estado de visto, posición para retomar, correcciones manuales y análisis técnico.
- Ejemplo: `avenger.endgame.1080p.hdr.acc.dv.atmos.psa.mkv` → `Avenger Endgame.mkv`, o de una carpeta de sueltos a `Pelis/Avengers/`. Sigue siendo el mismo.
- **Reemplazo por otra versión** (de 1080p a 4K): la huella cambia, pero es la misma peli por su ID de TMDb, así que conserva todo y **no** aparece como recién agregada. Ver §13.

## 4. Metadatos (TMDb)

- Fuente: **TMDb**. Pósters, fondos, fechas, duración, géneros, actores con foto, sinopsis **en español**, temporadas, episodios con título e imagen, puntaje y fecha del próximo episodio.
- Identificación por nombre de archivo: `Serie S02E05.mkv` o `Película (2021).mkv`. Las palabras técnicas del nombre (1080p, hdr, dv, atmos, etc.) se ignoran para buscar.
- Si no reconoce algo o lo reconoce mal, **corrección manual**, que queda guardada y sobrevive a renombres gracias a la huella.
- **Fecha de estreno: siempre la mundial** (la `release_date` principal de TMDb, el primer estreno en cualquier país). No se usa la fecha de Argentina ni hay opción en Ajustes.

## 5. Análisis técnico de cada archivo

Se hace una sola vez al indexar, leyendo solo los encabezados del contenedor.

- **Video:** códec, perfil, nivel, resolución, relación de aspecto, fps, bitrate, profundidad (8 o 10 bits), **HDR10, HDR10+, HLG, Dolby Vision con su perfil (5, 7 u 8)** y 3D.
- **Audio, por pista:** códec (AC3, E-AC3, DTS, TrueHD, AAC…), canales (2.0, 5.1, 7.1), Atmos si se puede detectar, idioma, nombre de la pista y pista por defecto.
- **Subtítulos:** internos (formato SRT, ASS o PGS, idioma, forzados) y externos (archivos `.srt` al lado del video).
- **Uso en la interfaz:** insignias en tarjetas y fichas (`4K` `DV` `HDR10` `5.1` `ESP·ING` `SUB ESP`) y filtros ("con audio en español", "Dolby Vision").
- **Hecho en la beta 18** (`scan/Tech.kt`, lector propio de MKV y MP4, probado con archivos hechos con ffmpeg): códec, resolución, bits, fps, HDR10, HLG y Dolby Vision con perfil y compatibilidad (8.1, 7.6, 5); audio por pista con idioma, canales, por defecto y Atmos (MP4: bandera JOC de E-AC3; MKV: por ahora si el nombre de la pista lo dice); subtítulos internos con idioma y forzados. Se analiza en segundo plano una vez por archivo; "Volver a analizar todo" en Ajustes. Insignias en las carátulas, tres líneas en cada versión, "Reproducir 4K DV" y filtros "Dolby Vision" y "Audio en español". "Reproducir" prefiere DV > HDR10 > SDR a igual resolución.
- **Beta 55** (pedido de Ber): filtro **«Subtítulos en <idioma de la tele>: todas / con / sin»** en Pelis y Series (un solo botón que va rotando; se guarda). Idioma = el de Android. Cuentan los subtítulos internos no forzados y los externos al lado del video (`ExtSubsRepo`, una lectura por carpeta en segundo plano). Serie: «con» si todos sus capítulos los tienen, «sin» si a alguno le faltan. Lo que todavía no se sabe (sin analizar ni mirar la carpeta) solo aparece en «todas».
- **Beta 19:** el idioma de audio y subtítulos sale de la etiqueta y, si no hay, del nombre de la pista ("Español Latino", "Forzados"…); ya no se asume inglés. Todo se vuelve a analizar. "Pausar" de la notificación y "Pausar todo" también frenan el análisis.
- **Beta 20:** idiomas como NOVA. Manda la marca de la pista; en MKV, sin marca es inglés (la norma), salvo que el nombre diga otro idioma; "und" es sin idioma. Todos los idiomas con la lista de Android en castellano y con variante ("Español (Latinoamérica)", "Portugués (Brasil)"). Se vuelve a analizar todo.
- **Falta:** HDR10+ (va dentro de los cuadros), Atmos en MKV leyendo el audio, DTS-HD MA/DTS:X, 3D y subtítulos externos `.srt`.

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

**Hecho en la beta 15:** Pelis ordena por Estreno, Nombre, Agregada, Puntaje y Tamaño; Series por Nombre, Estreno, Último en el disco y Puntaje. Tocar el orden elegido lo da vuelta (↑/↓); lo que no tiene fecha o puntaje va al final. Filtro **Solo 4K**. Todo se guarda. Falta: "No vistas" y "Empezadas" (llegan con la reproducción), duración, última reproducción y "último capítulo emitido" según TMDb.
**Beta 21:** Series → Estreno ordena por el estreno del capítulo más nuevo que hay en el disco (TMDb, detalle de temporada).

## 7. Qué se muestra: el disco manda

- La biblioteca muestra **solo lo que está en el disco**. Simkl es el índice virtual y el historial: lo que se vio y no se tiene no aparece en FlareBelt.
- **Única excepción:** los **próximos capítulos** de las series con "Próximamente" prendido (sección 9).

## 8. Simkl: sincronización bidireccional

- **Login con código (PIN o código de dispositivo):** la TV muestra un código y se carga desde el teléfono. Nada de tipear la contraseña con el control remoto.
- Al indexar un archivo de algo que **ya figura como visto en Simkl**, aparece marcado como visto, aunque se haya visto en el cine o en otro lado.
- Marcar o desmarcar en Simkl actualiza FlareBelt, y al revés. Ante un conflicto **gana el cambio más reciente**. Para traer solo lo que cambió se usa el endpoint de actividades de Simkl.
- **Sin conexión:** los cambios quedan en una cola local y se suben después.
- Si el token se vence, **se renueva solo**. Si falla, **se avisa** en vez de desconectarse sin decir nada, que es una falla conocida de NOVA con Trakt.
- Requisitos de la API de Simkl: mostrar la marca y enlazar a la página de Simkl de cada título, y respetar los límites de pedidos. Detalle en [ARQUITECTURA.md](ARQUITECTURA.md).
- **Hecho en la beta 24 (sin probar con una cuenta real hasta tener el client_id):** AUTH V2 con código de dispositivo (el V1 se da de baja cerca de abril de 2027): la app se registra como "TV, devices & command line", sin `client_secret`. Token de 7 días que se renueva solo; si Simkl corta la sesión, se avisa en Ajustes. Primera vez: trae pelis, series y anime vistos y sube lo visto en FlareBelt que Simkl no tenía. Después: `/sync/activities` y, si cambió algo, solo lo nuevo; también desmarca lo desmarcado allá. Gana el cambio más reciente: lo marcado acá que falta subir manda. Cola local si no hay internet. Al reproducir: `scrobble/start`; al volver sin terminar, `scrobble/pause` (por debajo del 80% de Simkl); vista según el umbral propio, al historial. "Ver en Simkl" en la ficha de la peli y de la serie. Se sincroniza al abrir la app (como mucho cada 5 minutos) y con "Sincronizar ahora".
- Trakt, como opción a futuro y no ahora: una cuenta gratis permite una sola app conectada. Bingers queda descartado porque su API es paga.

## 9. Series: marcar en bloque y "Próximamente"

**Marcar en bloque**, al agregar una serie nueva o desde su ficha:
- **"Al día"**: todo lo emitido hasta hoy queda como visto. Pide confirmación y se puede deshacer.
- **"Temporada vista"**: se elige cuál o cuáles.
- **"Hasta acá"**: parado en un capítulo, se marcan como vistos ese y todos los anteriores.
- Se marca en FlareBelt y en Simkl al mismo tiempo.
- Si no falta ningún capítulo emitido, la ficha muestra la insignia **"Al día"** en lugar de "17 de 25 vistos".
- **Hecho en la beta 26:** "Al día" con "Deshacer", marcar/desmarcar temporada, y en vez de "Hasta acá": al marcar un capítulo ofrece marcar los anteriores y al desmarcarlo ofrece desmarcar los siguientes (no al terminar en el reproductor). Cuentan también los emitidos según TMDb que no están en el disco. Todo a Simkl en un solo envío. Orden de capítulos "del primero" / "del más nuevo", el mismo para todas las series.

**"Próximamente" (próximos capítulos):**
- Cada serie tiene un interruptor **"Próximamente"**, **apagado de entrada**. En la versión en inglés de la interfaz se llama **"Soon"**.
- Prendido: en la ficha de la serie, debajo de los capítulos que se tienen, aparece la sección **"Próximamente"** con los que todavía no salieron, **apagados y en gris**:
  - con nombre si TMDb lo tiene: `E10 · La tormenta · 11 dic 2026 · en 7 días`
  - sin nombre: `E11 · 18 dic 2026`
  - sin fecha: `E12 · Fecha a confirmar`
  - no se pueden reproducir ni marcar como vistos
- La serie también entra en la pantalla **"Próximamente"** del menú (Hoy, Esta semana, Más adelante).
- **Decisión de Ber (6 dic, beta 32):** en la pantalla Próximamente entran solas **las series que estás viendo en Simkl** (aunque no estén en el disco), más las que tengan el interruptor prendido. Estilo "Next" de la app de Simkl: carátula, nombre, "T3 E9 · jueves 22:00" y la cuenta grande a la derecha ("2 horas", "5 días"). Día y hora del calendario público de Simkl (`data.simkl.in/calendar/tv.json`, ~33 días); más allá, solo el día de TMDb (`next_episode_to_air`).
- **Hecho en la beta 32:** pantalla e interruptor en la ficha. **Hecho en la beta 41:** la sección gris de capítulos por salir dentro de la ficha de la serie (`Library.upcomingFor`: temporadas desde la última del disco, TMDb como mucho una vez por día; renglón «T3 E10 · nombre · fecha · en N días»).
- Cuando un capítulo se estrena y el archivo aparece en el disco, se "enciende" y pasa a la lista normal.
- Si TMDb marca la serie como finalizada, el interruptor se apaga solo y avisa "Serie finalizada".

**Lo del disco que Simkl no tiene (decisión de Ber, 6 dic, beta 33):** en cada sincronización (si cambió lo del disco o cada 6 h), las pelis y series del disco que no están en ninguna lista de Simkl y no tienen nada visto acá se agregan a **«Plan to watch»**, todo junto. Lo que ya se mandó una vez no se vuelve a mandar (si se saca de Simkl a propósito, no vuelve). Lo visto viaja como historial y Simkl lo pasa solo a «Watching» o «Completed».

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
- **Hecho en la beta 16:** Reproducir / Retomar desde hh:mm:ss / Desde el principio / Marcar vista en la ficha; en series "Reproducir T1 E3" (el último empezado o el primero sin ver) y Vista/No vista por capítulo. OK sobre una versión la reproduce. Ajustes → Reproducción: JustAnotherPlayer o "Preguntar cada vez", y umbral 80/85/90/95%. Si el reproductor no devuelve nada, avisa. Tilde azul y barra de progreso en las carátulas, fila "Seguir viendo", sección Empezadas y filtro Todas/No vistas/Empezadas. Falta: Simkl (scrobble) y VLC.
- **Beta 19:** "Preguntar cada vez" muestra la lista propia de reproductores instalados; en Ajustes se puede elegir cualquiera.

## 11. Datos, backup y actualizaciones

- **Base de datos y configuración en una carpeta accesible** (por ejemplo `Documents/FlareBelt`), no en las carpetas privadas de la app. La carpeta se configura **dentro de la app**: muchas Android TV no traen el selector de archivos del sistema.
- **Exportar e importar** la configuración completa (fuentes, correcciones, ajustes, estado local) para no perder nada tras un formateo.
- **Copia automática del backup** en una carpeta de red elegida, por ejemplo en la PC. Si la TV se resetea, al reconectar se ofrece restaurar.
- **Actualización desde GitHub Releases** de `bersoage/FlareBelt`: al abrir se fija si hay versión nueva y avisa con la lista de cambios. Al aceptar, baja el APK y abre el instalador de Android. Además hay un botón "Buscar actualizaciones" en Ajustes. El pendrive solo hace falta la primera vez.
  - Se necesita el permiso de instalar apps (`REQUEST_INSTALL_PACKAGES`), que se acepta una sola vez.
  - **Todas las versiones firmadas con la misma clave.**
  - Cada beta lleva su número en el nombre del APK y de la versión (beta N).

- **Hecho en la beta 61:** backup .zip con todo (índice con fuentes, PCs, usuario y contraseña, lo visto y correcciones; ajustes con la sesión de Simkl, carpetas asignadas e imágenes elegidas). Va a Documentos/FlareBelt de la tele y a la carpeta «FlareBelt backup» de una fuente de la PC (copia automática diaria, quedan 7). Restaurar reinicia la app; una tele reseteada ofrece restaurar al agregar la primera carpeta de la PC. A pedido de Ber lleva las contraseñas.

## 12. Plataformas e interfaz

- **Android TV:** manejo completo con control remoto (D-pad), foco siempre visible, ícono y **banner de 320×180** para el lanzador.
- **Teléfono:** la misma app con interfaz táctil. La lógica (índice, Simkl, huella) se comparte.
- Pantallas y estilo: ver [UI.md](UI.md).
- Idioma de la interfaz: **español (rioplatense)**.
- En Ajustes, sección "Acerca de" con la firma: **«@Sr.BernS - Bernardo Soage - Corrientes Argentina»**.

## 13. Ficha de película: versiones, imágenes y reparto

Tomado de la ficha de NOVA (capturas de Ber, 5 dic 2026), corrigiendo lo que hace mal.

**Versiones (NOVA las llama "Fuentes"):**
- Varios archivos de la **misma peli** (misma ID de TMDb) aparecen en **una sola ficha**, con una fila **"Versiones"**: una tarjeta por versión con resolución, HDR o DV, códec, audio, tamaño y fuente (Local, PC-BER, USB).
- **El mismo archivo en dos fuentes** (misma huella, por ejemplo una copia local y otra por SMB) es **una sola tarjeta** que muestra las dos fuentes ("Local y PC-BER"). Al reproducir se usa la local; si no está, la de red. NOVA las muestra como versiones distintas.
- **"Reproducir"** usa la mejor versión disponible (4K antes que 1080, DV antes que HDR10 y que SDR), salvo que el usuario elija otra. Si la fuente de la mejor versión está desconectada, usa la siguiente disponible.
- **Lo visto y la posición son de la peli, no del archivo:** vale para todas sus versiones.
- **Reemplazo de versión** (por ejemplo, se baja la 4K y se borra la 1080): es la misma peli con otra versión. Conserva fecha de agregada, estado y correcciones, y **no** aparece en "recién agregadas". Esto resuelve el pendiente de la sección 3.
- Tocar una tarjeta muestra la **información del archivo** de esa versión: nombre, ruta, tamaño, video y pistas de audio y subtítulos.
- **Prueba obligatoria:** el análisis técnico tiene que dar **lo mismo por SMB que en local**. En NOVA, las versiones por SMB aparecen sin datos de audio.

**Subtítulos en la ficha:**
- Primero los **idiomas preferidos** (por defecto: Español latino, Español, Inglés y sus forzados). El resto, plegado en "+N idiomas más". Los idiomas preferidos se eligen en Ajustes. NOVA lista más de 50 seguidos.

**Imágenes:**
- **Elegir póster y fondo** entre los que ofrece TMDb (por ejemplo, el póster en castellano). La elección queda guardada y sobrevive a renombres y movimientos (huella o ID de TMDb).

**Reparto:**
- Fila de **fotos** con nombre y personaje, navegable con el control (no un bloque de texto que se corta). Al tocar un actor, se ven sus otras pelis y series **que están en el disco**.

**Enlaces:** TMDb, IMDb y **Simkl**. El de Simkl es obligatorio por las reglas de su API.

**Orden de la ficha:** primero lo que se usa (reproducir, versiones, audio y subtítulos preferidos) y después argumento, géneros, director, reparto, imágenes y enlaces.

**Título:** en una línea (se achica si hace falta). Las insignias nunca tapan la fecha.

**Quitar y eliminar** (las dos opciones, como en NOVA):
- **"Quitar de la biblioteca":** el archivo queda en el disco pero desaparece de FlareBelt. Su huella queda en una lista de **excluidos**, así que el próximo escaneo no lo vuelve a agregar. Se puede deshacer desde Ajustes › Excluidos.
- **"Eliminar archivo":** borra el archivo del disco, sea local, USB o por red.
  - **Doble confirmación.** La primera muestra nombre, ruta, tamaño y fuente. La segunda dice "No se puede deshacer".
  - Si la peli tiene varias versiones, se elige **cuál** borrar. Nunca se borran todas de una.
  - **Solo se ofrece si se puede escribir en esa fuente.** Si la carpeta está compartida como solo lectura (por ejemplo, un SMB de solo lectura), el botón aparece apagado con el motivo ("Carpeta de solo lectura") y no se intenta borrar nada. Esto se comprueba al conectar la fuente y otra vez justo antes de borrar.
  - **Lo visto en Simkl no se toca:** el historial queda aunque se borre el archivo.
- **Hecho en la beta 23:** cuadro "Quitar o borrar" al final de la ficha de la peli, del capítulo y de Otros videos, para la versión elegida arriba: "No es peli ni serie" (a Otros videos), "Quitar de la biblioteca" (tabla `excluded`, Ajustes → Excluidos → "Volver a mostrar") y "Eliminar archivo". Eliminar: primero lista dónde está (nombre, tamaño, fuente y ruta) y se elige de cuál borrar; si no se puede, dice por qué ("Carpeta de solo lectura", "La PC no responde"); después "¿Seguro? No se puede deshacer". En la PC se pide permiso de borrar al revisar y otra vez justo antes; en la tele o un USB, Android muestra su propio cartel para confirmar.

## 14. Para el final

- **Subtítulos online** (por ejemplo, la API de OpenSubtitles): **se deja para el final**, después de todo lo demás. Es otra API, con su propia clave y sus límites.
