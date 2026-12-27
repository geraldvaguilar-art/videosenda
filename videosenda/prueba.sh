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
tocar() {
  local punto=""
  for _ in 1 2 3; do
    punto=$(centro "$1")
    [ -n "$punto" ] && break
    sleep 3
  done
  if [ -z "$punto" ]; then echo "No aparece: $1"; return 1; fi
  # shellcheck disable=SC2086
  adb shell input tap $punto
  sleep "${2:-4}"
}
# El título del primer video de la portada
titulo() { pantalla | grep -oP 'text="[^"]*" resource-id="[^"]*:id/title"' | head -1 | cut -d'"' -f2; }

terminar() {
  adb logcat -d > capturas/registro.txt
  ! grep -A3 "FATAL EXCEPTION" capturas/registro.txt | grep -q "$PKG"; check $? "sin cierres"
  grep -A25 "FATAL EXCEPTION" capturas/registro.txt | head -60
  grep -E " (HomeLoader|HistoryImporter)" capturas/registro.txt | head -40
  # Las capturas también van al registro, reducidas, para poder verlas sin descargar nada
  python3 -m pip -q install pillow >/dev/null 2>&1
  for f in capturas/*.png; do
    python3 -c "import sys; from PIL import Image; i=Image.open(sys.argv[1]).convert('RGB'); i.thumbnail((540, 1200)); i.save(sys.argv[2], quality=70)" "$f" "${f%.png}.jpg" \
      && base64 -w 4000 "${f%.png}.jpg" | sed "s|^|IMG $(basename "$f" .png) |"
  done
  exit $MAL
}

adb shell settings put global window_animation_scale 0
adb shell cmd uimode night yes
python3 videosenda/historial_prueba.py watch-history.json
# Recién arrancado, el emulador todavía no deja escribir en el almacenamiento
for _ in $(seq 1 30); do
  adb push watch-history.json /sdcard/Download/watch-history.json && break
  sleep 3
done
# El selector de archivos solo muestra lo que Android ya registró, y a veces tarda
for _ in $(seq 1 15); do
  adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/watch-history.json >/dev/null
  adb shell content call --uri content://media --method scan_volume --arg external_primary >/dev/null
  adb shell content query --uri content://media/external/file --projection _display_name | grep -q watch-history.json && break
  sleep 2
done
adb install -r "$APK"; check $? "instalar"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS
adb logcat -c
abrir() { adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null; sleep "$1"; }
# La primera vez que se abre, la app pone su propio idioma; después se puede cambiar
abrir 12
adb shell am force-stop "$PKG"
adb shell cmd locale set-app-locales "$PKG" --user 0 --locales es-CR
adb shell cmd locale get-app-locales "$PKG" --user 0
abrir 10
foto 1-vacia
hay "Para ti" && hay "Suscripciones" && hay "Listas" && hay "Historial"; check $? "barra inferior con las cuatro pestañas"
hay "Importar historial de YouTube"; check $? "sin historial, invita a importarlo"

tocar "Importar historial de YouTube" && foto 2-ayuda && tocar "Elegir archivo" 6 && foto 3-archivos \
  && { hay "watch-history.json" || { tocar "Show roots" 2; tocar "Downloads" 3; }; } \
  && tocar "watch-history.json" 3; check $? "elegir el archivo"
foto 3b-elegido
for _ in $(seq 1 20); do [ -n "$(titulo)" ] && break; sleep 4; done
sleep 8
foto 4-portada
PRIMERO=$(titulo)
echo "Primer video: $PRIMERO"
[ -n "$PRIMERO" ]; check $? "la portada tiene videos"
# Sin videos no hay nada más que probar
[ -n "$PRIMERO" ] || terminar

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

tocar "Mostrar detalles del canal" 12; foto b-canal
adb shell input keyevent BACK; sleep 2
adb shell cmd uimode night no; sleep 6; foto b-claro
tocar "Suscripciones" 3; foto b-claro-suscripciones; tocar "Para ti" 2
tocar "Mostrar detalles del canal" 12; foto b-claro-canal
adb shell input keyevent BACK; sleep 2
adb shell cmd uimode night yes; sleep 6

adb shell am force-stop "$PKG"
abrir 6
[ -n "$(titulo)" ]; check $? "al volver a abrir, la portada sale enseguida"
tocar "$(titulo)" 20
foto c-video-portada
pantalla | grep -q ':id/detail_'; check $? "abre un video desde la portada"
adb shell am start -a android.intent.action.VIEW -d "https://www.youtube.com/watch?v=jNQXAC9IVRw" -p "$PKG"
sleep 15
foto d-enlace
[ -n "$(adb shell pidof "$PKG")" ]; check $? "abre un enlace sin cerrarse"
terminar
