# FlareBelt: interfaz

Las maquetas muestran **dirección visual**, no son píxel por píxel. Los títulos de películas son inventados, y los pósters y fondos son bloques de color: en la app salen de TMDb. El código fuente de cada maqueta está en [`design/fuente/`](../design/fuente) y los logos en [`design/marca/`](../design/marca).

## Estilo

| Token | Valor | Uso |
|---|---|---|
| Fondo | `#070B14` | Fondo general |
| Superficie | `#0F1626` | Tarjetas y paneles |
| Menú | `#0B111E` | Barra lateral (TV) y barra inferior (teléfono) |
| Línea | `#1C2740` / `#2A3756` | Bordes |
| Texto | `#E8EEF8` | Texto principal |
| Texto secundario | `#8D9AB3` | Fechas, metadatos |
| Acento | `#00B3FF` (azul flare, beta 96) | Foco, progreso, botón principal, "BELT" del logo |
| Acento suave | `#7FDCFF` sobre `#0B1A2B` (azul oscuro de la marca) | Insignias destacadas (4K, DV, HDR) |
| Empezada | `#F5C451` sobre `#2B2410` | Estado "empezada" |

- Tipografías (beta 96, guía de marca de Ber en [`design/marca/guia-marca.webp`](../design/marca/guia-marca.webp)): **Montserrat cursiva** (700/800) para títulos y el logotipo, **Exo** para el resto. Licencia OFL, en `design/marca/OFL-*.txt`.
- Menú lateral de TV (beta 98, Ber): cerrado es una columna de íconos de 76 dp; con el foco se despliega **por encima** del contenido (sin moverlo) con los nombres, el logo y la cuenta de la biblioteca. Beta 99 (Ber): vuelve la **línea curva sutil** de la beta 74, con brillo suave tipo flare (casi invisible en las puntas, más clara en el medio), que se desliza con el borde al abrir y cerrar.
- Fondo de la app (beta 99, Ber): su imagen de nebulosa (`res/drawable-nodpi/fondo_nebulosa.webp`), cubriendo la pantalla; en celular parado se recorta corrida a la derecha.
- Animación de inicio (beta 99, Ber): `res/raw/intro_flarebelt.mp4`, con sonido, solo al abrir la app desde cero; cortada en 1,28 s, antes de la caja negra del video original. Cualquier botón o toque la saltea; se apaga o se silencia en Ajustes. **Beta 104 (Ber):** video nuevo (`design/intro/`), con la caja negra borrada cuadro a cuadro (se ve la animación entera) y cortado en 1,78 s, antes de que el video se vaya a negro: el fundido es **a la app** (la capa se desvanece y aparece Inicio). **Beta 105 (Ber):** en el teléfono parado el video no queda como franja sobre negro: detrás va azul noche `#000814` que llega a negro en degradado arriba y abajo y aparece de a poco (0,9 s) junto con el video, y los bordes de arriba y abajo del video se funden con ese fondo (18 % de su alto). En la tele queda igual. Maqueta: `design/mockups/telefono-intro-fundida.png`.
- Foco del control remoto: **contorno de 3 px `#00B3FF`** separado del elemento, más una leve ampliación (1.04) en tarjetas.
- Logo: el diafragma de [`design/marca/`](../design/marca), con el **destello entero, sin cortarse en el círculo** (`diafragma-destello.png`; Ber). Ícono del lanzador y Acerca de (beta 99, Ber): **solo el diafragma con el destello entero, sin texto** (`diafragma-destello.png`), sobre azul oscuro. El de la beta 96, con FLAREBELT abajo, no le gustó. **Beta 102 (Ber):** diafragma nuevo en todos lados: paletas metálicas azuladas de su ícono (`icono-app-ber-2026-12-09.png`) con el **destello largo** (dibujado, azul #00B3FF con centro blanco). En el ícono el diafragma ocupa casi todo el círculo, sin borde ni cuadro (la forma la pone cada celu), sobre un degradado azul noche. Mismo diafragma en el menú de TV, el encabezado del teléfono, Acerca de, los widgets y el banner de TV. Banner de TV de 320×180: diafragma a la izquierda, FLARE**BELT** en Montserrat cursiva y «MOVIES · SERIES · EPISODES».

## TV · Inicio

![TV Inicio](../design/mockups/tv-inicio.png)

- Menú lateral: Inicio, Pelis, Series, Empezadas, Próximamente, Buscar, **Index**, Ajustes.
- **Index** (beta 28, pedido de Ber): todo lo del índice aparte, en este orden: Simkl (beta 34), Fuentes de video, Indexación, Identificación con TMDb, Análisis técnico, Excluidos (en Fuentes de video, cada carpeta tiene **Explorar** al lado de Quitar, ver abajo), **Por confirmar** (beta 37: los «¿Es esta?» de TMDb, con Sí / No / Ver en cada fila) y **Otros videos** (beta 29: tarjeta con «Ver (N)» que abre la lista como nivel 2; Volver sube a Index). **Ajustes** queda con lo general: actualizaciones, tamaño, reproductor y Acerca de.
- **Código de Simkl** (beta 136, Ber): en Index › Simkl y en la bienvenida, debajo del código, «Abrir en Simkl» (abre el link con el código ya puesto) y «Compartir» si hay navegador; en la tele (o sin navegador), un QR del link para escanear con el celu. Se van junto con el código y el foco cae en «Cancelar».
- Arriba a la derecha, el estado de cada fuente (conectada o desconectada) y de Simkl.
- Fila **"Seguir viendo"**: empezadas, con barra de progreso y tiempo restante.
- Fila **"Recién agregadas"**: con insignias técnicas y un tilde azul en las vistas.
- **Beta 15:** además, filas "Estrenos más nuevos", "Series con capítulos nuevos", "Mejor puntuadas" y "En 4K". "Seguir viendo" llega con la reproducción.

## TV · Ficha de película

![TV Ficha de película](../design/mockups/tv-ficha-pelicula.png)

- Fondo de TMDb a la derecha, que se funde con el fondo de la app. (Hecho en la beta 15, también en la ficha de serie.)
- Fecha de estreno completa, duración, géneros y puntaje.
- Insignias técnicas completas (Dolby Vision con perfil, HDR10, códec y bits, audio, idiomas, subtítulos).
- Botones: **Retomar desde hh:mm:ss** (principal), Desde el principio, Marcar vista.
- Abajo, tres paneles: **Audio** (pistas), **Subtítulos** (internos y externos), **Archivo** (nombre, tamaño, fuente y fecha de agregado).

## TV · Serie y episodios

![TV Serie y episodios](../design/mockups/tv-serie-episodios.png)

- Izquierda: fondo, título, fechas (estreno, último emitido, próximo), insignias, interruptor **"Próximamente"** y progreso ("17 de 25 vistos", o la insignia **"Al día"**), con aviso de los capítulos que faltan en el disco.
- Derecha: pestañas de temporada, filtro y orden, y lista de capítulos **que están en el disco** con su estado (Vista, Empezada %, Sin ver).
- Sección **PRÓXIMAMENTE** (solo con el interruptor "Próximamente" prendido): capítulos no estrenados, apagados, con borde punteado, nombre si lo hay y fecha o "Fecha a confirmar".
- Falta dibujar: el menú de **marcar en bloque** ("Al día", "Temporada vista", "Hasta acá").

## Teléfono · Películas

![Teléfono Películas](../design/mockups/telefono-peliculas.png)

- Filtros en chips (Todas, No vistas, Empezadas) y selector de orden.
- Grilla de 3 columnas con insignia, barra de progreso en las empezadas y fecha de estreno.
- **Sagas** (beta 35; desde la beta 36 es un ítem del menú lateral, debajo de Series, limpio: sin filtros ni orden, no le afectan vistas/4K): una carátula por colección de TMDb con 2 pelis o más en el disco («3 de 4 en el disco»); al abrirla, sus pelis en orden de estreno (nivel 2). Fila «Sagas» en Inicio. Desde la beta 45, primero van **Universo Marvel** (palabra clave de TMDb 180547, MCU) y **Universo DC** (229266 DCEU + 312528 DCU), con las pelis del disco en orden de estreno; la lista de cada universo se renueva cada 7 días.
- Barra inferior: Inicio, Pelis, Series, Index, Ajustes.

## Navegación con el control

Regla acordada con Ber (2026-12-05). Vale para todas las pantallas, también las que vengan.

**Niveles.** Nivel 0 = menú lateral. Nivel 1 = la pantalla principal de cada sección (por ejemplo Series). Nivel 2 y siguientes = lo que se abre desde ahí (por ejemplo serie → temporada → capítulo con su info y reproducción).

- **Flechas (↑ ↓ → ←):** se mueven **de a un elemento por vez**, al más cercano en esa dirección, sin saltear nada. Si la lista es larga, la pantalla se desplaza sola. En un borde sin nada más, el foco se queda donde está.
- **← es la única excepción:** cuando ya no queda nada a la izquierda, salta al menú lateral, al ítem de la **sección actual** (nunca cambia de sección sin querer). Funciona desde cualquier nivel.
- **Volver:** sube **un nivel por vez** (capítulo → temporada → serie → Series → menú). Al subir, el foco cae en lo que se había elegido (si volvés de "Temporada 3", quedás sobre "Temporada 3"). Con un cartel abierto, Volver solo cierra el cartel. Desde el menú lateral, sale de la app.
- **→ desde el menú:** vuelve exactamente adonde estabas (mismo nivel y mismo elemento), no al principio.
- **Un botón con foco nunca se desactiva.** Si está ocupado (buscando, escaneando, conectando), lo dice en su texto y no hace nada si se lo vuelve a apretar. La respuesta aparece ahí mismo. (Un botón desactivado pierde el foco y la tele lo manda a cualquier lado.)
- **El menú solo cambia de sección cuando el usuario se mueve dentro del menú**, nunca porque la app mandó el foco ahí.
- **Tamaño:** en la tele, "Normal" es un 25 % más chico que el tamaño estándar de Android; en Ajustes se elige Chico / Normal / Grande. El menú lateral tiene que entrar entero (si no entra, se desplaza).

## Niveles y corrección (beta 13)

- Nivel 2: ficha a pantalla completa (peli, serie u otro video), dibujada en lugar de la lista; la lista conserva su posición. Volver sube un nivel y el foco vuelve a la carátula abierta (`Nav.mark` / `Nav.returnFocus`, pedido solo después de dibujar).
- Nivel 3: "Buscar en TMDb" (título y año editables, Peli/Serie, resultados con póster). Peli con varias versiones: "¿Todas o solo una?". "No es peli ni serie" → Otros videos.
- **Explorar** (beta 38): nivel `ExploreL(fuente, carpeta)`; carpetas primero y después archivos, Atrás sube. Indexado → portada chiquita + qué es («Loki T1E3») y abre la ficha. Video sin indexar → se lee su huella, entra como Otro video y se abre Buscar en TMDb encima de su ficha. Quitado → tachado con ✗ roja; al tocarlo «¿Querés sacarlo de Excluidos?». Lo que no es video, en gris. Fuente que no responde → lo que sabe el índice, sin borrar nada.
- **Volver a escanear esta carpeta** (beta 57): en el encabezado de Explorar. Escanea solo esa carpeta y lo de adentro (nuevos, movidos por huella, faltantes solo de esa carpeta; si no responde, nada). No toca el escaneo pausado de la fuente. Mismo botón mientras escanea («Escaneando…» + detalle); al terminar, el resumen y la lista al día.
- **Escanear** por carpeta (beta 59): en Index › Fuentes de video, cada carpeta tiene Explorar · Escanear · Quitar. Escanea solo esa fuente (escaneo normal, nunca limpia). Mismo botón mientras escanea («Escaneando…») y el avance debajo del estado.
- **Otros videos** (beta 59): arriba, «Volver a buscar los no reconocidos» con la fecha de la última búsqueda; el foco arranca ahí y vuelve ahí si las filas se van. La app vuelve a buscar sola lo no reconocido una vez por semana y al estrenar reglas de reconocimiento nuevas (nunca lo corregido a mano).
- **Quitar serie** (beta 60): en la ficha de la serie, recuadro «Quitar serie» al final. Sí / No con el foco en No; saca todos sus archivos (no toca disco ni Simkl; un capítulo nuevo entra solo). Vuelve a Series y la quita un instante después, así el foco pasa a la carátula de al lado. En Excluidos, un renglón por serie («Serie «X» · N archivos») con un solo «Volver a mostrar».
- **Buscar** (beta 61): renglón «Buscar (OK para escribir)» que abre el teclado (como en Fuentes); resultados del disco: carátulas de pelis y series, capítulos (imagen, serie, T/E y nombre) y otros videos. Sin tildes ni mayúsculas; «spiderman» = «Spider-Man». El foco arranca en el renglón y vuelve ahí si los resultados cambian.
- **Buscar con forma de buscador y abecedario** (beta 63): barra redonda con lupa, «Buscar pelis, series, capítulos…» y micrófono (OK abre el teclado). Debajo, botonera «Todo, 0-9, A…N, Ñ, O…Z»: elegir una letra borra lo escrito y muestra las pelis y series que empiezan con esa letra, sin contar «El, La, Los, The, A…» («El Padrino» va en la P); escribir suelta la letra. Mismos botones siempre (cambia el color): el foco no se va.
- **Ficha completa** (beta 61): después del análisis técnico, **Reparto** (fila de fotos con nombre y personaje; OK abre la persona con sus pelis y series del disco, foco en «Volver» mientras carga) e **Imágenes** («Elegir póster» / «Elegir fondo»: grilla de TMDb, el elegido con ✓, «Volver al de TMDb» con el foco). Subtítulos: primero los idiomas preferidos (Ajustes › Subtítulos), el resto plegado en «+N idiomas más» (mismo botón, cambia el texto).
- **Backup** (beta 61, Ajustes): «Hacer backup ahora», «Restaurar un backup» (lista de la tele y de la carpeta «FlareBelt backup» de cada fuente de la PC; Sí / No con el foco en No; la app se reinicia sola) y la PC de la copia automática diaria. Con la primera carpeta de una tele reseteada, si tiene backups, se ofrece restaurar.
- **Teléfono** (beta 61): barra de abajo con Inicio, Pelis, Series, Buscar y «Más» (Sagas, Empezadas, Próximamente, Index y Ajustes en tarjetas grandes). Atrás cierra la ficha, después «Más» y después vuelve a Inicio.
- **Teléfono** (beta 100, diseño C de Ber): encabezado fijo con el logo estilo banner (beta 101: diafragma con destello + FLAREBELT + «MOVIES · SERIES · EPISODES»; todo junto es Inicio), la lupa (Buscar) a la derecha y los botones Pelis · Series · Empezadas · Próximamente (letra 12,5 sp; en la beta 100 estaban al 75 % y quedaron muy chicos en el celu). Abajo: Inicio · Sagas · Index · Ajustes. El encabezado se funde con un degradado azul noche, sin cortes de caja. Beta 103 (Ber): el encabezado es **opaco** (`#020612`) hasta los botones y se funde en los últimos 22 dp, para que no se empaste lo que pasa por abajo; entre los botones y lo primero de cada sección hay **20 dp** de aire. La nebulosa del fondo va con un velo `#020612` al 75 %, solo en teléfono. Reemplaza la barra con «Más» de la beta 61.
- **Carpeta → serie** (beta 48): adentro de una carpeta de Explorar, **«Es una serie»** (arriba, en el encabezado) → Buscar en TMDb solo series → vista previa `FolderL`: cuántos capítulos y temporadas salen, carpetas sin número («Es la temporada…» / «Ignorar»), archivos sin número (quedan como están) y **Aplicar**. La regla se guarda (preferencias «carpetas») y manda sobre el nombre de los archivos también en los escaneos futuros. Temporada: de la subcarpeta (Temporada 5, Season 05, S05, T5, 5, Especiales = 0) o del archivo; capítulo: S05E03, 5x03, E03, 503, «03 - Título». En la ficha de la serie, «Carpeta asignada» con **Quitar asignación**. Foco: al volver, a «Es una serie» / «Revisar asignación»; en la vista previa, a Aplicar.
- **¿Es esta?** (beta 37): si TMDb no reconoce un video con el nombre exacto ("Piter Acending"), busca con tolerancia (nombre entero, sin la primera o la última palabra, cada palabra larga sola; gana la más parecida por ortografía, mínimo 0.7) y la ficha del Otro video pregunta «¿Es **Jupiter Ascending** (2015)?» con la carátula: Sí → Pelis/Series; No → no se pregunta más por ese archivo; Buscar otra → nivel 3. Nunca se asigna sola.
- Corrección manual por huella (`matches.manual`): ningún escaneo la pisa; "Volver a lo automático" la borra.

## Navegación (beta 17)

- **Serie → temporada → capítulo** (beta 49, pedido de Ber): nivel 2 la serie (cabecera, botones y **tarjetas de temporada** con póster de TMDb, «N caps · M vistos», barra de lo visto y ✓ si está vista), nivel 3 la temporada (`SeasonL`: nombre, año y resumen de TMDb; Reproducir/Retomar el siguiente de esa temporada, Marcar temporada vista/no vista, Orden y un renglón por capítulo), nivel 4 el capítulo (Reproducir/Retomar, Desde el principio, Marcar visto, versiones y Corregir temporada y capítulo). **Series de una sola temporada:** sin nivel de temporada, los capítulos van directo en la serie. Foco: al volver de una temporada, su tarjeta; de un capítulo, ese capítulo. Cada renglón de capítulo lleva su imagen de TMDb (16:9, apagada si está visto); sin imagen, el póster de la temporada o de la serie (beta 50). En la pantalla del capítulo, el póster es el de la temporada.
- **Volver** sube un nivel y deja el foco en lo que se había elegido, en cualquier nivel (carátula, capítulo).
- **Tocar una sección del menú** lleva siempre a su nivel 1, aunque sea la misma sección en la que estabas.
- **Al volver del reproductor** el foco queda en el botón de reproducir de la ficha.
- **Los botones que cambian de estado** (Reproducir → Retomar, órdenes, filtros, opciones) son siempre el mismo botón y solo cambian texto o color: si se reemplazaran por otro, el foco se escaparía al menú.
- **Qué versión se reproduce:** el botón lo dice ("Reproducir 4K"), en la lista se marca "▶ La que usa Reproducir" y el reproductor recibe el título con la calidad. Lo visto y la posición son de la peli o el capítulo: valen para todas sus versiones.

## Ficha: versión y datos técnicos (beta 19)

- En el encabezado, al lado de la carátula, un botón por versión ("4K DV", "1080p", "720p"; si dos dicen lo mismo, con el tamaño). **Siempre hay una elegida**: la única o la mejor. "Reproducir" usa la elegida.
- Abajo, todo el espacio es para los datos de esa versión: cuadro **Video** (resolución, HDR/DV, códec, cuadros, duración), tabla **Audio** (idioma, códec, canales, Atmos/por defecto, nombre), cuadro **Subtítulos** aparte: solo el idioma (con "forzados" o "por defecto" si corresponde), en 3 columnas llenadas de arriba abajo (beta 22) y cuadro **Archivo** (nombre, tamaño, fuente, dónde está).
- "Preguntar cada vez" abre la lista propia de reproductores instalados ("¿Con cuál lo abro?", Just primero). En Ajustes se puede fijar cualquiera de ellos.

## Fuentes conectadas (beta 20)

- Una fuente queda **conectada apenas se abre**, no al terminar el primer escaneo: pausarla ya no deja lo indexado como "desconectada".
- Al darle **Reproducir** a algo de una fuente "desconectada", primero se la prueba en el momento: si responde, se marca conectada y reproduce.

## Foco (beta 21)

- **Red de seguridad:** si lo que tiene el foco desaparece (una fila que se rearma porque entró una peli nueva, un botón de Indexación que se va al terminar, un video que pasa de "Otros" a Pelis) y el usuario no fue al menú, el foco vuelve a la misma cosa aunque se haya movido de lugar, o si ya no está a una vecina (`ui/FocusKeep.kt`, `Modifier.keep`).
- Carátulas, capítulos y videos van identificados por su peli, capítulo o huella (no por posición): si se corren, el foco los sigue.
- Botones que cambian de aspecto siguen siendo el mismo botón (`Pill` cambia solo color y borde). Los renglones que se reemplazan solos (como "Todavía sin analizar") no toman foco.
- **Beta 46:** si Android tira el foco al menú lateral sin que el usuario haya ido (← o Volver), se devuelve al contenido (`userToMenu`, `contentLostAt` en `MainActivity`). Pasaba en «Por confirmar» al responder.
- **Regla (pedido de Ber, beta 46):** toda pantalla o botón nuevo se revisa antes de publicar: al abrir, ¿dónde cae el foco?; al volver de un nivel de abajo, ¿vuelve a lo elegido?; si lo enfocado desaparece (responder, quitar, terminar de cargar), ¿va a una vecina y nunca al menú? Una lista larga (LazyColumn) arranca en la fila elegida al volver (si no, la fila no existe y el foco se escapa).

## Series: fecha del último capítulo (beta 21)

- Se trae de TMDb el detalle de cada temporada del disco: nombre, estreno, imagen y argumento de cada capítulo.
- **Orden "Estreno" en Series:** por el estreno del capítulo más nuevo que hay en el disco (una serie de 2024 con un capítulo de ayer va arriba). Sin fechas, la de la serie.
- Carátula de la serie: "Último: T2 E5 · 12/03/2025". Lista de capítulos con nombre y estreno; la ficha del capítulo con su nombre, argumento e imagen de fondo.
- "Series con capítulos nuevos" de Inicio sigue siendo lo último que llegó al disco.

## Series: marcar en bloque y orden de capítulos (beta 26)
- Ficha de la serie: botón **"Al día"** (marca todo lo emitido hasta hoy, con pregunta; después el mismo botón dice **"Deshacer «Al día»"**). El renglón de datos dice "Al día" en lugar de "N vistos" cuando no falta nada.
- Al lado de cada "Temporada N": **"Marcar temporada vista"** / **"Marcar temporada no vista"**.
- Arriba de la lista, **"Orden: del primero"** / **"Orden: del más nuevo"** (temporadas y capítulos al revés). Se recuerda y vale para todas las series.
- Ficha del capítulo: al tocar "Marcar visto", si hay anteriores sin ver pregunta "¿Marcar también los N anteriores como vistos?" (**Sí, todos** / **Solo este**). Al desmarcar, lo mismo con los siguientes vistos. Al terminar un capítulo en el reproductor no pregunta nada.
- Cuentan los capítulos del disco y los ya emitidos según TMDb aunque no estén. Los especiales solo si están en el disco y van aparte.
- Los botones de la cabecera bajan a otro renglón si no entran.

## Indexación (beta 12)

- Index → **Indexación** (beta 31): «Revisar el disco»: Al abrir la app (como mucho cada 10 min) / Cada 1 hora / Cada 6 horas (por defecto) / Una vez por día / Solo a mano, y aparte «Al enchufar un USB». Con 1 h, 6 h o 1 día también revisa con la app cerrada.
- Ajustes → **Simkl** (beta 31): «Traer cambios de Simkl»: Al entrar y cada 10 min (por defecto) / Cada 30 min / Cada hora / Solo a mano. Lo marcado en FlareBelt se sube siempre al toque.
- Cada fuente con su avance y **Pausar / Seguir / Cancelar**; arriba "Pausar todo" / "Seguir todo".
- Una pausa queda pausada hasta "Seguir". Al abrir con una pausada aparece el cartel **"Hay una indexación pausada" → Seguir / Más tarde**. Si se cortó sin pausar, sigue sola.

## Pantallas sin maqueta todavía

Ajustes (fuentes, Simkl, reproductor, umbral, carpeta de datos, backup, actualizaciones, Acerca de), Próximamente, Buscar, corrección manual de coincidencias, diálogo de "Reindexar y limpiar" y login de Simkl con código.

## ☕ Invitame un cafecito (beta 106)

Tarjeta en Ajustes, abajo de Acerca de, y en ningún otro lado: nada de carteles ni recordatorios (REGLAS.md, regla 6).
Texto: «FlareBelt es gratis y sin publicidad. Si te sirve, podés invitarme un café.» Dos opciones: **Cafecito**
(Argentina, Mercado Pago, `https://cafecito.app/bersoage`) y **PayPal** (resto del mundo, `https://paypal.me/bersoage`).
- Teléfono: dos botones que abren el link en el navegador.
- Tele: además, un QR de cada link (`util/Qr.kt`, codificador propio sin dependencias, probado con zxing en
  `tools/jvmtest/QrTest`). Si el aparato no tiene navegador, solo los QR y la tarjeta toma el foco entera.
- Foco: los botones no desaparecen ni cambian; tienen `keep` y Atrás desde el navegador vuelve al mismo botón.
