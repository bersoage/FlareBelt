# Decisiones pendientes

Se preguntan a Ber antes de implementar la parte afectada.

1. ~~Reemplazo de versión~~ **Resuelto:** conserva todo y no aparece como recién agregada (REQUISITOS §13).
2. ~~Fecha de estreno~~ **Resuelto:** siempre la mundial (REQUISITOS §4).
3. ~~Nombre del interruptor~~ **Resuelto:** "Próximamente" (interruptor, sección de la ficha y pantalla del menú).
4. ~~Un APK o dos~~ **Resuelto:** uno solo para TV y teléfono (desde la beta 1).
5. **Cómo abre el reproductor los archivos de red** (ruta `smb://` directa o servidor local). Hay que probarlo con JustAnotherPlayer.
6. **Umbral de visto:** confirmado 90% por defecto, configurable entre 80% y 95%.
7. ~~Eliminar~~ **Resuelto:** van las dos opciones, "Quitar de la biblioteca" y "Eliminar archivo" con doble confirmación (REQUISITOS §13).
8. **Subtítulos online:** confirmado para el final (REQUISITOS §14).
9. ~~Maqueta de la serie~~ **Resuelto (beta 14):** `design/fuente/Serie.dc.html` y `design/mockups/tv-serie-episodios.png` ya dicen "Próximamente".
10. **TMDb si FlareBelt se vende.** El uso gratis de la API de TMDb es solo **no comercial**. Si algún día la app se cobra (o tiene publicidad o suscripción), hay que elegir una:
    - pedirle a TMDb una **licencia comercial** (se negocia con ellos);
    - un **servidor propio** que consulte TMDb con licencia y le pase los datos a la app (la clave nunca va en el APK);
    - que cada usuario cargue **su propia clave** de TMDb en Ajustes (uso personal, a nombre de cada uno).
    Mientras sea gratis y personal, sigue como está (clave en el secreto `TMDB_API_KEY`, atribución en "Acerca de").
