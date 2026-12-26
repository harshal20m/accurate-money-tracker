# Testing on emulators and phones

## The devices
| Device | What it is for |
|---|---|
| AVD `api29` (Android 10, 1080x2400) | The usual one: the oldest supported Android. Instrumented tests, rehearsals, pictures. |
| AVD `api37` (Android 17) | The newest: permissions, notifications, back gesture, wallpaper colours. |
| The owner's Xiaomi (Android 17, 12 GB RAM, wireless debugging) | Only when they ask, see below. The one place where the AI's speed and memory use are real. |

Run **one emulator at a time** with 2 GB (`-memory 2048`): this PC has little free memory. They have no Google account, and with 2 GB the app calls them too small for an AI model; a model put in with `load_model` still runs.

## Driving the app
```
source tools/device.sh           # emulator only, unless ANDROID_SERIAL says otherwise
start_emulator api29
P=$APP.debug                     # the test app; without it the real package
./gradlew assembleGithubDebug && "$ADB" install -r app/build/outputs/apk/github/debug/app-github-debug.apk
go; load_sample; go              # made-up accounts, entries and loans (tools/sample/demo.db)
tapid fab_ai; ask_ai "lent 500 to Raj"; texts; shot lent      # build/device/lent.png
stop_emulator
```
`python tools/sample/many-entries.py` makes a database with 5000 more entries. `one-year.py` makes a whole 2026 (the year story), `card.py` after it a credit card with a bill. Test tags are listed in `CLAUDE.md`.

What cost time before:
- Start the emulator as its own background task: a script with a time limit takes it down when it ends.
- `api37` has no root, so `load_sample` and `set_pref` fail there: write the files with `run-as` (test app only). Its launcher adds a widget with a tap on it and then "Add".
- Large text on a small phone: `settings put system font_scale 1.3` and `wm density 480` (360 dp wide); back with `1.0` and `wm density reset`. Dark: `cmd uimode night yes`. Sideways on Android 17: `wm user-rotation lock 1`.
- Closing the app behind a file picker: `am kill <package>`, repeated until `pidof` finds nothing (Android 17 only does it once the app is idle).
- Floating buttons and icons have their name in the content description: `_tap content-desc "Add account"`.
- `cmd locale set-app-locales <package> --user 0 --locales mr` changes the language like the phone's own settings (Android 13 and up).
- The phone's own language on `api29`: `settings put system system_locales bn-IN`, wait 4 seconds until it's stored, then `stop` and `start`; `en-US` sets it back. Several work too: `gu-IN,hi-IN,en-IN` must give Hindi. The app's region alone: `set_pref region ES` (decimal comma), `NP` (day first although Android has no English for it).
- The keyboard autocorrects typed text ("lent" became "let"): `keyboard off` first, `keyboard on` before instrumented tests.
- The sample data is an old database version on purpose, so every start also tests the migrations. Its dates are around 20 December 2026: set the emulator's date near that, or this month looks empty.
- `say` types only while the app is in front (`front`): after one `back` too many the words would land in the launcher's web search.
- Toasts go after 4 to 6 seconds, and reading the screen waits until it is still: tap Undo by coordinates.
- A new day while the app is open: `"$ADB" root`, `settings put global auto_time 0`, then `"$ADB" shell "date 122523592026.40"` (MMDDhhmmYYYY.ss) and half a minute of patience. Set the clock back afterwards.
- While Gradle compiles, the emulator can show a black app for ten seconds. That's the PC, not the app.
- Regular expressions differ between a PC and Android 10. Try text features on `api29`, not only in unit tests.
- Crashes that only happen in release builds come from R8: `tools/rehearse.sh` tries the signed one.

## The owner's phone
- Ask first, or act on their request. `tools/phone.sh` updates; it never uninstalls or clears.
- Try new things in the **test app** ("Test Money Tracker", orange icon, own data). The real app gets approved releases only.
- When tapping through the test app there, check before every tap that it is in front, answer No to questions or undo what was added, and don't read anything else on the phone.

## The AI model on the PC
The same runtime exists for Python (`pip install litert-lm-api==0.21.0` in a virtual environment; import `litert_lm`), so prompts can be measured without a phone. Models: `release/models/` (not in Git); the addresses and checksums are in `ai/LocalModel.kt`. Rebuild the prompt from `RequestExamples.kt` and `ToolRequest.kt` and compare with the version before, on messages that aren't among the examples. Results so far are in `CLAUDE.md`.
