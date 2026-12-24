#!/bin/bash
# Runs inside the Android emulator job: installs Swallow, photographs its screens and makes a
# real download (with a part cut out) from the small video the build machine serves on 10.0.2.2.
set -x
PKG=com.guilherme.hermes
mkdir -p shots
adb install -r app/build/outputs/apk/release/app-release.apk > shots/install.txt 2>&1
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
adb shell settings put global window_animation_scale 0
shot() { adb exec-out screencap -p > "shots/$1.png"; }
open_demo() { adb shell am force-stop $PKG; sleep 1; adb shell am start -n $PKG/.MainActivity --es demo "$1"; sleep "${2:-9}"; }

open_demo preview 14; shot 1-trecho
adb shell input swipe 540 1900 540 700 500; sleep 2; shot 2-trecho-embaixo
open_demo big; adb shell input swipe 540 1900 540 700 500; sleep 2; shot 3-nao-cabe
open_demo reading; shot 4-lendo
open_demo list; shot 5-lista
adb shell input swipe 540 1900 540 600 500; sleep 2; shot 6-lista-embaixo

# real: a link shared from another app is read by yt-dlp on the phone
URL="http://10.0.2.2:8765/Video%20de%20teste.mp4"
adb shell am force-stop $PKG; sleep 1
adb shell am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "$URL" -n $PKG/.MainActivity
sleep 45; shot 7-link-real

# real: download 0:02–0:05 of it (cut on the phone, H.264), as if WhatsApp were on
adb shell am force-stop $PKG; sleep 1
adb shell "am start -n $PKG/.MainActivity --es test_url '$URL' --es test_choice 'v2|Video|720|Mp3|false|2.0|5.0|true'"
for i in $(seq 1 40); do
  sleep 5
  adb shell content query --uri content://media/external/video/media --projection _display_name:_size:duration:relative_path > shots/videos.txt 2>&1
  grep -q "Swallow" shots/videos.txt && break
done
sleep 3; shot 8-baixado
cat shots/videos.txt
# the part asked was 0:02–0:05: the saved video must last about 3 s
D=$(grep -o "duration=[0-9]*" shots/videos.txt | head -1 | cut -d= -f2)
echo "duração do trecho: ${D} ms" | tee shots/trecho.txt
if [ -n "$D" ] && [ "$D" -ge 2700 ] && [ "$D" -le 3300 ]; then echo OK >> shots/trecho.txt; else echo ERRADO >> shots/trecho.txt; fi
adb logcat -d -s Swallow:* AndroidRuntime:E > shots/logcat.txt || true
exit 0
