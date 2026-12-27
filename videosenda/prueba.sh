#!/usr/bin/env bash
# Instala la app en el emulador, la abre y comprueba que no se cierre.
set -u
mkdir -p capturas
APK=$(ls app/build/outputs/apk/continuous/*.apk)
AAPT=$(ls "$ANDROID_HOME"/build-tools/*/aapt2 | sort -V | tail -1)
PKG=$("$AAPT" dump packagename "$APK")
"$AAPT" dump badging "$APK" | grep -E "^package|^application:"
MAL=0
check() { if [ "$1" = 0 ]; then echo "CHECK BIEN $2"; else echo "CHECK MAL $2"; MAL=1; fi; }

adb install -r "$APK"; check $? "instalar"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS
adb logcat -c
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1
sleep 25
adb exec-out screencap -p > capturas/1-inicio.png
[ -n "$(adb shell pidof "$PKG")" ]; check $? "sigue abierta"
adb shell am start -a android.intent.action.VIEW -d "https://www.youtube.com/watch?v=jNQXAC9IVRw" -p "$PKG"
sleep 25
adb exec-out screencap -p > capturas/2-video.png
[ -n "$(adb shell pidof "$PKG")" ]; check $? "abre un enlace sin cerrarse"
adb logcat -d > capturas/registro.txt
! grep -A3 "FATAL EXCEPTION" capturas/registro.txt | grep -q "$PKG"; check $? "sin cierres"
# Las capturas también van al registro, reducidas, para poder verlas sin descargar nada
for f in capturas/*.png; do
  python3 -m pip -q install pillow >/dev/null 2>&1
  python3 -c "import sys; from PIL import Image; i=Image.open(sys.argv[1]).convert('RGB'); i.thumbnail((540, 1200)); i.save(sys.argv[2], quality=70)" "$f" "${f%.png}.jpg" \
    && base64 -w 4000 "${f%.png}.jpg" | sed "s|^|IMG $(basename "$f" .png) |"
done
exit $MAL
