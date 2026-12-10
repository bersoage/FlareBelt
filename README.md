# FlareBelt

*Your cinematic universe: movies · series · episodes*

Biblioteca de videos locales para **Android TV y teléfonos**, sincronizada con **Simkl**. Reproductor recomendado: **[JustAnotherPlayer](https://github.com/bersoage/JustAnotherPlayer)** (si el video no trae subtítulos en tu idioma, traduce los que vienen adentro del archivo), aunque se puede elegir otro.

> Estado: **requisitos y diseño**. Todavía no hay código.

![TV Inicio](design/mockups/tv-inicio.png)

## Por qué

NOVA Video Player tiene una gran biblioteca, pero con estas fallas:

- se desconecta de Trakt y pierde todo
- si la PC está apagada al abrirlo, borra lo indexado
- si cambia la IP, arma la biblioteca de nuevo
- si renombrás o movés un archivo, lo toma como nuevo
- no ordena las pelis por fecha de estreno exacta

FlareBelt hace lo mismo que NOVA, sin esas fallas y con mejoras:

- huella de archivo
- todo guardado primero en el dispositivo
- sincronización bidireccional con Simkl
- umbral de visto del 90%
- agenda de próximos capítulos
- backup
- actualizaciones desde GitHub

## Documentación

| Documento | Contenido |
|---|---|
| [docs/REQUISITOS.md](docs/REQUISITOS.md) | Especificación funcional completa |
| [docs/UI.md](docs/UI.md) | Pantallas, maquetas y estilo |
| [docs/ARQUITECTURA.md](docs/ARQUITECTURA.md) | Stack y diseño técnico propuestos |
| [docs/NOVA-REFERENCIA.md](docs/NOVA-REFERENCIA.md) | Qué hace NOVA y qué fallas evitar |
| [docs/PENDIENTES.md](docs/PENDIENTES.md) | Decisiones abiertas |
| [CLAUDE.md](CLAUDE.md) | Instrucciones para programar el proyecto con Claude Code |

| | |
|---|---|
| ![Ficha de película](design/mockups/tv-ficha-pelicula.png) | ![Serie y episodios](design/mockups/tv-serie-episodios.png) |

## Ayuda a que FlareBelt siga creciendo

FlareBelt es gratuito y libre de publicidad. Tu apoyo nos ayuda a mantener el proyecto, incorporar mejoras y desarrollar nuevas funcionalidades.

<p>
  <a href="https://paypal.me/bersoage"><img src="docs/apoyo/paypal.svg" height="44" alt="PayPal"></a>&nbsp;
  <a href="https://cafecito.app/bersoage"><img src="docs/apoyo/cafecito.svg" height="44" alt="Cafecito"></a>
</p>

**PayPal:** desde cualquier país, con tarjeta o cuenta PayPal · **Cafecito:** desde Argentina, con Mercado Pago

---

Hecho por **@Sr.BernS - Bernardo Soage - Corrientes Argentina**
