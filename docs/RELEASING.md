# Releasing

Two separate things. Do only the one that was asked for:

- **GitHub release**: `app-github-release.apk`, for people who download it. The owner publishes it in the browser.
- **The owner's phone**: the **Play** version (`app-play-release.apk`) over their real app.

Both are signed with the project key (see "Release signing" in `CLAUDE.md`), so an update keeps the data. Run everything in Git Bash from the project folder.

## Before
1. The checks pass for the **test app** (GitHub debug build), and the work is committed. The owner wants testing there only, not in all three editions (2026-12-26):
   ```
   ./gradlew testGithubDebugUnitTest lintGithubDebug
   ```
2. The owner has said yes to this release. Trying something on the phone, or "looks good", isn't a yes to publishing.

## Build
```
tools/build-release.sh 0.2.9            # raises versionCode and versionName, builds, checks the signature (5 to 11 min)
# only when the owner asks, or agrees because R8 or the AI runtime changed:
tools/rehearse.sh release/0.2.8/app-github-release.apk release/0.2.9/app-github-release.apk release/models/qwen3.5-0.8b.litertlm
```
A rehearsal must say `SAME AMOUNTS`, `AI ANSWERS` and `NO CRASH`. The old APK is the one people have now; if `release/` lacks it, download it from GitHub's release page.

## GitHub
1. Add big new features to `README.md`.
2. Commit, tag and push:
   ```
   git commit -m "Version 0.2.9" -- app/build.gradle.kts README.md
   git tag -a v0.2.9 -m "Version 0.2.9"
   git push origin master v0.2.9
   ```
3. Write the news as "- " lines in a file (the app shows them as what's new; name everything since the last **GitHub** release), then `python tools/release-page.py 0.2.9 notes.md` (`--play` when the owner also uploads the Play APK; the app's own update always takes the one with "github" in its name).
4. The owner drags `release/0.2.9/app-github-release.apk` into "Attach binaries" and clicks "Publish release". There is no `gh` CLI here.
5. Check it afterwards. The `digest` must be the SHA-256 of our file:
   ```
   curl -s https://api.github.com/repos/harshal20m/accurate-money-tracker/releases/latest
   ```
Apps from 0.2.2 on then show the update by themselves.

## The owner's phone
```
tools/phone.sh status
tools/phone.sh play 0.2.9      # the real app
tools/phone.sh test            # the test app, for trying things before a release
```
Give a build for the phone its own version number, even without a GitHub release (0.2.7 was one), so About tells which one is installed.

## Rules
- Never bypass the secret scanner on commits (`--no-verify`), and never commit or print the keystore, `signing.properties` or passwords.
- Commit with explicit paths, not `git add .`: `.idea/` changes are the owner's. Commits use the GitHub noreply address.
- Never publish a build that fell back to the debug key; `build-release.sh` stops then.
- The Play Store isn't set up yet. It needs an AAB (`./gradlew bundlePlayRelease`), the listing, and later the SMS declaration.

## History
| Version | Date | GitHub | Main news |
|---|---|---|---|
| 0.2.15 | 2026-12-26 | yes, with the Play APK | Month forecast, subscriptions, asking a friend with a QR code, favourites, Quick Settings buttons |
| 0.2.14 | 2026-12-26 | yes, with the Play APK | Your year in money, card bills, correcting a balance |
| 0.2.13 | 2026-12-26 | yes, with the Play APK | Settings in nine topics, with search and suggestions |
| 0.2.12 | 2026-12-25 | yes, with the Play APK | Five designs, 2x1 widgets, widgets on time at midnight, search |
| 0.2.11 | 2026-12-23 | yes | Savings goals, voice input, crash reports, more in Tell AI |
| 0.2.10 | 2026-12-21 | yes | New icon, new pop-ups, automatic conversion |
| 0.2.9 | 2026-12-21 | yes | Eight designs, Hindi and Marathi, better widgets |
| 0.2.8 | 2026-12-21 | yes | Clear data, 2x2 widget, payee in Tell AI |
| 0.2.7 | 2026-12-21 | no, phone only | A card per month in accounts |
| 0.2.6 | 2026-12-20 | yes | Tell AI sets things up, reminders behind a bell |
| 0.2.5 | 2026-12-20 | yes | Split with friends, new Lending screen |
