<p align="center"><img src="design/portada/portada.png" alt="FlareBelt: tu biblioteca de películas y series para Android TV y teléfonos"></p>

<p align="center"><a href="README.md">English</a> · <b>Español</b></p>

<p align="center"><video src="design/promo/flarebelt-promo-es.mp4" controls muted width="100%"></video></p>
<p align="center">▶ <a href="design/promo/flarebelt-promo-es.mp4">Mirá el video de 53 segundos</a> (con sonido)</p>


# FlareBelt

**Tu biblioteca de películas y series locales para Android TV y teléfonos, sincronizada con [Simkl](https://simkl.com).** Indexa lo que tienes en la TV, en un pendrive o disco USB y en la PC por red (SMB), lo reconoce con TMDb y lo muestra con fondos, pósters y fichas completas. Es *la biblioteca de NOVA Video Player sin sus fallas*.

Reproductor recomendado: **[JustAnotherPlayer](https://github.com/bersoage/JustAnotherPlayer)**, del mismo autor. FlareBelt lo instala, le pasa el video y sabe hasta dónde viste. Si el video no trae subtítulos en tu idioma, Just traduce los que vienen dentro. También se puede elegir otro reproductor.

> Estado: **beta**, en desarrollo y en uso todos los días. Las betas se publican en [Releases](https://github.com/bersoage/FlareBelt/releases) y la app avisa sola cuando hay una nueva.

## 🌍 En 13 idiomas

English, Español, Português (Brasil), 简体中文, 日本語, 한국어, Deutsch, Français, Italiano, Русский, Türkçe, Bahasa Indonesia e हिन्दी. Sigue el idioma del aparato, o elige uno en **Ajustes › Idioma**: busca el ícono de traducción (dos globos, 文 y A), así lo encuentras aunque los menús estén en un idioma que no entiendes. ¿Encontraste una traducción mala? [Abre un issue](https://github.com/bersoage/FlareBelt/issues) con la frase original y cómo debería decir.

## 🌐 Subtítulos en tu idioma, siempre

Ningún video se queda sin subtítulos en tu idioma:

1. **Si el video los trae**, se eligen solos.
2. **Si no los trae**, FlareBelt los busca en OpenSubtitles y los guarda junto al video.
3. **Y si tampoco hay**, JustAnotherPlayer **traduce automáticamente** los subtítulos que vienen dentro del archivo mientras miras. Lo hace en el aparato, con Google ML Kit, **sin internet** una vez descargado el idioma, y puede mostrar el original en pequeño debajo.

El filtro «Subtítulos» de Películas y Series te muestra qué videos no los tienen en tu idioma.

## ✨ Qué hace

### 📚 Biblioteca que no se rompe
- **Fuentes:** memoria del aparato, USB, disco o tarjeta SD, y carpetas compartidas de Windows por red (IP o nombre, usuario y contraseña).
- **Huella de archivo:** si renombras o mueves un video, lo reconoce y no lo duplica.
- **Nunca borra lo que no puede ver:** si la PC está apagada o el USB desconectado, la fuente queda «desconectada» y vuelve sola cuando responde.
- **Aviso al conectar** un USB, disco o SD nuevo: «Buscar mis videos» lo indexa entero en un paso.
- **Bienvenida en 3 pasos** la primera vez: tus videos, la PC en red y Simkl.
- **«¿De dónde?»:** cada lugar con su ícono, tamaño, espacio libre y barra de uso.
- **Backup y restauración** del índice, también desde otra carpeta, un USB o la PC.

### 🎬 Reconoce todo
- Identificación con **TMDb**, incluidos los títulos latinos y alternativos («La Teoría del Big Bang»).
- Películas y series separadas, **sagas**, géneros, reparto e imágenes a elección.
- **Corrección manual:** corriges un episodio y se arreglan todos los de esa serie, también los que lleguen después.
- Lo que no reconoce va a «Otros videos» y lo vuelve a intentar solo.

### 🔄 Simkl de verdad
- Inicio de sesión con un código desde un navegador, sin contraseñas en la TV.
- **Sincronización de ida y vuelta**, con cola si no hay conexión: primero se guarda en el aparato y después sube.
- Visto al 90 %, **Empezadas** («Seguir viendo») y **Próximamente**, con los episodios que vienen.
- Marcar en bloque: temporada vista, «hasta aquí», vista o no vista.
- **Rankings personales:** tus puntuaciones de 1 a 10 con estrellas, géneros y filtros. Puntúas desde la ficha y sube a Simkl. Filtro **Mis favoritos** en Películas y Series.

### 🖥️ Hecho para el control remoto
- Menú lateral de íconos que se despliega con el foco, destacado rotativo con fondos a pantalla completa y fichas con insignias técnicas: 4K, HDR10, HDR10+, Dolby Vision, audio y subtítulos.
- El foco nunca se pierde ni se va solo al menú.
- Buscador con abecedario, filtros de calidad, HDR y formato, y **subtítulos en línea** (OpenSubtitles) guardados junto al video.
- Animación de inicio con sonido, que se puede apagar o silenciar.

### 📱 También en el teléfono
- Encabezado con el logo, accesos a Películas, Series, Empezadas y Próximamente, y barra con Inicio, Sagas, Index y Ajustes.
- **Cuatro widgets:** Ver a continuación, Próximos episodios, Películas sin ver y Películas por venir.

## 📸 Capturas reales (Android TV)

| | |
|---|---|
| ![Inicio](design/capturas/fb-01-inicio.png) | ![Películas](design/capturas/fb-02-pelis.png) |
| **Inicio:** seguir viendo, destacados y fuentes | **Películas:** destacado, recientes y géneros |
| ![Ficha de película](design/capturas/fb-03-ficha.png) | ![Ficha de serie](design/capturas/fb-05-serie.png) |
| **Ficha:** versiones, insignias técnicas y tu puntuación | **Serie:** temporadas, reanudar y estrellas |
| ![Filtros](design/capturas/fb-02c-grilla.png) | ![Rankings](design/capturas/fb-06-rankings.png) |
| **Filtros:** calidad, HDR, audio, subtítulos y favoritos | **Rankings personales** por estrellas y géneros |
| ![JustAnotherPlayer](design/capturas/jap-01-reproduciendo.png) | ![Subtítulos](design/capturas/jap-02-subtitulos.png) |
| **JustAnotherPlayer**, abierto desde FlareBelt | **Subtítulos en tu idioma**, traducidos al vuelo si el video no los trae |

## 📥 Instalación

1. Descarga la última beta con este enlace fijo: [`FlareBelt.apk`](https://github.com/bersoage/FlareBelt/releases/latest/download/FlareBelt.apk).
2. Instálala en la TV (con un pendrive o una app como Downloader) o en el teléfono.
3. Sigue la bienvenida: elige dónde están tus videos y, si quieres, conecta Simkl.

## Por qué existe

NOVA Video Player tiene una gran biblioteca, pero se desconecta de Trakt y pierde todo, borra lo indexado si la PC está apagada al abrirlo, rearma la biblioteca si cambia la IP, toma como nuevo un archivo renombrado y no ordena por fecha de estreno exacta. FlareBelt hace lo mismo, sin esas fallas.

## Documentación

| Documento | Contenido |
|---|---|
| [docs/REQUISITOS.md](docs/REQUISITOS.md) | Especificación funcional completa |
| [docs/UI.md](docs/UI.md) | Pantallas, maquetas y estilo |
| [docs/ARQUITECTURA.md](docs/ARQUITECTURA.md) | Stack y diseño técnico |
| [docs/NOVA-REFERENCIA.md](docs/NOVA-REFERENCIA.md) | Qué hace NOVA y qué fallas evitar |
| [docs/PENDIENTES.md](docs/PENDIENTES.md) | Decisiones abiertas |
| [CLAUDE.md](CLAUDE.md) | Instrucciones para programar el proyecto con Claude Code |

## Ayuda a que FlareBelt siga creciendo

FlareBelt es gratuito y libre de publicidad. Tu apoyo nos ayuda a mantener el proyecto, incorporar mejoras y desarrollar nuevas funcionalidades.

<p>
  <a href="https://paypal.me/bersoage"><img src="docs/apoyo/paypal.svg" height="44" alt="PayPal"></a>&nbsp;
  <a href="https://cafecito.app/bersoage"><img src="docs/apoyo/cafecito.svg" height="44" alt="Cafecito"></a>
</p>

**PayPal:** desde cualquier país, con tarjeta o cuenta PayPal · **Cafecito:** desde Argentina, con Mercado Pago

## 📄 Licencia

FlareBelt es software libre bajo la **[GNU GPL v3](LICENSE)**: usala, estudiala, cambiala y compartila, siempre que tus cambios también queden libres.

---

Hecho por **@Sr.BernS - Bernardo Soage - Corrientes Argentina**
