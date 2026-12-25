#!/usr/bin/env bash
# Tries an update on the emulator before anyone gets it: the old version with sample data, then the new one on top.
#   tools/rehearse.sh release/0.2.8/app-github-release.apk release/0.2.9/app-github-release.apk [release/models/qwen3.5-0.8b.litertlm]
# The home screen's amounts must be the same before and after. With a model it also sends the AI a message, which has
# to be done in a release build (R8 broke that once).
cd "$(git rev-parse --show-toplevel)"; source tools/device.sh; P=$APP
[ -f "$1" ] && [ -f "$2" ] || { echo "usage: tools/rehearse.sh old.apk new.apk [model]"; exit 1; }
"$ADB" get-state >/dev/null 2>&1 || start_emulator api29
wait_boot || exit 1
"$ADB" root >/dev/null; sleep 2; "$ADB" uninstall $P >/dev/null 2>&1; "$ADB" logcat -b crash -c
amounts(){ texts | tr '|' '\n' | grep -E '₹|[$]|€' | tr -d '\n'; }
version(){ "$ADB" shell dumpsys package $P | grep -m1 versionName | tr -d ' \r'; }
"$ADB" install -r "$1" | tail -1; go 5; load_sample; [ -n "$3" ] && load_model "$3"
go 7; BEFORE=$(amounts); echo "$(version): $BEFORE"
"$ADB" install -r "$2" | tail -1; go 8; AFTER=$(amounts); echo "$(version): $AFTER"
if [ -n "$BEFORE" ] && [ "$BEFORE" = "$AFTER" ]; then echo "SAME AMOUNTS"; else echo "AMOUNTS DIFFER: look before releasing"; fi
if [ -n "$3" ]; then keyboard off; tapid fab_ai; ask_ai "sameer needed money so i gave 800"; for i in $(seq 1 25); do has chat_yes && break; sleep 2; done; has chat_yes && echo "AI ANSWERS" || echo "NO ANSWER FROM THE AI: look"; shot rehearse; keyboard on; fi
C=$(crashes); [ -z "$C" ] && echo "NO CRASH" || echo "CRASHED: $C"
