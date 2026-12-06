# Referencia: NOVA Video Player

FlareBelt replica la parte de **biblioteca** de NOVA (Apache-2.0), no su reproductor. Repos de NOVA: `nova-video-player/aos-AVP` (manifiesto), `aos-MediaLib` (biblioteca, escaneo y scraping) y `aos-Video` (interfaz).

> No se copia código de NOVA sin revisar la licencia. Si se reutiliza algo, hay que respetar el aviso de Apache-2.0.

## Qué analiza NOVA de cada archivo

Sale de `IMediaPlayer.METADATA_KEY_*` y de las columnas `Archos_*` en `aos-MediaLib`:

- **Video:** códec (`VIDEO_TRACK_FORMAT`, FourCC), perfil, nivel, ancho y alto, aspecto, fps, bitrate, formato de píxel, curva de color (`VIDEO_TRACK_COLOR_TRC`, que indica HDR10/PQ o HLG), Dolby Vision (`VIDEO_TRACK_DOVI_COLOR_UNSUPPORTED`) y 3D (`Archos_videoStereo`).
- **Audio, por pista:** formato, canales, idioma, nombre, bitrate, frecuencia, disposición (por defecto), cantidad de pistas y "mejor pista" (`Archos_bestAudiotrack`).
- **Subtítulos:** formato, idioma, nombre y tipo (forzado). `subtitle_count_ext` cuenta los externos.
- En el nombre del archivo detecta y descarta para buscar palabras como `hdr10+`, `atmos`, `dts-x` o `truehd` (ver `ParseUtils.java`).

## Órdenes de NOVA

Sacados de `aos-Video/res/values/strings.xml` y de los `*SortOrderEntries` / `*GridFragment`.

**Pelis (grilla de TV):** nombre, fecha de agregado, año, duración y puntaje. **No ordena por fecha de estreno exacta:** "por año" deja desordenadas las de un mismo año. La opción `sort_by_release_date_desc` existe, pero solo en la vista "por año".

**Series (grilla de TV):** nombre, fecha de agregado, fecha de reproducción, fecha de estreno (`s_premiered DESC`), fecha de emisión (`max(e_aired) DESC`) y puntaje. Según el usuario, estas dos **no funcionan bien**:
- "Fecha de estreno" ordena por el primer capítulo de la serie: una serie vieja que sigue saliendo queda abajo.
- "Fecha de emisión" usa el capítulo más nuevo **que está en el disco**, no el último emitido.
- Casi todo existe solo en dirección descendente.

## Fallas de NOVA que FlareBelt tiene que evitar

1. **Se desconecta de Trakt y pierde todo.** No guarda el estado localmente y, cuando falla la renovación del token, se desloguea sin avisar.
2. **Cambia la IP del servidor SMB → biblioteca nueva.** Identifica los archivos por su ruta completa (`smb://IP/...`).
3. **PC apagada al abrir → borra todo lo indexado.** No distingue "no está" de "no lo puedo ver".
4. **Renombrar o mover un archivo → aparece como nuevo** en "recién agregados".
5. **No ordena pelis por fecha de estreno exacta.**
6. Datos en carpetas protegidas de Android, **sin backup**.

## Código adaptado

- `scan/NameParser.kt` adapta el reconocimiento de nombres de NOVA (aos-MediaLib: `ParseUtils`, `ShowUtils`, `MovieDefaultMatcher`, `TvShowPathMatcher`), Copyright 2017 Archos SA, licencia Apache 2.0. El aviso de copyright está en el encabezado del archivo y el crédito en Ajustes → Acerca de (beta 11).
- Agregados propios: "Temporada N" y "T1" como carpeta de temporada, nombres de cámara y WhatsApp como videos personales, y basura de nombres en castellano (latino, castellano, subtitulado).

