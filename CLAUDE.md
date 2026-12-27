# VideoSenda

App de Android para ver videos, basada en NewPipe (GPL-3.0). Habla con el dueño del proyecto en español, de tú, claro y sin relleno.

## Reglas que no cambian

- El identificador es `app.senda.video` y nunca cambia.
- **Publica solo como dice «Cómo se trabaja y cuándo se publica».**
- Sin cuenta de YouTube, sin telemetría. El historial y las recomendaciones no salen del teléfono.
- El repositorio es público: nada de claves, datos personales ni historiales reales.
- No envíes issues ni pull requests a NewPipe: prohíben las contribuciones hechas con IA.
- Conserva la licencia, los avisos de autoría y el crédito a NewPipe. No uses su nombre ni su icono como propios.
- Commits en español, a nombre de `geraldvaguilar-art` con su correo `noreply`, directo a `main`.

## Cómo se trabaja y cuándo se publica

Trabaja de corrido, sin pedir permiso en cada paso. Pregunta solo si hay que borrar algo, tocar la clave o decidir algo importante.

**Primera versión (0.1.0):** dale al dueño el enlace del APK firmado para que lo pruebe en su teléfono. No la publiques hasta que diga que los videos se reproducen bien.

**Desde la segunda versión:**

1. Dile qué vas a cambiar y espera a que elija. Con eso ya tienes su permiso para publicarla si pasa las pruebas.
2. Haz los cambios, compila y prueba en el emulador. Mira las capturas y corrige lo que falle.
3. Si todo está bien, publícala con sus novedades y comprueba que el APK se pueda descargar.
4. Si el cambio toca la reproducción o las descargas, o trae una versión nueva de NewPipe, no publiques: dale el APK para que lo pruebe primero.
5. Al final dile qué cambió, qué probaste y qué no pudiste comprobar.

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
3. Pon la versión en `videosenda/base.txt`, prueba y dale el APK al dueño. No la publiques hasta que confirme que funciona.

## Compilar, probar y publicar

- `build.yml` compila cada push a `main` y nunca publica solo. Para publicar se lanza a mano con «publicar» marcado, con las novedades en `videosenda/novedades/<versión>.md`.
- La firma sale de los secretos `KEYSTORE`, `KEYSTORE_PASSWORD`, `KEYSTORE_ENTRY_ALIAS` y `KEYSTORE_ENTRY_PASSWORD`. No es la clave de Senda Launcher. Sin ellos el APK queda sin firmar. Nunca la regeneres. `build.yml` falla si la huella del APK no es la de siempre.
- `prueba.yml` abre la app en un emulador al subir a la rama `prueba`. YouTube suele bloquear los servidores de GitHub, así que la reproducción se comprueba en un teléfono. Las capturas salen en el registro, en líneas `IMG` en base64.

## Pendiente

1. Probar la 0.1.0 en el teléfono del dueño: reproducción, segundo plano, ventana flotante e importar los datos de NewPipe.
2. Importar el historial de Google Takeout (JSON), en una base de datos aparte de la de NewPipe.
3. Elegir los videos: canales frecuentes, relacionados y temas olvidados, sin repetir canal seguido.
4. Pestaña «Para ti» con miniaturas a todo el ancho, «No me interesa» y actualización al deslizar.
