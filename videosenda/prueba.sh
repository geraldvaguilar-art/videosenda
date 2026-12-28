#!/usr/bin/env bash
# Instala la app en el emulador y recorre la portada: vacía, con historial importado,
# «No me interesa», las demás pestañas y un video. Comprueba que no se cierre.
set -u
mkdir -p capturas
APK=$(ls app/build/outputs/apk/continuous/*.apk)
AAPT=$(ls "$ANDROID_HOME"/build-tools/*/aapt2 | sort -V | tail -1)
PKG=$("$AAPT" dump packagename "$APK")
"$AAPT" dump badging "$APK" | grep -E "^package|^application:"
MAL=0
TROZO=30 # segundo del tráiler que sale en las capturas de la tienda
check() { if [ "$1" = 0 ]; then echo "CHECK BIEN $2"; else echo "CHECK MAL $2"; MAL=1; fi; }
foto() { adb exec-out screencap -p > "capturas/$1.png"; }
pantalla() { adb exec-out uiautomator dump /dev/tty 2>/dev/null; }
# Imprime el centro del primer elemento cuyo texto o descripción es $1
centro() {
  pantalla | python3 -c '
import re, sys
buscado, xml = sys.argv[1].casefold(), sys.stdin.read()
for nodo in re.findall(r"<node [^>]*>", xml):
    textos = [t.casefold() for t in re.findall(r" (?:text|content-desc)=\"([^\"]*)\"", nodo)]
    if buscado in textos:
        a, b, c, d = map(int, re.search(r"bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", nodo).groups())
        print((a + c) // 2, (b + d) // 2)
        break
' "$1"
}
hay() { [ -n "$(centro "$1")" ]; }
# A veces se cuelga el lanzador del emulador y su aviso tapa la app
despejar() {
  local punto; punto=$(centro "Close app")
  # shellcheck disable=SC2086
  [ -z "$punto" ] || { echo "Aviso del emulador"; adb shell input tap $punto; sleep 3; }
}
tocar() {
  local punto=""
  for _ in 1 2 3; do
    punto=$(centro "$1")
    [ -n "$punto" ] && break
    despejar
    sleep 3
  done
  if [ -z "$punto" ]; then echo "No aparece: $1"; return 1; fi
  # shellcheck disable=SC2086
  adb shell input tap $punto
  sleep "${2:-4}"
}
# Elige un archivo en el selector de Android
elegir() {
  hay "$1" || { tocar "Show roots" 2; tocar "Downloads" 3; }
  tocar "$1" "${2:-3}"
}
tiene() { pantalla | grep -q ":id/$1\""; }
suena() { adb shell dumpsys media_session | grep -A12 "$PKG" | grep -qE 'state=(PLAYING|3)|state=PlaybackState \{state=(PLAYING|3)'; }
posicion() { adb shell dumpsys media_session | grep -A12 "$PKG" | grep -oP ' position=\K[0-9]+' | head -1 | sed 's/^$/0/'; }
detalle() { pantalla | grep -oP 'text="[^"]*" resource-id="[^"]*:id/detail_video_title_view"' | head -1 | cut -d'"' -f2; }
# El título del primer video de la portada
titulo() { pantalla | grep -oP 'text="[^"]*" resource-id="[^"]*:id/title"' | head -1 | cut -d'"' -f2; }

terminar() {
  adb logcat -d > capturas/registro.txt
  ! grep -A3 "FATAL EXCEPTION" capturas/registro.txt | grep -q "$PKG"; check $? "sin cierres"
  grep -A25 "FATAL EXCEPTION" capturas/registro.txt | head -60
  grep -E " (HomeLoader|HistoryImporter|PlaylistImporter|SubscriptionImport|FakeVideos|Player|PopupPlayerUi)" capturas/registro.txt | head -60
  grep -E " E (Player|ExoPlayer|SubscriptionImport|VideoPlaybackResolver|ErrorUtil)|Caused by" capturas/registro.txt | tail -30
  # Las capturas también van al registro, reducidas, para poder verlas sin descargar nada
  python3 -m pip -q install pillow >/dev/null 2>&1
  for f in capturas/*.png; do
    python3 -c "import sys; from PIL import Image; i=Image.open(sys.argv[1]).convert('RGB'); i.thumbnail((540, 1200)); i.save(sys.argv[2], quality=70)" "$f" "${f%.png}.jpg" \
      && base64 -w 4000 "${f%.png}.jpg" | sed "s|^|IMG $(basename "$f" .png) |"
  done
  exit $MAL
}

# Cada parte puede ir en su propio emulador, a la vez que las otras
parte() { [ -z "${PARTE:-}" ] || [ "$PARTE" = "$1" ]; }

adb shell settings put global window_animation_scale 0
# Sin avisos de otras apps colgadas; los cierres de la nuestra se buscan en el registro
adb shell settings put global hide_error_dialogs 1
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null
adb shell cmd uimode night yes
python3 videosenda/historial_prueba.py watch-history.json
python3 videosenda/takeout_prueba.py takeout-prueba.zip
if parte video || parte corte || parte idioma || [ "${PARTE:-}" = tienda ]; then
  ffmpeg -loglevel error -y -f lavfi -i testsrc=size=320x180:rate=24 -f lavfi -i sine=frequency=300 -t 180 \
    -c:v mpeg4 -q:v 4 -c:a aac -movflags +faststart video.mp4
  if [ "${PARTE:-}" = tienda ]; then
    # Un trozo del tráiler de Sintel (© Blender Foundation, CC BY 3.0), repetido
    curl -sSfLo sintel.mp4 https://download.blender.org/durian/trailer/sintel_trailer-720p.mp4
        ffmpeg -loglevel error -y -ss "$TROZO" -t 2 -i sintel.mp4 -c:v libx264 -g 24 -c:a aac trozo.mp4
    ffmpeg -loglevel error -y -stream_loop 89 -i trozo.mp4 -c copy -movflags +faststart video.mp4
  fi
  ffmpeg -loglevel error -y -i video.mp4 -an -c copy -movflags +faststart solo.mp4
  ffmpeg -loglevel error -y -i video.mp4 -vn -c copy -movflags +faststart en.m4a
  cp en.m4a es.m4a
  python3 videosenda/servidor_prueba.py >/dev/null 2>&1 &
fi
# Recién arrancado, el emulador todavía no deja escribir en el almacenamiento
for _ in $(seq 1 30); do
  adb push watch-history.json takeout-prueba.zip /sdcard/Download/ && break
  sleep 3
done
# El selector de archivos solo muestra lo que Android ya registró, y a veces tarda
for _ in $(seq 1 15); do
  adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/watch-history.json >/dev/null
  adb shell content call --uri content://media --method scan_volume --arg external_primary >/dev/null
  adb shell content query --uri content://media/external/file --projection _display_name | grep -q takeout-prueba.zip && break
  sleep 2
done
adb install -r "$APK"; check $? "instalar"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS
adb shell appops set "$PKG" SYSTEM_ALERT_WINDOW allow
adb reverse tcp:8000 tcp:8000
adb logcat -c
abrir() { adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null; sleep "$1"; }
# La primera vez que se abre, la app pone su propio idioma; después se puede cambiar
abrir 12
adb shell am force-stop "$PKG"
adb shell cmd locale set-app-locales "$PKG" --user 0 --locales es-CR
adb shell cmd locale get-app-locales "$PKG" --user 0
abrir 10; despejar
foto 1-vacia
hay "Para ti" && hay "Suscripciones" && hay "Listas" && hay "Historial"; check $? "barra inferior con las cuatro pestañas"
hay "Importar historial de YouTube"; check $? "sin historial, invita a importarlo"

tocar "Importar historial de YouTube" && foto 2-ayuda && tocar "Elegir archivo" 6 && foto 3-archivos \
  && elegir "watch-history.json"; check $? "elegir el archivo"
foto 3b-elegido
for _ in $(seq 1 20); do [ -n "$(titulo)" ] && break; sleep 4; done
sleep 8
foto 4-portada
PRIMERO=$(titulo)
echo "Primer video: $PRIMERO"
[ -n "$PRIMERO" ]; check $? "la portada tiene videos"
# Sin videos no hay nada más que probar
[ -n "$PRIMERO" ] || terminar


menu_y_ajustes() {
  adb shell input tap 72 260; sleep 3; foto "g-menu-$1"
  hay "Donar a NewPipe"; check $? "el menú dice «Donar a NewPipe» ($1)"
  tocar "Ajustes" 3; foto "g-ajustes-$1"
  tocar "Vídeo y audio" 3; foto "g-ajustes-video-$1"
  adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK; sleep 3
}
if parte portada; then
adb shell input swipe 540 700 540 700 1200; sleep 3
foto 5-menu
tocar "No me interesa" 2; check $? "al mantener pulsado sale «No me interesa»"
QUEDA=$(titulo)
tocar "Deshacer" 2
[ -n "$PRIMERO" ] && [ "$QUEDA" != "$PRIMERO" ]; check $? "el video se quita"
[ -n "$PRIMERO" ] && [ "$(titulo)" = "$PRIMERO" ]; check $? "deshacer lo devuelve"

adb shell input swipe 540 700 540 700 1200; sleep 3
tocar "No recomendar este canal" 2; check $? "no recomendar un canal"
foto 6-canal-quitado

for t in "Nuevos" "Menos de 10 min" "Más de 20 min"; do
  tocar "$t" 2; check $? "filtro $t"; foto "6b-$t"
done
tocar "Todo" 2

for i in 1 2 3; do adb shell input swipe 540 1800 540 500 300; sleep 3; foto "7-abajo-$i"; done
tocar "Para ti" 4
hay "Nuevos"; check $? "tocar «Para ti» otra vez sube al inicio"
PRIMERO=$(titulo)
tocar "Para ti" 1
foto 8-actualizando
sleep 40
foto 9-actualizada
[ -n "$(titulo)" ] && [ "$(titulo)" != "$PRIMERO" ]; check $? "tocarlo ya arriba trae otros videos"

for t in Suscripciones Listas Historial; do tocar "$t" 4; check $? "abre $t"; foto "a-$t"; done
tocar "Para ti" 3

# Un video a medias
adb root >/dev/null; sleep 3
adb shell am force-stop "$PKG"
DB=/data/data/$PKG/databases
NOMBRE=$(adb shell ls $DB | tr -d '\r' | grep -E '\.db$' | grep -v videosenda | head -1)
echo "Base de datos: $NOMBRE"
for x in "" -wal -shm; do adb pull "$DB/$NOMBRE$x" "np.db$x" >/dev/null 2>&1; done
python3 videosenda/a_medias.py np.db && adb push np.db "$DB/$NOMBRE" >/dev/null
adb shell rm -f "$DB/$NOMBRE-wal" "$DB/$NOMBRE-shm"
adb shell "chown \$(stat -c %u:%g $DB) $DB/$NOMBRE; restorecon $DB/$NOMBRE"
abrir 10
foto a-seguir-viendo
hay "Seguir viendo" && hay "Big Buck Bunny 60fps 4K"; check $? "«Seguir viendo» muestra el video a medias"

# Lo quitado se puede recuperar
adb shell input tap 72 260; sleep 2
tocar "Ajustes" 3
tocar "Historial y caché" 3
adb shell input swipe 540 1800 540 500 300; sleep 2
tocar "Canales que no se recomiendan" 2; check $? "lista de canales quitados"
foto a-canales-quitados
adb shell input keyevent BACK; adb shell input keyevent BACK; adb shell input keyevent BACK; sleep 2

adb shell am force-stop "$PKG"; abrir 6
tocar "Mostrar detalles del canal" 12; foto b-canal
adb shell input keyevent BACK; sleep 2
adb shell cmd uimode night no; sleep 6; foto b-claro
menu_y_ajustes claro
tocar "Suscripciones" 3; foto b-claro-suscripciones; tocar "Para ti" 2
tocar "Mostrar detalles del canal" 12; foto b-claro-canal
adb shell input keyevent BACK; sleep 2
adb shell cmd uimode night yes; sleep 6

menu_y_ajustes oscuro
# Con la letra más grande, el nombre también cabe en una línea
adb shell settings put system font_scale 2.0; sleep 6
adb shell input tap 72 260; sleep 3; foto g-menu-letra-grande
adb shell settings put system font_scale 1.0; sleep 5

adb shell am force-stop "$PKG"
# La pantalla de inicio dura poco: varias seguidas y se mira la que la tenga
adb shell "am start -n $(adb shell cmd package resolve-activity --brief -c android.intent.category.LAUNCHER "$PKG" | tail -1 | tr -d '\r') >/dev/null; for i in 1 2 3; do screencap -p /sdcard/inicio\$i.png; done"
for i in 1 2 3; do adb pull "/sdcard/inicio$i.png" "capturas/g-inicio-$i.png" >/dev/null; done
sleep 5
[ -n "$(titulo)" ]; check $? "al volver a abrir, la portada sale enseguida"
tocar "$(titulo)" 20
tocar "No" 2 # la pregunta del emergente
foto c-video-portada
pantalla | grep -q ':id/detail_'; check $? "abre un video desde la portada"
adb shell am start -a android.intent.action.VIEW -d "https://www.youtube.com/watch?v=jNQXAC9IVRw" -p "$PKG"
sleep 15
foto d-enlace
[ -n "$(adb shell pidof "$PKG")" ]; check $? "abre un enlace sin cerrarse"
adb shell input keyevent HOME; sleep 3; despejar
adb shell input swipe 540 1900 540 500 250; sleep 4
for _ in 1 2 3; do pantalla | grep -q "VideoSenda" && break; adb shell input swipe 540 1700 540 700 400; sleep 2; done
foto d2-lista-de-apps
pantalla | grep -q "VideoSenda"; check $? "sale en la lista de apps"
fi

if parte video; then
adb shell am force-stop "$PKG"; abrir 6
# Un video que sí se puede reproducir, para ver la página completa y el emergente
adb reverse tcp:8000 tcp:8000
adb shell am broadcast -n "$PKG/app.senda.video.FakeVideosReceiver"; sleep 3
tocar "$(titulo)" 6
foto c1-pregunta-emergente
tocar "Sí, en ventana" 5; check $? "pregunta una vez por el emergente al salir"
foto c2-sugeridos
! hay "Transmisiones relacionadas"; check $? "la barra solo tiene comentarios y descripción"
tiene autoplay_switch; check $? "al abrir un video salen los sugeridos"
suena; check $? "el video se reproduce"
adb shell input swipe 540 1700 540 1000 400; sleep 3; foto c3-sugeridos-abajo
adb shell input swipe 540 1000 540 1700 400; sleep 2
tocar "Comentarios" 10; foto c4-comentarios
! tiene autoplay_switch; check $? "la barra abre los comentarios"
! hay "Transmisiones relacionadas"; check $? "con los comentarios abiertos no sale otro botón"
tocar "Comentarios" 3; tiene autoplay_switch; check $? "tocarla otra vez los cierra"
tocar "Descripción" 3; foto c5-descripcion
adb shell input keyevent BACK; sleep 3
tiene autoplay_switch; check $? "«atrás» cierra la descripción y sigue en el video"
adb shell cmd uimode night no; sleep 6; foto c6-claro
adb shell cmd uimode night yes; sleep 6
suena || { echo "Vuelve a reproducir"; adb shell input keyevent MEDIA_PLAY; sleep 3; }
sleep 3; : > pedidos.txt
adb shell input keyevent HOME; sleep 6
foto c7-emergente
[ ! -s pedidos.txt ]; check $? "pasa a la ventana sin cargar otra vez"
# El botón de cerrarla sale mientras se arrastra
adb shell input swipe 540 1200 540 1500 4000 & sleep 2; foto c7b-cerrar; wait $!
adb shell dumpsys window windows | grep -A25 "$PKG" | grep -E 'ty=APPLICATION_OVERLAY|Requested w=' | head -8
adb shell dumpsys window windows | grep -A25 "$PKG" | grep -q 'ty=APPLICATION_OVERLAY' && suena; check $? "al salir sigue en la ventana emergente"
ANTES=$(posicion); abrir 6; foto c8-de-vuelta
[ ! -s pedidos.txt ]; check $? "vuelve a su página sin cargar otra vez"; cat pedidos.txt
echo "Segundo: antes $ANTES, después $(posicion)"
! adb shell dumpsys window windows | grep -A25 "$PKG" | grep -q 'ty=APPLICATION_OVERLAY' && suena \
  && tiene detail_video_title_view; check $? "al volver, el video sigue en su página"
# Salir y volver muchas veces, a distintas velocidades: la vista pasa de una ventana a otra
PROCESO=$(adb shell pidof "$PKG")
MAIN=$(adb shell cmd package resolve-activity --brief -c android.intent.category.LAUNCHER "$PKG" | tail -1 | tr -d '\r')
for t in 0.1 0.2 0.3 0.4 0.5 0.7 1 1.5 2 3 0.1 0.2 0.3 0.4 0.5 0.7 1 1.5 2 3; do
  adb shell "input keyevent HOME; sleep $t; am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n $MAIN >/dev/null; sleep $t"
  [ "$(adb shell pidof "$PKG")" = "$PROCESO" ] || { echo "Se cerró con $t s"; break; }
done
sleep 4; foto c8a-muchas-veces
[ "$(adb shell pidof "$PKG")" = "$PROCESO" ]; check $? "salir y volver muchas veces no la cierra"
suena || { echo "Vuelve a reproducir"; adb shell input keyevent MEDIA_PLAY; sleep 3; }
# La página pide el video justo cuando la ventana lo está soltando
adb shell input keyevent HOME; sleep 4
adb shell am broadcast -n "$PKG/app.senda.video.FakeVideosReceiver" --es vuelta si; sleep 5
adb logcat -d -s FakeVideos | grep 'returned twice'
for _ in 1 2; do abrir 4; suena || adb shell input keyevent MEDIA_PLAY; sleep 2; adb shell input keyevent HOME; sleep 4; done
abrir 5; foto c8a-carrera
[ "$(adb shell pidof "$PKG")" = "$PROCESO" ]; check $? "volver mientras la ventana suelta el video no la cierra"
suena || { echo "Vuelve a reproducir"; adb shell input keyevent MEDIA_PLAY; sleep 3; }
# Al descargar se abre el selector de carpetas, que también cuenta como salir de la app
PROCESO=$(adb shell pidof "$PKG"); adb shell mkdir -p /sdcard/Download/Videos
for i in 1 2 3; do
  tocar "Descargar" 4; [ "$i" = 1 ] && foto c8a-descargar
  tocar "Aceptar" 5 || tocar "OK" 5
  foto "c8a-carpeta-$i"
  adb shell dumpsys window windows | grep -A25 "$PKG" | grep -q 'ty=APPLICATION_OVERLAY' && echo "Hay ventana al elegir carpeta"
  adb shell input keyevent BACK; sleep 3
  hay "Aceptar" && { adb shell input keyevent BACK; sleep 2; }
  tiene detail_video_title_view || adb shell dumpsys activity activities | grep -m2 -E 'mResumedActivity|topResumed'
done
tocar "Descargar" 4; tocar "Aceptar" 5 || tocar "OK" 5
adb shell input swipe 540 1290 540 600 200; sleep 1
tocar "Download" 2; tocar "Videos" 2; tocar "USE THIS FOLDER" 3; foto c8a-carpeta-permiso
tocar "ALLOW" 6; foto c8a-descargando
for i in 1 2 3 4 5 6 7 8; do suena && break; sleep 2; done; echo "Suena tras descargar: intento $i"; tail -8 pedidos.txt
[ "$(adb shell pidof "$PKG")" = "$PROCESO" ]; check $? "descargar con un video en marcha no la cierra"
! adb shell dumpsys window windows | grep -A25 "$PKG" | grep -q 'ty=APPLICATION_OVERLAY' && suena && tiene detail_video_title_view
check $? "después de descargar el video sigue en su página"
for _ in $(seq 1 20); do adb shell stat -c %s '/sdcard/Download/Videos/*' | grep -q "^$(stat -c %s video.mp4)" && break; sleep 2; done
adb shell stat -c %s '/sdcard/Download/Videos/*' | grep -q "^$(stat -c %s video.mp4)"; check $? "la descarga termina completa"
adb shell ls -la /sdcard/Download/Videos
suena || { echo "Vuelve a reproducir"; adb shell input keyevent MEDIA_PLAY; sleep 3; }
# La que se abre con su botón se queda, para poder ver otras cosas en la app
tocar "Emergente" 5; adb shell input keyevent HOME; sleep 3; abrir 6; foto c8b-con-su-boton
adb shell dumpsys window windows | grep -A25 "$PKG" | grep -q 'ty=APPLICATION_OVERLAY'; check $? "la abierta con su botón se queda"
# Un enlace a otro video, con la ventana abierta al salir
adb shell am force-stop "$PKG"; abrir 6
adb shell am broadcast -n "$PKG/app.senda.video.FakeVideosReceiver"; sleep 3
tocar "$(titulo)" 8; adb shell input keyevent HOME; sleep 5
adb shell am start -a android.intent.action.VIEW -d "https://www.youtube.com/watch?v=jNQXAC9IVRw" -p "$PKG"; sleep 12
foto c8c-otro-enlace
[ -n "$(adb shell pidof "$PKG")" ] && suena; check $? "abrir otro enlace no corta la ventana"
fi

if parte corte; then
adb shell am force-stop "$PKG"; abrir 6
adb reverse tcp:8000 tcp:8000
adb shell am broadcast -n "$PKG/app.senda.video.FakeVideosReceiver"; sleep 3
tocar "$(titulo)" 6
tocar "No" 4
suena; check $? "el video se reproduce"
VISTO=$(detalle)
# YouTube deja de aceptar los enlaces a mitad del video
ANTES=$(posicion); touch negar
for _ in $(seq 1 100); do adb logcat -d -s StreamRetry | grep 'attempt' && break; sleep 1; done
sleep 6; foto c2b-tras-el-403
echo "Segundo: antes $ANTES, después $(posicion)"
adb logcat -d -s StreamRetry | grep -q 'attempt' && suena && [ "$(detalle)" = "$VISTO" ] && [ "$(posicion)" -gt "$ANTES" ]
check $? "si YouTube corta el video, sigue solo donde iba"
for _ in $(seq 1 50); do [ -n "$(detalle)" ] && [ "$(detalle)" != "$VISTO" ] && break; sleep 5; done
echo "Primero: $VISTO. Después: $(detalle)"
[ -n "$(detalle)" ] && [ "$(detalle)" != "$VISTO" ] && suena; check $? "al terminar empieza el siguiente"
foto c9-siguiente
fi

if parte idioma; then
adb reverse tcp:8000 tcp:8000
# Abre un video hablado en $1 y deja en pedidos.txt lo que pidió la app
hablado() {
  adb shell am force-stop "$PKG"; abrir 6
  adb shell am broadcast -n "$PKG/app.senda.video.FakeVideosReceiver" --es idioma "$1"; sleep 3
  : > pedidos.txt
  tocar "$(titulo)" 6
  hay "No" && tocar "No" 4
  sleep 4; foto "f-$1"; sort pedidos.txt | uniq -c
}
hablado doblado
suena && grep -q '/es.m4a' pedidos.txt && ! grep -q '/en.m4a' pedidos.txt; check $? "empieza con el doblaje al español"
! grep -q subtitulos pedidos.txt; check $? "doblado no lleva subtítulos"
: > pedidos.txt; tocar "Doblaje al español" 10; foto f-original; sort pedidos.txt | uniq -c
suena && grep -q '/en.m4a' pedidos.txt; check $? "el doblaje se apaga y suena el original"
grep -q 'tlang=es' pedidos.txt; check $? "sin doblaje salen subtítulos en español"
: > pedidos.txt; tocar "Doblaje al español" 10; sort pedidos.txt | uniq -c
suena && ! grep -q subtitulos pedidos.txt; check $? "al encenderlo otra vez se quitan los subtítulos"

# Temporizador
tocar "Temporizador: apagado" 3; foto f-temporizador
tocar "15 minutos" 3; foto f-temporizador-puesto
pantalla | grep -q "Temporizador: se pausa a las"; check $? "el temporizador dice a qué hora se pausa"
adb shell am broadcast -n "$PKG/app.senda.video.FakeVideosReceiver" --es temporizador si; sleep 9
! suena && hay "Temporizador: apagado"; check $? "el temporizador pausa el video y se apaga"
adb shell input keyevent MEDIA_PLAY; sleep 3
tocar "Temporizador: apagado" 3; tocar "Al terminar este video" 3
VISTO=$(detalle); adb shell am broadcast -n "$PKG/app.senda.video.FakeVideosReceiver" --es final si; sleep 14; foto f-temporizador-final
! suena && [ "$(detalle)" = "$VISTO" ]; check $? "se pausa al terminar el video, sin pasar al siguiente"
hablado ingles
suena && grep -q 'tlang=es' pedidos.txt; check $? "un video en inglés lleva subtítulos en español"
! tiene dubbing_switch; check $? "sin doblaje no sale su botón"
hablado espanol
suena && ! grep -q subtitulos pedidos.txt; check $? "un video en español no lleva subtítulos"
fi

if parte listas; then
adb shell am force-stop "$PKG"; abrir 6
# Listas y suscripciones desde el mismo ZIP
adb shell input tap 72 260; sleep 2
tocar "Ajustes" 3
tocar "Respaldar y restaurar" 3; foto e1-respaldar
tocar "Importar listas de YouTube" 3; foto e2-ayuda
tocar "Elegir archivo" 5; elegir "takeout-prueba.zip" 3; check $? "elegir el ZIP de las listas"
foto e3-importando
sleep 20
adb shell input keyevent BACK; adb shell input keyevent BACK; sleep 2
tocar "Listas" 4; foto e4-listas
hay "Ver más tarde" && hay "Favoritos"; check $? "importa las listas del ZIP"
tocar "Ver más tarde" 5; foto e5-ver-mas-tarde
pantalla | grep -q "Big Buck Bunny"; check $? "la lista tiene sus videos"
adb shell input keyevent BACK; sleep 2
tocar "Suscripciones" 4
tocar "Más opciones" 2 || tocar "More options" 2
tocar "Importar desde" 2; tocar "YouTube" 4; foto e6-importar-suscripciones
tocar "Importar archivo" 5; elegir "takeout-prueba.zip" 3; foto e7-confirmar
tocar "Aceptar" 2 || tocar "OK" 2
sleep 25; foto e8a
adb shell input keyevent BACK; sleep 3; foto e8-suscripciones
hay "NASA" && hay "Blender"; check $? "importa las suscripciones del ZIP"
fi

# Las capturas de fastlane: solo con cortos libres de Blender y sin datos de nadie
if [ "${PARTE:-}" = tienda ]; then
demo() { adb shell am broadcast -a com.android.systemui.demo -e command "$@" >/dev/null; }
rm -f capturas/[0-9]*.png
adb shell settings put global sysui_demo_allowed 1
demo enter; demo clock -e hhmm 1000; demo notifications -e visible false
demo battery -e level 100 -e plugged false; demo network -e wifi show -e level 4 -e mobile hide
adb shell am broadcast -n "$PKG/app.senda.video.FakeVideosReceiver" --es cortos si; sleep 15
cortos() {
  adb shell am force-stop "$PKG"; abrir 12
  adb shell am broadcast -n "$PKG/app.senda.video.FakeVideosReceiver" --es idioma doblado; sleep 3
}
cortos; foto t01
[ "$(titulo)" = Sintel ]; check $? "la portada tiene los cortos"
tocar Sintel 6; tocar "Sí, en ventana" 8; foto t02
suena; check $? "el corto se reproduce"
adb shell input keyevent HOME; sleep 6; foto t03
adb shell cmd uimode night no; cortos; foto t04
tocar Sintel 14; foto t05
adb shell cmd uimode night yes; adb shell input keyevent HOME; adb shell am force-stop "$PKG"
adb shell wm size 2560x1600; adb shell wm density 320; sleep 8
cortos; foto t09
for f in capturas/t[01]*.png; do
  ffmpeg -loglevel error -y -i "$f" -q:v 3 "${f%.png}.jpeg"
  base64 -w 4000 "${f%.png}.jpeg" | sed "s|^|TIENDA $(basename "$f" .png) |"
done
fi
terminar
