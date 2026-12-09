# Instrucciones para Claude

Este repo es parte del proyecto **Android recauchutado** de Bernardo Soage (@Sr.BernS · Corrientes, Argentina),
junto con GestuBernS, Q'App (QarentenApp), JustAnotherPlayer y FlareBelt.

## Antes de hacer cualquier cosa
1. Leé el repo **`bersoage/android-recauchutado`** (privado), empezando por `LEER-PRIMERO.md`, y seguí `REGLAS.md`.
   Si no está conectado a la sesión, pedile al usuario que lo agregue.
2. Regla principal: **no hacer nada hasta que el usuario confirme la orden.** Primero se propone, después se hace.

## Al terminar algo
Anotalo en `BITACORA.md` de `bersoage/android-recauchutado` y actualizá la ficha de esta app (`apps/…`) y `pendientes.md`.

---

# FlareBelt: instrucciones específicas

## Qué es

FlareBelt es una biblioteca de videos locales (mkv y mp4) para **Android TV**, que es la prioridad, y para teléfonos. Se sincroniza con **Simkl** y reproduce con un reproductor externo (recomendado: [JustAnotherPlayer](https://github.com/bersoage/JustAnotherPlayer), del mismo autor). Es "la biblioteca de NOVA Video Player sin sus fallas".

## Leer antes de tocar nada, en este orden

1. [`docs/REQUISITOS.md`](docs/REQUISITOS.md): qué tiene que hacer. **Es la fuente de verdad.**
2. [`docs/UI.md`](docs/UI.md): cómo se ve, con las maquetas en `design/mockups/`.
3. [`docs/ARQUITECTURA.md`](docs/ARQUITECTURA.md): stack y diseño técnico **propuestos** (se confirman con Ber).
4. [`docs/NOVA-REFERENCIA.md`](docs/NOVA-REFERENCIA.md): qué hace NOVA y qué fallas suyas no hay que repetir.
5. [`docs/PENDIENTES.md`](docs/PENDIENTES.md): decisiones abiertas. **Preguntar antes de implementar lo afectado.**

## Sesión propia y traspaso
Desde el 2026-12-06 FlareBelt tiene su propia sesión. En el hub, leé `apps/flarebelt.md` (sección "Cómo trabaja una sesión de FlareBelt") y `apps/flarebelt-charla.md` (todo lo que dijo Ber, textual).
Tests JVM de la lógica pura: [`tools/jvmtest/`](tools/jvmtest/README.md).

## Cómo trabajar con Ber (el dueño)

- Escribile en **español rioplatense**, informal y corto.
- **No programes ni cambies diseño hasta que diga "hacelo".** Aprobar una idea ("genial", "perfecto") no es orden de programar. Si dudás, preguntá.
- Pidió avanzar con el **mínimo riesgo**: cambios chicos, uno por vez, que compilen.
- Cada beta lleva su número (**beta N**) en `versionName` y en el nombre del APK.
- Las betas se entregan como **GitHub Releases** de `bersoage/FlareBelt`, y a Ber se le pasa el **link de descarga** (no el APK adjunto), en un bloque de código para que lo copie fácil.
- Firma en Ajustes › Acerca de: **«@Sr.BernS - Bernardo Soage - Corrientes Argentina»**.
- Todas las versiones firmadas con **la misma clave**. El keystore y las contraseñas nunca van al repo.

## Reglas técnicas que no se negocian

- **Nunca borrar del índice una fuente que no responde.** "No está" ≠ "no lo puedo ver" (REQUISITOS §2).
- **Huella de archivo** para renombrar o mover sin duplicar (REQUISITOS §3).
- **Primero se guarda local, después se sincroniza.** Los cambios sin conexión van a una cola.
- **Secretos fuera del repo y fuera del APK:** clave de TMDb en `local.properties` (en `.gitignore`), y el `client_secret` de Simkl nunca en el APK. Usar un flujo que no lo necesite.
- Respetar los límites y la atribución de la API de Simkl.
- **Foco del control remoto (pedido de Ber):** en toda pantalla o botón nuevo, antes de publicar, revisar y arreglar el foco: al abrir, al volver con Atrás y cuando lo enfocado desaparece. Nunca tiene que irse al menú lateral solo. Ver `docs/UI.md`, sección "Foco".
- La biblioteca muestra **solo lo que está en el disco**, salvo "Próximamente" de las series que lo tengan prendido.

## Orden sugerido de trabajo (proponérselo a Ber)

1. Esqueleto del proyecto (Kotlin, Compose para TV), firma, número de beta y actualizador desde GitHub Releases. Así cada beta siguiente ya se instala sola.
2. Fuentes (local, USB, SMB) y escaneo, con huella y reglas de limpieza.
3. Identificación con TMDb y corrección manual.
4. Pantallas de TV: Inicio, Pelis, Series, fichas, orden y filtros.
5. Reproducción con resultado (JustAnotherPlayer) y umbral de visto.
6. Simkl: login con código, sincronización bidireccional y scrobble.
7. Análisis técnico (HDR, DV, audio, subtítulos) e insignias.
8. Series: marcar en bloque ("Al día", "Temporada vista", "Hasta acá") y "Próximamente".
9. Backup y restauración (local y en red) y carpeta de datos accesible.
10. Interfaz para teléfono.

## Diseño

- Maquetas: `design/mockups/*.png`. Fuente editable: `design/fuente/*.dc.html` (formato del canvas de diseño de Claude; sirve de referencia de colores, tamaños y textos).
- Marca: `design/marca/` (guía de Ber: `guia-marca.webp`). Montserrat cursiva + Exo, azul `#00B3FF`. El destello del diafragma nunca se corta en el círculo. Ícono del lanzador y Acerca de: solo el diafragma con el destello entero, sin texto (`diafragma-destello.png`). Banner de TV de 320×180.
