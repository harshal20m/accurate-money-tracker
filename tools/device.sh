# Helpers for driving the app on an EMULATOR over adb (Git Bash). Use: source tools/device.sh
# Everything goes to $ANDROID_SERIAL, an emulator unless set otherwise: a personal phone may be attached too.
# Needs python on the PATH. Pictures go to build/device/.
export MSYS_NO_PATHCONV=1
export ANDROID_SERIAL=${ANDROID_SERIAL:-emulator-5554}
ROOT="$(git rev-parse --show-toplevel)"
ADB="$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe"
OUT="$ROOT/build/device"; mkdir -p "$OUT"
APP=com.androidwalesir.accuratemoneytracker   # add .debug for the test app: P=$APP.debug
P=${P:-$APP}

start_emulator(){ # start_emulator [api29|api37]; returns when it has booted
  "$LOCALAPPDATA/Android/Sdk/emulator/emulator.exe" -avd "${1:-api29}" -no-window -no-snapshot -no-audio -memory 2048 > "$OUT/emulator.log" 2>&1 &
  wait_boot; }
wait_boot(){ local i; for i in $(seq 1 90); do [ "$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && return 0; sleep 2; done; echo "emulator did not boot"; return 1; }
stop_emulator(){ "$ADB" emu kill >/dev/null 2>&1; }

go(){ "$ADB" shell monkey -p "$P" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep "${1:-5}"; }
stop_app(){ "$ADB" shell am force-stop "$P"; }
back(){ "$ADB" shell input keyevent KEYCODE_BACK; sleep 1; }
shot(){ "$ADB" exec-out screencap -p > "$OUT/$1.png"; }
dump(){ "$ADB" shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; "$ADB" shell cat /sdcard/u.xml; }
texts(){ dump | python -X utf8 -c "import sys,re,html; print(' | '.join(html.unescape(t) for t in re.findall(r'text=\"([^\"]+)\"',sys.stdin.read())))" | tr -d '\r'; }
has(){ dump | grep -q "resource-id=\"$1\""; }
_at(){ dump | python -X utf8 -c "
import sys,re,html
a,v,i=sys.argv[1],sys.argv[2],int(sys.argv[3])
m=[n for n in re.findall(r'<node[^>]*>',sys.stdin.read()) if html.unescape((re.search(a+r'=\"([^\"]*)\"',n) or [0,''])[1])==v]
if len(m)>i:
    b=list(map(int,re.findall(r'\d+',re.search(r'bounds=\"([^\"]+)\"',m[i])[1]))); print((b[0]+b[2])//2,(b[1]+b[3])//2)" "$1" "$2" "${3:-0}" | tr -d '\r'; }
_tap(){ local c; c=$(_at "$1" "$2" "$3"); [ -z "$c" ] && { echo "not found: $2"; return 1; }; "$ADB" shell input tap $c; sleep 1; }
tap(){ _tap text "$1" "$2"; }            # by visible text
tapid(){ _tap resource-id "$1" "$2"; }   # by Compose test tag (they are listed in CLAUDE.md); 2nd argument: which match
scroll_to(){ local i; for i in $(seq 1 12); do has "$1" && return 0; "$ADB" shell input swipe 540 1900 540 700 200; sleep 0.5; done; echo "not found: $1"; return 1; }
# The on-screen keyboard autocorrects typed text; switched off, text arrives as written. Instrumented tests need it back on.
keyboard(){ local k; for k in $("$ADB" shell ime list $([ "$1" = on ] && echo -a) -s | tr -d '\r'); do "$ADB" shell ime $([ "$1" = on ] && echo enable || echo disable) "$k" >/dev/null; done; }
front(){ "$ADB" shell dumpsys activity activities | grep -i -m1 resumedactivity | grep -q "$P/"; }
# Types only into the app: after one "back" too many the words would land in the launcher's web search.
say(){ front || { echo "not typed, the app isn't in front"; return 1; }; "$ADB" shell "input text '$(echo "$1" | sed 's/ /%s/g')'"; sleep 0.5; }
ask_ai(){ tapid smart_input; say "$1"; tapid smart_understand; }   # on the Tell AI screen
crashes(){ "$ADB" logcat -b crash -d | grep -E "FATAL|>>> $P" -A3 | head -8; }

# Puts sample data (made up) into the installed app: load_sample [database]. The app must have been opened once.
load_sample(){
  local db="${1:-$ROOT/tools/sample/demo.db}" d="/data/data/$P" u
  "$ADB" root >/dev/null; sleep 2; stop_app; u=$("$ADB" shell stat -c %u "$d" | tr -d '\r')
  "$ADB" push "$(cygpath -m "$db")" /data/local/tmp/d.db >/dev/null; "$ADB" push "$(cygpath -m "$ROOT/tools/sample/prefs.bin")" /data/local/tmp/p.bin >/dev/null
  "$ADB" shell "rm -f $d/databases/money.db*; mkdir -p $d/databases $d/files/datastore; cat /data/local/tmp/d.db > $d/databases/money.db; cat /data/local/tmp/p.bin > $d/files/datastore/user_prefs.preferences_pb; rm -f /data/local/tmp/d.db /data/local/tmp/p.bin; chown -R $u:$u $d/databases $d/files; restorecon -R $d"; }
# Puts the downloaded AI model in: load_model release/models/qwen3.5-0.8b.litertlm (its setting is on in the sample data).
load_model(){
  local d="/data/data/$P" u; "$ADB" root >/dev/null; sleep 2; u=$("$ADB" shell stat -c %u "$d" | tr -d '\r')
  "$ADB" push "$(cygpath -m "$1")" /data/local/tmp/m.bin >/dev/null
  "$ADB" shell "mkdir -p $d/files/models; cat /data/local/tmp/m.bin > $d/files/models/$(basename "$1"); rm -f /data/local/tmp/m.bin; chown -R $u:$u $d/files; restorecon -R $d"; }
# Sets a text setting without tapping through the app: set_pref design AURORA (closes the app).
set_pref(){
  local f="/data/data/$P/files/datastore/user_prefs.preferences_pb" u; "$ADB" root >/dev/null; stop_app; u=$("$ADB" shell stat -c %u "/data/data/$P" | tr -d '\r')
  "$ADB" exec-out cat "$f" > "$OUT/prefs.bin"
  # A later entry for the same name replaces the earlier one.
  python -c "
import sys
k,v,f=sys.argv[1].encode(),sys.argv[2].encode(),sys.argv[3]; e=b'\x0a'+bytes([len(k)])+k+b'\x12'+bytes([len(v)+2])+b'\x2a'+bytes([len(v)])+v
open(f,'ab').write(b'\x0a'+bytes([len(e)])+e)" "$1" "$2" "$(cygpath -m "$OUT/prefs.bin")"
  "$ADB" push "$(cygpath -m "$OUT/prefs.bin")" /data/local/tmp/p.bin >/dev/null 2>&1; "$ADB" shell "cat /data/local/tmp/p.bin > $f; rm /data/local/tmp/p.bin; chown $u:$u $f; restorecon $f" >/dev/null 2>&1; }
