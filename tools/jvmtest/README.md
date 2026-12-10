# Tests JVM de FlareBelt

La lógica que no depende de Android (escaneo, huella, NameParser, TMDb match, orden, análisis técnico MKV/MP4,
servidor HTTP, Simkl, marcar en bloque) se prueba acá, sin emulador. Toma los `.kt` directo de `app/src/...`.

```bash
cd tools/jvmtest && gradle test -q
```
Resultado: `build/test-results/test/*.xml` (42 tests al 2026-12-06, beta 26). Necesita Gradle y JDK 17+; la primera vez baja las dependencias.

- Cada archivo nuevo de `scan/`, `data/`, `play/` o `simkl/` que sea puro (sin Android) se agrega a los `include` de `build.gradle.kts`.
- `src/test/resources/`: videos chiquitos hechos con ffmpeg (y uno con Dolby Vision armado a mano) para `TechTest`.
- No lo compila el CI; es para la sesión de Claude antes de publicar.
- **Textos (beta 124):** `scan/` usa `R`, `t()`, `tp()` y `Lang`. Acá los da `src/main/kotlin/app/flarebelt/I18nStub.kt`, generado desde
  `values-es/strings.xml` (los tests ven los textos en español neutro). Si cambian los textos: `python3 i18n_stub.py`.
