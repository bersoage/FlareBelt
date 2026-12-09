# Animación de inicio

- `intro-original-ber-2026-12-09.mp4`: el video que pasó Ber (1920×1080, 2,7 s). Trae una caja negra detrás de
  FLAREBELT desde 1,3 s y se va a negro desde 1,78 s.
- `sacar-caja.py`: borra la caja cuadro a cuadro (detecta el rectángulo oscuro, rellena con el fondo interpolado
  y vuelve a poner las letras encima). Se corre en la carpeta del video (`in.mp4` → `vid.mp4`, sin audio).
- Después: `ffmpeg -i vid.mp4 -i in.mp4 -map 0:v -map 1:a -t 1.78 ... -af afade=t=out:st=1.5:d=0.28` →
  `app/src/main/res/raw/intro_flarebelt.mp4`. Se corta antes del fundido a negro: el fundido lo hace la app
  (la capa de la intro se desvanece y aparece Inicio).
