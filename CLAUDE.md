# VideoSenda

App de Android para ver videos, basada en NewPipe (GPL-3.0). Habla con el dueño del proyecto en español, de tú, claro y sin relleno.

## Reglas que no cambian

- El identificador es `app.senda.video` y nunca cambia.
- **No publiques sin que el dueño diga que sí.**
- Sin cuenta de YouTube, sin telemetría. El historial y las recomendaciones no salen del teléfono.
- El repositorio es público: nada de claves, datos personales ni historiales reales.
- No envíes issues ni pull requests a NewPipe: prohíben las contribuciones hechas con IA.
- Conserva la licencia, los avisos de autoría y el crédito a NewPipe. No uses su nombre ni su icono como propios.
- Commits en español, a nombre de `geraldvaguilar-art` con su correo `noreply`, directo a `main`.

## Cambiar lo menos posible de NewPipe

Cada archivo suyo que se toca puede chocar cuando saquen otra versión. Lo nuevo va en archivos nuevos.

- `videosenda/marca.py` cambia el nombre en los textos al compilar. Su resultado no se guarda en commits.
- `videosenda/iconos.py` dibuja los iconos sobre los archivos que ya usaba NewPipe.
- La versión propia está al final de `buildSrc/src/main/kotlin/ProjectConfig.kt`.
- El buscador de actualizaciones de NewPipe queda apagado solo, porque exige su firma.

## Incorporar una versión de NewPipe

`newpipe.yml` revisa cada día y abre un issue cuando hay una nueva.

1. `git fetch https://github.com/TeamNewPipe/NewPipe tag vX.Y.Z` y `git merge vX.Y.Z`. Necesita el historial completo, no una copia parcial, y se fusiona con merge, sin aplastar los commits.
2. Si choca en `.github/`, deja fuera lo suyo.
3. Pon la versión en `videosenda/base.txt`, prueba y pide permiso para publicar.

## Compilar, probar y publicar

- `build.yml` compila cada push a `main` y nunca publica solo. Para publicar se lanza a mano con «publicar» marcado, con las novedades en `videosenda/novedades/<versión>.md`.
- La firma sale de los secretos `KEYSTORE`, `KEYSTORE_PASSWORD`, `KEYSTORE_ENTRY_ALIAS` y `KEYSTORE_ENTRY_PASSWORD`. No es la clave de Senda Launcher. Sin ellos el APK queda sin firmar. Nunca la regeneres.
- `prueba.yml` abre la app en un emulador al subir a la rama `prueba`. YouTube suele bloquear los servidores de GitHub, así que la reproducción se comprueba en un teléfono.

## Pendiente

1. Clave de firma y primera instalación en el teléfono.
2. Importar el historial de Google Takeout (JSON), en una base de datos aparte de la de NewPipe.
3. Elegir los videos: canales frecuentes, relacionados y temas olvidados, sin repetir canal seguido.
4. Pestaña «Para ti» con miniaturas a todo el ancho, «No me interesa» y actualización al deslizar.
