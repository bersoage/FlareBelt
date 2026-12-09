# Generador del diafragma nuevo (beta 102)

Scripts de Python (Pillow + numpy) que arman el diafragma con el **destello largo** a partir del ícono que pasó Ber
(`design/marca/icono-app-ber-2026-12-09.png`, 234×213):

- `flare.py`: recorta el disco de paletas y le suma el destello (azul #00B3FF, centro blanco) que no se corta en el círculo.
- `assets.py`: genera los recursos de la app: `diafragma_flare.png` (logo ancho), `ic_launcher_foreground/background.png`,
  `diafragma.png` (widgets) y `drawable-xhdpi/banner.png` (banner de TV).
- `mk.py`: hoja de prueba del ícono en círculo, squircle y cuadrado redondeado.

Se corren desde la raíz del repo (`python3 design/marca/generador/assets.py`, con `flare.py` en el directorio actual
o copiado al lado). Si Ber pasa el ícono en alta, cambiar la ruta de origen y los parámetros de centro/radio (`cx, cy, h`).
