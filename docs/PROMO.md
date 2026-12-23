> This is a copy of `promo/README.md` from the `promo` branch, where the video code lives (worktree `../AccurateMoneyTracker-promo`). Paths below are inside that branch's `promo/` folder. Update both copies together.

# Making promo videos (the ad and the app tour)

This folder makes two tall videos (1080 x 1920, 30 fps) for YouTube Shorts, Reels and the GitHub page:

| Video | Length | What it is | Code | Script |
|---|---|---|---|---|
| **Ad** | about 33 s | Fast, cinematic: a hook, then the best features as moving scenes | `src/Ad.tsx` | `src/lines.json` |
| **Tour** | about 90 s | Calm "how to use": 13 chapters, real screens, a camera that zooms to what matters | `src/Tour.tsx` | `src/tour.json` |

Everything is made **in code** with [Remotion](https://www.remotion.dev) (React → video), and **rendered on GitHub**,
never on the owner's laptop (it is an office laptop: nothing gets installed there). Voice and music are made by code too,
so there are no rights of others in the video.

---

## 1. Where things are

- Branch **`promo`** holds this folder. Locally it is a git worktree next to the app:
  `C:\Users\HarshalMali\AndroidStudioProjects\AccurateMoneyTracker-promo` (the main folder stays on `master`).
  Make one with `git worktree add ../AccurateMoneyTracker-promo promo`.
- Branch **`promo-render`** gets the finished video. GitHub Actions force-pushes it after every render, with the
  message `Rendered from <short sha>`.
- `.github/workflows/promo.yml` (on `promo`), named "Render the videos", runs on every push that touches
  `promo/**`, or by hand (Actions → Run workflow). A newer push cancels a render still running.
- `promo/out` in the **main** folder holds downloaded results. It is not in Git.

```
promo/
  render.txt        which video to render: "Ad" or "Tour"
  tts.py            the voice (Kokoro, open source), writes the real timings back into the json
  music.py          the music, made in pure Python, follows the voice's timings
  src/index.ts      Remotion entry
  src/Root.tsx      the compositions (Ad, Tour) and fonts (Manrope, Noto Sans Devanagari)
  src/Ad.tsx        the ad's scenes
  src/Tour.tsx      the tour's chapters, lens and camera
  src/parts.tsx     shared look: colours, easing, Words (word-by-word text), Phone, Shot, Touch, backgrounds
  src/ui.tsx        app-like pieces drawn in code (Panel, Chip, Row, MonthGrid, Count, Typed, Bar)
  src/lines.json    the ad's voice script and timings
  src/tour.json     the tour's voice script and timings
  public/screens/   screenshots the ad uses
  public/tour/      full-size screenshots (1080 x 2400) the tour uses
  public/icons/     the app icon in every design (from tools/icons.py)
  thumbs/           the YouTube thumbnail pages (section 7)
```

---

## 2. Render a video (the whole loop)

1. Choose the video: write `Tour` or `Ad` in `promo/render.txt`.
2. Change the script or the code (see 4 and 5).
3. Commit on `promo` (noreply author, Claude co-author line) and push: `git push origin promo`.
4. Wait for the render (the tour takes about 15 minutes, the ad about 8). In Git Bash:
   ```bash
   SHA=$(git rev-parse --short HEAD)
   until git fetch -q origin promo-render && git log -1 --format=%s origin/promo-render | grep -q $SHA; do sleep 30; done
   ```
5. Download what it made into the main folder:
   ```bash
   mkdir -p ../AccurateMoneyTracker/promo/out/tourN
   for f in tour.mp4 sheet.png probe.txt voice-log.txt; do git show origin/promo-render:$f > ../AccurateMoneyTracker/promo/out/tourN/$f; done
   ```
   (For the ad the file is `ad.mp4`.)
6. Check it **before** showing it to the owner:
   - `sheet.png`: 16 stills spread over the video. Look for cut-off text, empty frames, the wrong screen, things
     at the edges.
   - `probe.txt`: the length.
   - `voice-log.txt`: each line's start and end. No two lines may overlap, and the last one must end before the video does.
   - `voices/*.mp3` on `promo-render`: each line alone, for checking how it sounds.
   - We can't listen here: always tell the owner the sound wasn't heard.

What `promo-render` holds: `<video>.mp4`, `sheet.png`, `probe.txt`, `render-log.txt`, `out-types.txt` (TypeScript
errors; the render still runs), `voice-log.txt`, `voices/`.

---

## 3. What the owner liked (keep this)

These came from many rounds of feedback. Keep them, or the next video will be sent back.

- **Not "AI slop".** No plain screenshots sliding in. It needs camera moves, depth, real taps and a product feel.
  The reference was a professional app promo: a camera that moves, big clean type, one accent colour.
- **One accent colour** (teal `#0E8C7E`) on soft pastel or dark backgrounds. Different **sizes** of text, not
  different colours. Font **Manrope** (300–800); Noto Sans Devanagari for Hindi.
- **Voice: Kokoro `am_fenrir`** ("liked Fenrir"), a little deeper (`deepen 0.96`), spoken **phrase by phrase**
  so it sounds less like a machine. Short pauses only ("don't take too much pauses").
- **Ad intro 4–5 s at most**, and engaging: the hook words ("Lists. Spreadsheets. Guesswork.") hit on the beat
  of the voice, then the app starts.
- **Tour: every chapter opens on the whole screen first, then zooms in** to the detail ("on initial view show full
  part without zoom-in then zoom as needed in every part").
- **Only the necessary part** of a screen in close-ups. Crop away things that look broken or unfinished, such as the
  blue "Use my own key" box that the emulator shows (it has too little memory for the AI).
- Real app screens with **made-up sample data**, never the owner's data.
- Show the result as a path plus a short list: what's in it, what was checked, what wasn't (the sound).

---

## 4. The voice and timing (both videos)

The script is a json (`src/lines.json` or `src/tour.json`):

```json
{
  "voice": "am_fenrir", "speed": 1.05, "deepen": 0.96, "seconds": 90,
  "music": { "logo": 0, "cal": 1, "dark": 99, "light": 99, "end": 15 },
  "lines": [
    { "at": 3, "text": "Your home is a calendar.",
      "say": ["Your home is a calendar.", "Every day shows what you spent, darker days cost more,", "and your budget sits right on top."] }
  ]
}
```

- `say`: the phrases that are actually spoken, each with a short breath after it (a longer one after `...` or `?`,
  shorter after `,`). `text` is a short label (the ad also shows it). Without `say`, `text` is spoken.
- `at`: the earliest start in seconds. `tts.py` places each line at `max(at, previous end + 0.15)`, so **lines never
  overlap**. A line may start later than its `at`.
- `speed` per line multiplies the global `speed`. A slower last line sounds like an ending (0.95).
- `tts.py` **writes the real `at`, `end` and `phrases` (start of each phrase) back into the json** inside the CI
  run, and raises `seconds` to the last end + 1.8 s. Scenes, chapters and music all read the json, so they follow
  the voice by themselves. You never have to time things by hand: write the script, render, look at the log.
- Numbers: write them as spoken words ("Two fifty geyser repair"), or Kokoro reads them oddly.
- Voice install on CI (these exact pins; newer ones broke): `torch==2.7.1` (CPU index), `kokoro==0.9.4`,
  `transformers>=4.48,<5`, plus `espeak-ng`. If the voice fails, the video still renders silently and the
  error is in `voice-log.txt`.
- `deepen` lowers the pitch without changing the speed, and adds a little warmth (ffmpeg filters in `tts.py`).
- Other deep voices to try: `am_michael`, `am_onyx`, `bm_george`, `bm_fable`. The first lines are also saved in
  a few voices under `voices/` for comparing.

**Music** (`music.py`, Python only, no samples): soft pads, a piano-like arpeggio, a low pulse, and soft hits where the
story turns. The json's `"music"` map names the line index for each turn: `logo` (hit), `cal` (pulse starts),
`dark`/`light` (the dark scene; 99 = none), `end` (final hit). Remotion plays it at 0.5 and ducks it to 0.22
while the voice speaks.

---

## 5a. Making a tour (`src/Tour.tsx`)

Layout on the 1080 x 1920 canvas: a header at the top ("04 / 13", title, subtitle), the **lens** in the middle
(a floating rounded card, 900 x 1120, top at 560) that shows part of a real screen, a dark **note chip** under it, and
progress dots at the bottom. Line 0 is the intro, then one line per chapter, then "Private" and the end card.
Chapter `n` lasts from line `n`'s start to line `n+1`'s.

Each chapter is one entry in `CHAPTERS`:

```ts
4: { title: 'Tell AI', sub: 'Say it in words', keys: [
  { t: 0,    src: 'entries', cx: 540, cy: 1040, w: 1080 },   // where the lens looks at the chapter's start
  { t: 0.45, src: 'entries', cx: 540, cy: 1100, w: 1080 },   // ...glides here by 45 % of the chapter
  { t: 0.85, src: 'entries', cx: 760, cy: 1000, w: 760 }],   // ...and zooms in here
  taps:  [{ t: 0.9, src: 'entries', x: 970, y: 1090 }],      // a ring that presses, in screen pixels
  notes: [{ t: 0.5, text: '3 entries, ready to check', until: 0.8 }] },
```

- **All coordinates are pixels of the screenshot** (1080 x 2400), so you read them straight off the PNG.
- `cx, cy`: the centre the lens looks at. `w`: how many screen pixels wide it shows. The height shown is
  `w * 1120 / 900` (w 1080 → 1344 px tall). Smaller `w` = closer zoom. **Below about 560 it gets blurry.**
- To keep something **out** of a shot, make sure the top edge (`cy - w * 0.622`) is below it. Example: the blue box
  ends at y 340, so with w 1080 the centre must be at least 340 + 672 = 1012.
- `t` is 0..1 of the chapter. Moves between keys are eased. A key with another `src` crossfades to that screen.
- **Whole screen first:** `withOverview` adds it automatically. Each chapter holds the whole screen (with a blurred
  copy filling the sides) for the first 30 % (`FULL = 0.3`), then your keys play in the rest. Taps and notes are moved
  the same way. Don't add your own whole-screen key.
- `notes` say in 2–5 words what to look at. `until` hides them again.
- Taps: put them where a finger really would tap (a button, a chip), and at the moment the voice says it.

**Workflow for a new chapter:** take the screenshot (see 6), put it in `public/tour/<name>.png`, open it, note the
pixel area that matters, write keys, add a voice line at the same index in `tour.json`, render, check the sheet.

## 5b. Making an ad (`src/Ad.tsx`)

The ad is a list of scenes, each a React component that gets its `length` in frames:
`scene(at(i), at(i+1), Calendar)` puts scene `Calendar` from line `i`'s start to line `i+1`'s start.

Building blocks (in `parts.tsx` and `ui.tsx`):
- `Stage`: a 3D tilted phone that slowly turns (the "camera angle" look). `Shot`: a slow push-in.
- `Phone`: a screenshot in a phone frame. `Cutout`: a piece of a screenshot lifted out and enlarged.
- `Touch`: a finger that moves and taps. `Words`: text that comes in word by word, with an accent word.
- `Pastel` / `DarkStudio`: backgrounds. `ui.tsx` draws app parts in code (rows, chips, a month grid, counting
  numbers, typed text, bars) for **simulated features**: the app "working", not a still screenshot.
- The hook beats come from line 0's `phrases`, so the words hit exactly when they are spoken.

Scenes used: OldWay (hook) → Meet (icon) → Calendar → Tell (a typed sentence turns into 3 entries) → Ask → Warn
(budget) → Yours (8 designs, Hindi) → Split → Private → End.

---

## 6. Screenshots from the app

Take them on the **emulator** (`api29`, `-memory 2048`), in the **test app**, with made-up data. In Git Bash:

```bash
export ANDROID_SERIAL=emulator-5554
source tools/device.sh
P=com.androidwalesir.accuratemoneytracker.debug     # without this it opens the real app
start_emulator api29
go; load_sample; go                                 # sample accounts, entries, loans
set_pref design AURORA                              # a design without tapping (NONE = plain)
adb shell settings put global sysui_demo_allowed 1  # clean status bar: 10:00
adb shell am broadcast -a com.android.systemui.demo -e command enter
adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 1000
tapid fab_ai; ask_ai "250 geyser repair, 200 pani puri and 60 sandwich"   # drive the app by test tags
shot entries                                        # saves the screen as a PNG (1080 x 2400)
```

- Test tags are listed in `CLAUDE.md` (master). `tap "<text>"` taps by visible text.
- Light screens look best for a tour. Dark and design screens look best in the ad.
- Instrumented tests clear the test app's data: run `load_sample` again afterwards.
- The emulator keyboard autocorrects ("goa" → "go"). Check the text in each shot.
- Never put the owner's own data (from the Xiaomi) in a promo.

---

## 7. Thumbnails

Made without installing anything: an HTML page (screens, icon, big words) opened in **Edge headless** to take a
picture at the right size. The pages are `thumbs/thumb.html` (wide) and `thumbs/portrait.html`; they use the
pictures in `public/`. Edit the words or pictures in the page, then (PowerShell, from `promo/thumbs`):

```
& "C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe" --headless --disable-gpu --hide-scrollbars --virtual-time-budget=8000 --window-size=1280,720 --screenshot="$PWD\wide.png" "$PWD\thumb.html"
& "C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe" --headless --disable-gpu --hide-scrollbars --virtual-time-budget=8000 --window-size=1080,1920 --screenshot="$PWD\portrait.png" "$PWD\portrait.html"
```

`--virtual-time-budget` gives the web font time to load; without it the words are missing. Wide is 1280 x 720 and portrait 1080 x 1920. Use little text (3–5 words), the app's real UI, one accent colour and
lots of space. Results are kept in `promo/out/youtube-thumbnail*.png` (main folder).

---

## 8. Problems seen before

| Problem | Fix |
|---|---|
| Voice failed: `torch.jit.script` missing / transformers 5 needs newer torch | Keep the pins in section 4 |
| Lines spoke over each other | `tts.py` places them one after another and writes the times back; don't remove that |
| Scenes didn't match the voice | Scenes must read `at`/`end` from the json, never fixed seconds |
| Video too long | Shorter `say` phrases, higher `speed`; `seconds` follows the voice |
| A close-up showed a broken-looking part | Move `cy` or lower `w` (section 5a) |
| Close-up blurry | `w` under ~560 is more than 2x zoom; use a `_hi` screenshot or zoom less |
| Render didn't start | It only runs on changes in `promo/**` or the workflow; or run it by hand in Actions |
