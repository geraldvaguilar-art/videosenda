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

**Primera versión publicada (0.2.0):** la 0.1.0 no se publicó porque el dueño quiere que la primera salga ya con la portada nueva completa.

**En cada versión:**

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

- `build.yml` compila cada push a `main` y nunca publica solo. Para publicar se lanza a mano con «publicar» marcado, cuando ya terminó el de ese commit: usa su APK firmado, no compila otra vez. Las novedades van en `videosenda/novedades/<versión>.md`.
- Gradle compila sin firmar y con caché; el trabajo «Firmar» pone la firma aparte, sin Gradle ni caché. La clave y sus contraseñas nunca deben llegar a un trabajo que use caché.
- La firma sale de los secretos `KEYSTORE`, `KEYSTORE_PASSWORD`, `KEYSTORE_ENTRY_ALIAS` y `KEYSTORE_ENTRY_PASSWORD`. No es la clave de Senda Launcher. Sin ellos no hay APK firmado. Nunca la regeneres. `build.yml` falla si la huella del APK no es la de siempre.
- Junta los cambios antes de subirlos. Mientras corriges, lanza `prueba.yml` solo con las partes afectadas (portada, video, corte, idioma o listas) y corre todas una vez al final. La parte `tienda` no comprueba nada: saca las capturas de fastlane con cortos de Blender, en líneas `TIENDA`. Si el código de la app no cambió, usa el APK que ya compiló.
- `prueba.yml` abre la app en un emulador, al lanzarlo a mano o al subir a la rama `prueba`. YouTube suele bloquear los servidores de GitHub, así que la reproducción se comprueba en un teléfono. Las capturas salen en el registro, en líneas `IMG` en base64. Para probar el reproductor, `app/src/continuous/` cambia los videos por uno local; no va en la app publicada.

## La portada «Para ti»

Todo está en `app/src/main/java/app/senda/video/`:

- `HomeLoader` junta historial y suscripciones, y pide los videos a YouTube, tres a la vez para que no nos bloquee.
- `Recommender` elige. Es solo cálculo y tiene pruebas: la mitad de canales frecuentes, un tercio relacionados y el resto olvidados, sin repetir canal seguido.
- `HomeStore` guarda en `videosenda.db`, aparte de la base de datos de NewPipe: historial importado, «No me interesa», canales quitados, lo mostrado y la última portada.
- `Takeout` lee el ZIP de Google: historial, suscripciones y listas. `HistoryImporter` y `PlaylistImporter` dejan elegir el archivo; las suscripciones entran por el importador de NewPipe.
- `SuggestionsFragment` y `DetailBar` son lo que hay debajo del video: sugeridos primero, y comentarios y descripción en una barra.
- `Autoplay` pone el primer sugerido al terminar un video.
- `PopupSetup` agranda la ventana emergente y pregunta una vez si debe abrirse al salir. Al pasar entre la página y la ventana el video sigue sin recargarse (`keepsPlaying`); solo se recarga si la ventana empezó otro video con su propia calidad.
- `SleepTimer` pausa después de un rato o al terminar el video.
- `HomeSetup` pone una sola vez las pestañas, la barra inferior y el fondo negro. Se repite al restaurar una copia de NewPipe.
- `Spanish` pone el doblaje al español si existe y, si no, subtítulos en español. YouTube casi nunca dice el idioma del video: se deduce de los subtítulos automáticos y, si no hay, de la descripción.
- `Colors` y `values/videosenda.xml` tienen los colores: verde `#0F3833` y naranja `#F59C62`, este donde el verde no se distinga (modo oscuro y encima de un video). Lo escrito encima usa `button_text_color`. En rojo solo quedan «En directo» y el corazón.
- `StreamRetry` pide enlaces nuevos cuando YouTube responde 403 a mitad de un video. Es provisional: revísalo cuando NewPipe cierre su issue 13824.

## Pendiente

1. Probar la 0.3.0 en el teléfono del dueño con videos de YouTube: sugeridos, comentarios y ventana flotante. Confirmar si el ZIP de Takeout trae «Ver más tarde» y «Videos que me gustan».
2. 0.4.2 publicada y probada en el teléfono del dueño (círculo de carga). Falta comprobar en un teléfono que una descarga se recupera del 403, porque YouTube bloquea los servidores de GitHub.
