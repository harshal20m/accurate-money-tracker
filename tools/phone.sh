#!/usr/bin/env bash
# The owner's own phone (wireless debugging). Run it only when they ask for it.
#   tools/phone.sh status        what is installed; changes nothing
#   tools/phone.sh test          the debug build as "Test Money Tracker", next to the real app
#   tools/phone.sh play 0.2.9    the signed Play version over the real app; the data stays
# It only ever updates (install -r). Never uninstall or clear the real app: its data exists nowhere else.
export MSYS_NO_PATHCONV=1
cd "$(git rev-parse --show-toplevel)"
ADB="$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe"; APP=com.androidwalesir.accuratemoneytracker
D=$("$ADB" devices | tr -d '\r' | awk '$2=="device" && $1 !~ /^emulator/{print $1; exit}')
[ -z "$D" ] && { echo "no phone connected: turn on wireless debugging and connect it in Android Studio"; exit 1; }
version(){ "$ADB" -s "$D" shell dumpsys package $1 | grep -m1 versionName | tr -d ' \r'; }
started(){ "$ADB" -s "$D" shell am start -n $1/$APP.MainActivity >/dev/null 2>&1; sleep 6; echo "running: $("$ADB" -s "$D" shell pidof $1)"; "$ADB" -s "$D" shell dumpsys activity exit-info $1 | grep -m1 "reason="; }
case $1 in
  status) echo "real app: $(version $APP)"; echo "test app: $(version $APP.debug)";;
  test) "$ADB" -s "$D" install -r app/build/outputs/apk/github/debug/app-github-debug.apk | tail -1; started $APP.debug;;
  play) A=release/$2/app-play-release.apk; [ -f "$A" ] || { echo "no $A: run tools/build-release.sh $2"; exit 1; }
        echo "before: $(version $APP)"; "$ADB" -s "$D" install -r "$A" | tail -1; echo "now:    $(version $APP)"; started $APP;;
  *) echo "status, test or play X.Y.Z"; exit 1;;
esac
