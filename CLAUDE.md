# Accurate Money Tracker: working notes

Calendar-first personal expense tracker. Kotlin, Jetpack Compose, Material 3 Expressive, all in a single `:app` module.
The product spec is `theorder.md` and the approved Phase 0 plan is `PLAN.md`. Work goes in phases: finish one, then stop and report.

## Status
- Phase 0 (plan): done.
- Phase 1 (foundation): done. Covers project setup, theme, the money/currency/locale layer, Room v1, onboarding with the checklist, accounts and categories CRUD, and Settings.
- Phase 2 (core tracking): done. Covers the calendar home (month/week), day sheet, add/edit sheet with keypad, transfers (incl. cross-currency), soft delete with Undo, search with filters, account detail (two-pane on expanded width), and the "Add expense" launcher shortcut.
- Phase 3 (insights): done. Covers charts (Insights → Charts), budgets with alerts and rollover, recurring rules (auto-create or remind), weekly/monthly reports with CSV/PDF export, learned merchant→category, optional ECB reference rates, the calendar budget ring and converted net worth.
- Phase 4 (life features): done. Covers projects, lending/borrowing, habits, three Glance widgets, Reminders/Lending notification channels, app lock, hide amounts, block screenshots, and encrypted local backup/restore.
- Phase 5 (auto-detection): done. Covers the message parser (per-bank rules + generic fallback), notification listener (both flavors), SMS receiver (`foss` only), the Review inbox, notification Add/Edit/Ignore, dedupe, and Detection settings. DB is now version 2.
- Phase 6 (statement import + AI engine): done. Covers CSV/XLSX/PDF import (password PDFs) with bank templates, column mapping saved as templates, reconciliation, dedupe, preview and undoable batches; the AI engine (rules first, then a downloadable Qwen model through LiteRT-LM, or the user's own API key) behind the AI assistant screen. DB is now version 3.
- Savings goals (after Phase 7): DB is now version 9.
- Phase 7 (cloud backup, `play` only): done. Covers scheduled encrypted backups to the Google Drive app data folder (daily/weekly, Wi-Fi only option, 5 kept), Back up now, restore from a list of Drive backups, and a foss build without it. No DB change (still version 3).
- All phases in `theorder.md` are done.

## How we work (read these first)
- **Releasing** (GitHub, and the Play version on the owner's phone): `docs/RELEASING.md`, scripts `tools/build-release.sh`, `rehearse.sh`, `release-page.py`, `phone.sh`. Add a line to its history with each release.
- **Trying things** on the two emulators and the Xiaomi: `docs/TESTING.md`, helpers in `tools/device.sh`.
- **Promo videos** (the ad, the app tour, YouTube thumbnails): on branch `promo` (worktree `../AccurateMoneyTracker-promo`), rendered by GitHub Actions into branch `promo-render`. Full how-to and the owner's likes: `docs/PROMO.md` (a copy of `promo/README.md` on that branch; keep both the same). Downloads go to `promo/out` here (not in Git).
- A feature: build → tests → look at it on `api29` → test app on the phone → full checks → commit → tell the owner in simple words. Release only after their yes.

## Commands (Windows; use Git Bash or PowerShell)
```
./gradlew assemblePlayDebug assembleFossDebug          # build
./gradlew testPlayDebugUnitTest testFossDebugUnitTest  # JVM + Robolectric unit tests
./gradlew connectedPlayDebugAndroidTest                # instrumented (needs a running emulator)
./gradlew lintPlayDebug
./gradlew installPlayRelease                           # R8 build, signed with the upload key (see Release signing)
```
- Emulators are the AVDs `api29` (Android 10) and `api37` (Android 17).
- Start one with `$LOCALAPPDATA/Android/Sdk/emulator/emulator.exe -avd api29 -no-window -no-snapshot`.
- In Git Bash, `adb shell` paths need `MSYS_NO_PATHCONV=1`.
- **Always set `ANDROID_SERIAL=emulator-5554`** before `install*`/`connected*` tasks or adb: a personal phone may be attached over wireless ADB.
- The SDK uses the new `android` CLI (`cmdline-tools/latest/bin/android.exe sdk install <path/with/slashes>`). `sdkmanager` is deprecated.

## Toolchain (versions in gradle/libs.versions.toml)
- AGP 9.5.3 has Kotlin built in, so there's no `kotlin-android` plugin.
- Kotlin is 2.4.10. It's forced by AndroidX/serialization, which ship 2.4 metadata. The compose and serialization plugins follow this version.
- KSP 2.3.x (KSP2) handles Hilt and Room. We don't use kapt.
- compileSdk is `release(37) { minorApiLevel = 2 }`, because Compose 1.13 needs API 37.1 or newer. targetSdk is 37 and minSdk is 29.
- Compose BOM 2026.12.00 (material3 1.5).
- **R8: don't use `optimization.packageScope`.** Partial-scope optimisation crashed the release build at launch (IllegalAccessError in kotlin.sequences), so we run whole-app R8.
- Robolectric runs at sdk=35 (`src/test/resources/robolectric.properties`).

## Conventions
- **Money**: `Money(minor: Long, currency: CurrencyCode)`. Never use Double or Float. Mixing currencies throws `CurrencyMismatchException`, and overflow throws.
  - Format money only with `MoneyFormatter` (ICU), never by hand.
  - Parse user input with `AmountParser`. Evaluate the keypad with `KeypadExpression`.
  - Fill an amount field with `MoneyFormatter.forEditing` (view models: `context.moneyFormatter(region)`), never `toPlainString()`: with a decimal comma "1.234" dinars would be read back as 1234.
- **Locales**: formatting uses `LocalFormatting.current`, which combines the UI language with the user's chosen region, so English plus India gives 1,00,000.
- **Dates**: a transaction stores `dateTime` (UTC millis) plus `zoneId` plus `localDate` (an Int in yyyyMMdd form, from `DayKey`). Calendar and day grouping always use `localDate`.
  - Today in composables is `LocalToday.current` (`ui/components/Today.kt`): it changes at midnight and on return to the app. A remembered `LocalDate.now()` stays on yesterday, and new entries got the wrong day.
  - Write dates with `localizedDate` / `localizedDateTime` (`core/locale/RegionalEnglish.kt`), never `DateTimeFormatter.ofLocalizedDate`: Android has English for about 100 regions and writes it like in the US elsewhere, so 3 December was "12/3/26" in Nepal or Saudi Arabia, and a statement's 03/12 became March (`isDayFirst`). For amounts there, `MoneyFormatter` takes the signs and grouping of the language spoken in the region.
  - The only date picker is `DatePickDialog`: Material's own knows the app's language but not the region, so with "English" chosen typing 03/12 meant March.
  - A date or choice held by a dialog is `rememberSaveable`. With `remember` the payback date silently went back to today when the phone was turned.
  - Month periods honour `monthStartDay`, which is limited to 1–28 (`Periods`).
- **Database**: Room schemas are exported to `app/schemas/`.
  - Every version bump needs an entry in `Migrations.ALL` and a step in `androidTest/.../MigrationTest`.
  - Never use destructive fallback.
  - Enums are stored by name, so don't rename enum constants.
- **Delete rules**: accounts and categories that are used (`useCount`: entries, recurring payments, for categories also habits) can only be archived, not deleted. A category in use keeps its type.
- **Default categories**:
  - Default categories carry a `nameResKey` that maps to a string through `CategoryNames.kt`. It's an explicit map, not `getIdentifier`, so R8 keeps the strings.
  - The key is cleared when the user renames the category.
- **Icons**: category and account icons are emoji strings, so there's no icon library. Navigation icons come from material-icons-core plus two vector drawables.
- **Strings**: all user-facing strings go in `res/values/strings.xml`. `generateLocaleConfig` is on.
  - Per-app language goes through `AppLanguage`, which wraps AppCompatDelegate and uses the `autoStoreLocales` service for API 29–32.
  - Languages: English, Hindi, Marathi. Add one with `values-xx` and its tag in `AppLanguage.supported`; `docs/TRANSLATING.md` tells others how (linked in the language picker, `language_more`). The build keeps only the languages with a `values-xx` folder (`localeFilters`), also of the libraries' texts. `MissingTranslation` lint is off: missing texts show in English.
  - On a phone in any other language everything is English (`textLocale`): texts, months, digits, the date picker. Without that, Bengali phones showed "৫০.০০₹" and "ডিসেম্বর" between English buttons.
  - A new text needs Hindi and Marathi (`LanguagesTest`), **except** what the app says in Tell AI (`chat_`, `fact_`, `tips_`, `make_`, `made_`, `ask_`, `freq_`): the user wants the AI left as it was, so its prompts, rules and replies stay in English. A model that knows the language answers in it by itself.
  - Only words change, never numbers (user's wish): digits 0-9, lakh grouping and K/L/Cr in every language. `textLocale` and `formattingLocale` see to the digits; Marathi also needs Hindi's pattern for the grouping (`MoneyFormatter`). `LanguagesTest` checks every language offered.
  - Outside activities take texts from `context.inAppLanguage()` (notifications, widgets, workers), or Android 10 to 12 use the phone's language.
  - Button names quoted in a text must match the button in that language. Line breaks in strings.xml are `\n`; real ones become spaces.
- **Architecture**: single activity (`AppCompatActivity`, needed for per-app locales on older APIs).
  - Each screen has a Hilt ViewModel that exposes a `StateFlow` UiState.
  - Android may close the app behind a file picker or another app's screen. What the result needs (the import's account, the report's period) lives in `SavedStateHandle` as plain values, and the callback waits until the data is read. A password isn't saved: `BackupError.INTERRUPTED` says so and `BackupManager.removeIfEmpty` takes the empty file away. Try it with `am kill <pkg>` while the picker is open.
  - Navigation uses type-safe routes in `ui/navigation/Routes.kt`, where `id = 0` means "new".
  - `NavigationSuiteScaffold` gives a bottom bar on phones and a rail on tablets. Never lock orientation.
- **Setup checklist**: items are `SetupItem` values. Only show items whose feature exists, and add an item in the phase that builds the feature.
- **Flavors**: `play`, `foss` and `github`. `github` is for APK downloads: no notification access or SMS (Play Protect blocks those outside Play), no Drive, same package as `play`. `BuildConfig.DETECTION` is false there: hide everything about bank messages behind it (`SetupItem.available`, `TourStep.available`). `foss` adds the `.foss` applicationId suffix. Flavor-specific code goes in `src/play` / `src/foss`.
  - Keep the same class names in both source sets (e.g. `detection/SmsSupport`) so `main` compiles against either.
- **Lint**: in composables, read locale and resources through `LocalConfiguration`/`LocalResources`, not `Locale.getDefault()` or `LocalContext.resources`.
- **Release signing**: release builds use the upload key from `~/.keystores/accuratemoneytracker/signing.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`), or the file named by `AMT_SIGNING_PROPERTIES` (CI).
  - The keystore and properties file stay outside the repo; `.gitignore` also blocks `*.jks`, `*.keystore` and `signing.properties`.
  - Without that file, release builds fall back to the debug key with a Gradle warning. Never publish such a build.
  - Upload key: RSA 4096 PKCS12, alias `upload`, CN "Accurate Money Tracker", valid until 2054. Enrol in Play App Signing so a lost upload key can be reset.
  - Debug builds have their own package (`.debug` suffix, also `.foss.debug`), name ("Test Money Tracker") and orange icon from `src/debug`, so they run next to the signed app with separate data. adb commands for a debug build need the suffixed package; class names don't change.
  - GitHub releases are signed with the project (upload) key: `./gradlew assembleGithubRelease` (user's decision, 2026-12-20). Always the same key, or updates won't install. The APK the user had on their phone before carried their own key, so it needs backup, uninstall, restore once.
  - Commits use the GitHub noreply address (local `user.email`); the global one is the user's Gmail, so check it in a new clone.
  - Play Protect in India blocks APKs opened from chat apps, browsers or file managers when they declare sensitive permissions (seen 2026-12-20 with an APK sent over WhatsApp). Installing from Android Studio worked. For others, use a Play testing track.
  - The project is source-available, not open source (user's wish: no copying or renaming): `LICENSE.md` (PolyForm Strict 1.0.0), `COPYRIGHT.md`, `PRIVACY.md`, `README.md`; short versions in `AboutScreen` (also names the edition and what it may read). Keep `PRIVACY.md` and `privacy_text` true when a feature sends data somewhere new.
  - Raise `versionCode`/`versionName` for builds that go to a phone: Settings → About (`AboutScreen.kt`) shows the version.
  - Debug installs from before 2026-12-20 used the real package with the debug key: a signed build won't install over one until it's uninstalled (back up first).

## Phase 2 structure
- The add/edit sheet (`ui/feature/addtx`) is hosted once in `MainScaffold`, driven by `AddTxViewModel.open(AddRequest)`. Screens get `onOpenTx` / `onDuplicateTx` / `onDeleteTx` lambdas; they never host their own sheet.
- Deletes are soft (`isDeleted`); Undo is in the toast (see Feedback). `LocalSnackbar` is only for export/backup results.
- A plain new entry (`AddTxForm.plainNew`) is mirrored to `SavedStateHandle` as an `AddDraft` on every change, so closing the sheet or process death keeps it; Add restores it (`draft_restored`, `draft_clear`). Only defaults = no draft; saving clears it. Edits, copies, bills and detections aren't drafted.
- New entries start with the last type (`AddRequest.type == null` → `startType`; buttons that name a type pass it; widgets use `ACTION_ADD`), account, category (per type) and payment mode (prefs `last_*`). A remembered category is `categoryPreset`, so a known merchant may still replace it. Payment modes (`pay_<MODE>`) sit outside More. `swipe_hint` shows until the category chips were scrolled once.
- Validation and amount/base/fx math live in `domain/TransactionBuilder` (unit-tested), not in the ViewModel.
- Calendar totals come from one aggregated query per visible month/week (`TransactionDao.observeDayTotals`). They exclude transfers and count foreign entries without a rate as `unconverted`.
- Test tags: `fab_add`, `key_<char>`, `category_chip`, `save_tx`, `day_<yyyyMMdd>`, `day_sheet`, `day_add`, `tx_row`. `testTagsAsResourceId` is on at the root and in both sheets (sheets are separate windows), so UI Automator can find them.
- Instrumented tests run under the Android Test Orchestrator with `clearPackageData`, because Hilt singletons keep DataStore/Room open across tests in one process.

## Phase 3 structure
- Stats: `StatsDao`/`StatsRepository` run one filtered query (`StatRow`, LEFT JOIN categories+projects, no transfers, no deleted, no `excludeFromMonthlyStats` projects). All aggregation is pure Kotlin in `domain/InsightsCalculator`, `BudgetMath`, `Recurrence` (unit-tested).
- "Up/down x%" comes from `InsightsCalculator.change`: a period that isn't over is compared with as many days of the one before, and `Change.soFar` picks the wording ("in the same days").
- Charts use Vico 3.4 (`com.patrykandpatrick.vico.compose.*`, Compose-only, `rememberM3VicoTheme`). Vico has no pie chart, so the category donut is a Canvas (`insights/Charts.kt`).
- Insights is one screen with tabs Charts | Budgets | Reports; the tab is hoisted to `MainScaffold` so notification taps can open Budgets/Reports.
- Background: `work/Workers.kt` (Hilt workers + `WorkScheduler`), logic in `work/BackgroundTasks.kt`. `App` is the `Configuration.Provider`; the WorkManager App Startup initializer is removed in the manifest.
  - `DailyWorker` (daily, and when the app is first opened on a day, also at midnight while it's open: `WorkScheduler.onAppOpened`): recurring catch-up, reminders, budget alerts, period summaries. `catchUp()` runs it at once after saving a rule or a restore. `onAppStart` doesn't: a widget starts the process at midnight, and nobody wants a reminder then.
  - `BudgetCheckWorker`: after each transaction or budget save.
  - `FxRatesWorker`: daily, network-constrained, only while the setting is on. Source: `api.frankfurter.dev` (ECB rates, made for apps, about 30 currencies, no AED); the ECB's own server answers apps with a 503 "Security Check" (seen on the Xiaomi, 2026-12-21) and only stands in. Settings loads them itself (`SettingsViewModel.loadFx`) to show loading, failure and sample rates.
- Notifications: `notification/Notifications.kt` (channels budget/bills/reports). Taps reach `AppActivity` as `LaunchEvent`s (`ACTION_ADD_FROM_RULE`, `ACTION_OPEN_BUDGETS`, `ACTION_OPEN_REPORTS`). POST_NOTIFICATIONS is asked in context (`rememberNotificationPermission`).
- Dedupe state lives in DataStore: `budget_alerts_sent` (`budgetId:periodStart:threshold`), `summaries_sent`.
- Export: `export/Csv.kt` (RFC 4180, BOM, formula-injection guard) and `export/ReportExport.kt` (CSV + `PdfDocument`), written via SAF `CreateDocument`.

## Phase 4 structure
- DAOs: `data/db/dao/LifeDaos.kt` (`ProjectDao`, `LendDao`, `HabitDao`); repositories: `data/repo/LifeRepositories.kt`. Pure logic: `domain/Lending.kt` (`LoanMath`), `domain/Habits.kt` (`HabitEvaluator`).
- Projects: `ui/feature/projects`. The Projects tab appears only once a project exists (`AddTxViewModel.refs.projects`); before that it lives under More. The add sheet preselects the active project whose dates contain the day (`AddRequest.projectId` forces one).
- Loans: linked transactions carry `lendBorrowId`; they move account balances but are left out of stats, budgets, calendar/day-sheet totals and habits. LENT opens with an EXPENSE and settles with INCOME (BORROWED is the reverse). The settled amount is derived from linked transactions; `status` is a synced cache.
- An entry of a loan opened in the add sheet (`AddTxForm.loan`, `LoanLink`) keeps its type and currency and says what it is instead of offering the types (`loan_entry`). Correcting the one that recorded the loan corrects the loan too (`LendRepository.corrected`: amount, date, an equal note).
- Lending lists one card per person and currency (`LoanMath.Open`) with a visible "Settle up" (`person_settle`) for everything at once: `LoanMath.allocate` pays the oldest first; with loans both ways all are settled by the difference. Cards are compact and open with a tap. Settled loans are hidden behind `lending_show_settled` (pref `showSettled`), grouped by person (`LoanMath.settled`); swiping sets `isRemoved` (with Undo) and never touches the payments, because that money really moved. The Lending card in More shows how many people something is open with (`LendingBadgeViewModel`), red when overdue.
- **Split with friends** (`domain/Split.kt`, `ui/components/SplitSheet.kt`, `LendRepository.saveSplit`): the entry is only the user's share, each friend's share a LENT loan with `splitTxId` (a friend paid: one BORROWED loan for the user's share). The loans' opening payments use the entry's account, so its balance moves by the whole bill, or not at all. `TransactionRepository.delete`/`restore` take the shares along and the loan queries hide them meanwhile; a share with a repayment stays. `findSimilar` and the import dedupe compare the whole bill. Only for new expenses; editing changes the own share alone. Tell AI reads the people with `SplitReader` (rules, add a `SplitTest` case per wording). Tags: `chip_split`, `smart_split`, `split_sheet|name|add|known|payer|share|mine|result|done|none`, `loan_ask`.
- Habits: evaluated on the fly from `StatRow`s (no cache). Only MANUAL habits store `habit_checkins`.
- Widgets: `widget/Widgets.kt` (Glance). Data comes from `WidgetData.changes()` (Room invalidation + prefs flow), so an open Glance session refreshes itself; `WidgetWorker` (`WorkScheduler.refreshWidgets()`) covers closed sessions.
- A new day: `NewDayReceiver` (`widget/NewDay.kt`) refreshes the widgets just after midnight with an alarm that doesn't wake the phone, set only while a widget is placed.
- All three wear the app's look (`widget/WidgetLook.kt`): the design's wallpaper as a rounded picture with the `calm` veil, else the theme's colours. `App` refreshes them when the look or region changes, `Widgets.languageChanged` tells open ones about the language. Budget (3x2): month, bar, today and week from 168 dp height. Month (4x4): the app's calendar with `heatColors`, amounts where a cell has room.
- Draw bars as boxes: `LinearProgressIndicator` ignores its colour below Android 12.
- The 2x2 widget shows today in large, week and month below (a line each when there's room) and a round add button. What has room depends on the phone's text size: ask `WidgetData.lines(sp…)` for heights and `width(text, sp)`, never plain dp. Below Android 12 corners come from tinted shapes (`rounded`). RemoteViews can't measure text, so `WidgetData.money(minor, widthDp, sp)` estimates and shortens. The picker's pictures are `widget_<today|budget|heatmap>_preview.png`, cut from screenshots: renew them when the design changes.
- Security: `ui/AppLock.kt` (BiometricPrompt, `BIOMETRIC_WEAK or DEVICE_CREDENTIAL`; locks at process start and after 30 s in the background). Hide amounts is `MoneyFormatter(hidden = true)`; use `LocalFormatting.current.exact` for values the user types or edits.
- Backup: `backup/` (`BackupCrypto` PBKDF2-SHA256 600k → AES-256-GCM with the header as AAD; `BackupArchive` zip of JSON table dumps + prefs; `BackupManager` create/inspect/restore in one transaction with a foreign-key check). Bump `BackupArchive.FORMAT` for format changes and add `BackupMigrations` steps when the DB version moves. Prefs in `UserPrefsRepository.NOT_BACKED_UP` stay on the device.
- Test tags: `more_projects|lending|habits`, `project_name`, `save_project`, `chip_project`, `pick_project`, `loan_add`, `loan_person`, `loan_amount`, `save_loan`, `settle_up`, `habit_name`, `save_habit`, `habit_card`, `habit_done`, `setting_app_lock`, `backup_create`, `backup_restore`.

## Phase 5 structure
- Parser: `detection/MessageParser.kt` (pure Kotlin, no Android) + `detection/BankRules.kt` (per-bank sender regex + templates with named groups `amt`/`cur`/`acct`/`mer`). Order: OTP → failed → pending/reminder → promotion → bank template (confidence 90) → generic. Fixture tests in `MessageParserTest`; add a fixture for every new bank or wording.
- `detection/DetectionRepository.kt`: `ingest` (flag check → hash dedupe → parse → account match by last4 or the only non-cash account in that currency → learned category → active project → duplicate check (see Duplicates) → insert → notify only PENDING). `accept` builds through `TransactionBuilder`. Handled items are deleted after 30 days by `DailyWorker`.
- `detection/DetectionAndroid.kt`: `DetectionSources` (package allowlist + text extraction), `DetectionListenerService`, `DetectionActionReceiver` (Add/Ignore), `AndroidDetectionNotifier` (channel `detected`, id 60000+id, private on lock screen).
- `foss` only: `src/foss/AndroidManifest.xml` (RECEIVE_SMS, telephony optional) and `SmsReceiver` (joins multipart SMS). `play` has no SMS permission (`SmsSupport.AVAILABLE = false`).
- UI: `ui/feature/review/Review.kt` (inbox, `ReviewCountViewModel` for the More badge and calendar banner, Detection settings). The add sheet takes `AddRequest(detectionId)`; saving calls `markAccepted` and sets the transaction source.
- Launch actions: `ACTION_OPEN_REVIEW`, `ACTION_REVIEW_DETECTION` (+ `EXTRA_DETECTION_ID`).
- Navigation: screens listed in `moreRoutes` must be opened under the More tab (`goTop(MoreRoute)` then navigate) from other tabs, or the bar highlights More while the Calendar stack holds them.
- Test tags: `detect_toggle`, `detect_access`, `detect_sms`, `review_item`, `review_add`, `review_edit`, `review_ignore`, `review_banner`, `more_review`, `setting_detection`.
- Emulator testing: `adb emu sms send <sender> "<text>"`; grant the listener with `adb shell cmd notification allow_listener <pkg>/<pkg-base>.detection.DetectionListenerService`.

## Phase 6 structure
- Importer (pure Kotlin, unit-tested with `src/test/resources/statements/`): `importer/Statement.kt` (`RawTable`, `ColumnMapping`, `StatementTemplate`, `Headers.guess`, `Amounts`, `DateParsing`, `StatementParser`, `PdfLineParser`, `Reconciler`, `MerchantCleaner`, `ImportDedupe`), `importer/Readers.kt` (`CsvReader`, `XlsxReader` via ZipInputStream + XmlPullParser).
- Built-in templates are `assets/templates/*.json` (a data change; add a fixture + a case in `StatementImportTest`). A template names columns by header text; its `dateFormats` decide day/month order over the region. User templates live in `import_templates` as the same JSON.
- `importer/ImportRepository.kt`: load (sniffs %PDF / PK / old XLS; PdfBox text with sortByPosition; password used once, never stored), match templates (user first), prepare rows (dedupe ±1 day against the account incl. transfers, learned merchant category, else "Other"), commit as one `import_batches` row + `STATEMENT_IMPORT` transactions with `importBatchId`; undo = soft delete the batch.
- AI: `ai/AiTasks.kt` (prompts with a fixed JSON schema + an example shape; validators reject invented amounts/names/currencies/out-of-range indices), `ai/AiEngine.kt` (providers in order LOCAL → CLOUD, 90 s per call, `AiEval` sample set for the settings Test button, `RulesProvider.MonthFacts`), `ai/LocalModel.kt` (catalog, `ModelDownloadWorker` unmetered + Range resume + SHA-256, `LiteRtProvider` CPU backend, released after 60 s idle), `ai/ByoKey.kt` (`AiKeyStore` Keystore AES-GCM in its own prefs file, `ByoKeyProvider` raw HTTPS for Gemini/OpenAI/Anthropic/OpenAI-compatible).
- Integrations: import mapping + merchant/category suggestions (chunks of 8, progress, cancel), detection fallback only for `NO_AMOUNT`/`NO_DIRECTION` and on-device only (`OnDeviceMessageAi`, 8 s), quick-entry fallback fills only what the rules missed, Reports summary card (rules text, "Write with AI" from aggregates only).
- UI: `ui/feature/importer/Import.kt` (More → Import statement), `ui/feature/ai/AiSettings.kt` (Settings → AI assistant; checklist `AI_ASSISTANT`). AI prefs are device-only (`NOT_BACKED_UP`).
- R8: `app/proguard-rules.pro` has `-dontwarn com.gemalto.jp2.JP2Decoder` for PdfBox.
- R8: LiteRT-LM's native code looks classes and getters up by name and ships no keep rules, so ours keeps `com.google.ai.edge.litertlm.**`. 0.2.0 lacked it and crashed on every message, only in release builds: after changing the AI runtime or R8, send a message in a *release* build with a model.
- Test tags: `more_import`, `import_pick`, `import_password`, `import_column`, `import_mapping_next`, `import_row`, `import_confirm`, `import_undo`, `import_undo_now`, `import_ai`, `import_batch`, `import_done`, `import_reconciliation`, `setting_ai`, `ai_local`, `ai_model_<id>`, `ai_download_<id>`, `ai_test_<provider>`, `ai_key`, `ai_cloud_save`, `ai_cloud_accept`, `ai_cloud`, `ai_messages`, `report_summary`, `report_ai_summary`.

## Phase 7 structure
- `backup/CloudBackup.kt`: `DriveClient` (raw Drive REST v3: resumable upload, list/download/delete in `appDataFolder`, `about` for the email; base URL swappable for tests), `CloudRetention` (keep 5, file names), `CloudPassword` (`core/security/SecretBox`, prefs file `cloud_secret`), `CloudBackupRepository` (enable = one interactive upload first, then schedule; disable = cancel + clear password + revoke; 401 → clear token and retry once), `CloudBackupWorker`.
- `backup/DriveAuthorizer` per flavor: `src/play` uses Play services `AuthorizationClient` with only the `drive.appdata` scope (no Google Sign-In); `src/foss` is a stub with `AVAILABLE = false`, and `CloudBackupSection` renders nothing.
- `BackupManager` has byte-array variants (`createBytes`, `inspectBytes`, `restoreBytes`); the Uri versions wrap them.
- `core/security/SecretBox`: one Keystore AES-GCM sealed string in its own SharedPreferences file. `AiKeyStore` uses it too (same file and alias as before).
- Scheduling: `WorkScheduler.setCloudBackup` (unique periodic `cloud-backup`, UPDATE policy, initial delay of one period, battery not low, UNMETERED or CONNECTED). A failed run stores a `CloudError` name in `cloud_last_error`, which Settings shows.
- Prefs `cloud_*` are device-only (`NOT_BACKED_UP`).
- UI: `ui/feature/settings/CloudBackupSection.kt` under Settings → Backup. Consent uses `StartIntentSenderForResult` with the `PendingIntent` from `DriveToken.NeedsConsent`.
- Drive only works after a Google Cloud project has the Drive API enabled, an OAuth consent screen, and an Android OAuth client for `com.androidwalesir.accuratemoneytracker` with the upload key's SHA-1 (and the Play signing key's), plus one for `….debug` with the debug key to try it in the test app. Without it, authorization fails and Settings shows "Couldn't sign in to Google".
- Test tags: `cloud_toggle`, `cloud_error`, `cloud_frequency`, `cloud_wifi`, `cloud_now`, `cloud_restore`, `cloud_backup_item`. The backup password dialog now exposes `backup_password`/`backup_password_again` to UI Automator.

## Duplicates
- `DetectionRepository.ingest` and `accept` share one `Mutex`, so two alerts (or taps) at the same moment can't both pass the check. `accept` returns `AddResult`; a PENDING item is re-checked on Add and becomes DUPLICATE instead of being saved (its button then says "Add anyway", and a second Add saves it).
- Several messages about one payment (bank SMS, bank app, payment app, the shop's "received your payment") share one item: `detection/SamePayment.kt`. The same 12-digit reference always matches and two different ones never do; otherwise same amount/currency/direction from a *different sender*, within 2 h with the same account digits or 30 min when one message has none. An item takes one message per sender, so two equal payments with two alerts each stay two items. Uncertain cases become DUPLICATE. Merged messages are rows with status `MERGED` and `mergedInto` (hidden, kept for their hash), fill in missing account/merchant, and never notify; the inbox shows the count and a "Separate" button (`review_separate`).
- The message text is kept in `rawText` only while its item waits; `cleanUp` wipes it a day after the item is handled. It is never in backups (`BackupManager.dump`) and only rules and on-device models may read it.
- `TransactionRepository.suggestCategory`: what the user chose for a shop before, else the usual category of a known brand (`MerchantNames.Brand.category`, a built-in `nameResKey`). Used by messages, imports, the add sheet and Tell AI; the caller checks that the type fits.
- When a second message fills in an item, `DetectionNotifier.updated` rewrites its notification without a sound (only if it's still showing), so "Add" appears there too.
- `MerchantNames.tidy` makes shop names readable (gateway prefixes, UPI handles, company suffixes, known brands) for messages and imports; QR ids and phone numbers give null. Extend its brand list and `merchantNamesAreReadable`.
- Removing a handled item (`handled_delete`, `handled_clear` → `DetectionRepository.forget`) wipes its details but keeps a hidden `REMOVED` row for dedupe; the transaction stays.
- Direction in `MessageParser`: "paid you", "sent to you", "payment … received" are income; "received your payment" is an expense (the payee's confirmation). Add a `MessageParserTest` case for new wordings, because a wrong direction also stops messages from matching.
- `TransactionDao.findSimilar`: same amount, currency and direction, and within ±2 h (same account, or an entry without a bank source), or by day for entries with no real clock time: MANUAL same day, RECURRING ±1 day, STATEMENT_IMPORT up to 2 days later. The by-day match skips entries already matched to another message, so a second equal payment that day still shows up.
- `RecurringRepository.processDue` is behind a `Mutex` (the periodic and app-start daily jobs overlap). An automatic entry it can't make (the category is gone) becomes a reminder, so a rule never stops silently. Before creating an entry it adopts an existing unlinked one (`adoptForRule`: same type/amount/currency/account, ±1 day, exact day for daily rules) by setting its `recurringRuleId`.
- `ImportDedupe.MAX_DAYS` = 2 (posting delay). Edit view models have a `saving` flag and `AddTxViewModel.save` ignores a closed sheet, against double taps. Opening an already accepted detection opens its transaction.
- Entering the same amount twice on a day is allowed but warned about: `sameDayTwin` → warning toast in the add sheet, a line per entry in Tell AI's confirmation.

## Updates (GitHub edition)
- `update/AppUpdates.kt`, only with `BuildConfig.UPDATES` (the `github` flavor; Play forbids it and foss has its own key). `UpdateWorker` asks GitHub's `releases/latest` daily and at app start when the last check is over 6 h old; one notification per version, a `LiveDot` on the Settings icon, `UpdateCard` in Settings and About. The user downloads in the browser: no install permission, it could bring Play Protect's block back.
- A release needs a tag `vX.Y.Z` higher than `versionName`, an APK with "github" in its name, and "- " lines in its text (shown as what's new). Drafts and pre-releases aren't offered.
- Test tags: `update_dot`, `update_card`, `update_download`, `update_check`, `update_tell`.

## Feedback and motion
- `ui/components/Toasts.kt`: view models inject the singleton `ToastCenter` and call `saved` / `deleted` / `show(kind, message, money, type, category, detail, onUndo)` after every save and delete. `ToastHost` sits at the top of `MainScaffold`; a bottom sheet that stays open after a delete (DaySheet) has its own with `inSheet = true`. Icons are drawn on a Canvas.
- `DaySheet` also closes when its sheet state settles on Hidden: content resizing during the closing animation makes Material skip `onDismissRequest` and leaves an invisible window that swallows touches. Do the same in any sheet whose content can change while closing.
- Screen changes: `ui/navigation/ScreenTransitions.kt` (`ScreenAnimation` × `AnimationSpeed` from prefs) feeds the NavHost (incl. `predictivePop*Transition`, the separate pair the Android 14+ back gesture uses) and the previews in Settings → Animations (`ui/feature/settings/AnimationSettings.kt`).
- Screens go back with `back()` in `MainScaffold`, not a bare `nav.popBackStack()`: quick taps would pop the calendar too and leave an empty screen.
- Phones use `FloatingNavBar` (pill) instead of the suite's bar, on the top-level tabs only; inner screens get the full height. Bigger windows keep the rail. Top-level screens add `LocalNavBarSpace.current` to FABs and the end of lists.
- Test tags: `toast`, `toast_undo`, `setting_animations`, `anim_<STYLE>`, `anim_speed_<SPEED>`, `anim_toasts`, `anim_try_saved`, `anim_try_deleted`. Toasts last 4–6 s and `uiautomator dump` waits for idle, so tap Undo by coordinates.

## Reminders behind the bell
- `domain/Notices.kt` (tested) works out what waits: open loans, bills, budgets from 80%, habits from 18:00, the review inbox. `NoticesViewModel` (`ui/feature/home/NoticeSheet.kt`) feeds the bell on the calendar, the sheet, the dot on More (loans, bills, habits) and the numbers on More's tiles. Only what the user cleared is stored (`notices_cleared`); a key changes with the next reminder, so a cleared one comes back then if it's still open.
- Loans: `LoanReminders.step` counts from the due date, or from the loan's date without one, again every `loanDays` (pref, default 7, 0 = due dates only; Settings, Lending and the sheet open the same `LoanReminderDialog`). One notification per person (`BackgroundTasks.remindLoans`).
- Bills: REMIND rules due within 2 days, and reminded ones (`bills_reminded`) for 14 days or until an entry with their `recurringRuleId` exists. The add sheet opened from a bill sets that id.
- Month/Week sits above the weekdays (`cal_month`, `cal_week`, `cal_today`). Tags: `notice_bell|sheet|item|clear|clear_all|settings`, `nav_dot`, `lending_remind`, `setting_loan_reminder`.

## Clear data
- Settings → Clear data (`ui/feature/settings/ClearDataScreen.kt`): choose months, weeks, days or everything older than a time, see the consequences, tick, delete. The choice is a set of days, so it survives switching. Rules in `domain/ClearData.plan` (tested), carried out by `ClearDataRepository` in one transaction. Real deletes (the trash of those days too), no undo; `BackupFirstButton` offers a backup.
- Balances: what the deleted entries did goes into `openingBalanceMinor` unless the user turns that off. Loans go whole or not at all: settled ones with all payments in the chosen days; open ones only when asked for, and never when a payment lies outside (it would become income). Keep both rules for anything else that deletes entries.
- Erase everything needs the typed word (`erase_word`). Order: Drive backup off first (or it would upload an empty backup), tables, settings last, because without them the app shows the setup. A downloaded model stays.
- Tags: `setting_clear_data`, `clear_older`, `clear_by_<0-2>`, `clear_group`, `clear_review`, `clear_sheet`, `clear_open_loans`, `clear_keep_balances`, `clear_sure`, `clear_confirm`, `backup_first`, `erase_open`, `erase_word`, `erase_confirm`.

## Daily reminder and app icon
- `notification/DailyReminder.kt`: off by default; `DailyReminder` prefs (time, days, only if nothing logged, own message). `DailyReminderScheduler` sets one `AlarmManager.setWindow` alarm (10 min window, no exact-alarm permission) and each firing sets the next; `App` reschedules when the prefs change, `DailyReminderReceiver` after boot, app update and clock/time zone changes. `domain/ReminderTime` is the tested date logic. Own channel `daily_reminder`; taps use `ACTION_TELL_AI`.
- UI: `ui/feature/settings/ReminderSettings.kt` (Settings → Reminders; offered after saving in Tell AI). Tags: `setting_reminder`, `reminder_toggle|quiet|message|try|allow`, `reminder_<DAY>`, `smart_reminder`.
- Emulator test: `settings put global auto_time 0`, then `cmd alarm set-time <millis>` to just before the time.
- **App icon** ("Ai" with a coin as the dot, above a pig's nose; the user chose it): the background follows the design, the coin the base currency. Everything is drawn by `tools/icons.py` (`preview out.html`, `write`): drawables, mipmaps and the 99 `activity-alias` entries in the manifest. Don't edit those by hand.
  - `AppIcons` keeps exactly one entry enabled and changes it 3 s after the app was left (not while a file picker is open on top). The launcher keeps the icon's place on Android 10's Pixel launcher.
  - The activity is `AppActivity`; `.MainActivity` is the default alias (Classic, dollar), named like the activity up to 0.2.9 so icons on home screens survive the update. Never remove a released entry, or the app can't be opened by whoever has it. Start `AppActivity` from code and adb, never an alias.
  - New design: add its background to `DESIGNS` in the script (`AppIconsTest` fails otherwise). The test app's Classic background is orange (`src/debug`). The start picture is `ic_splash`.

## Designs (wallpapers)
- Settings → Design (`DesignScreen`, pref `design`, `AppDesign`): eight designs, each a wallpaper plus all colours; NONE is the plain look. The user chose them from drafts (`ss/designs/`, not in Git) and wants them exactly like that.
- `ui/theme/WallpaperArt.kt` draws them in units of a 400 x 868 phone with a fixed random seed (off the main thread, software blur because Android 10 and 11 have none). `Wallpaper` sits behind everything in `MainScaffold`, the setup and the lock screen, with a veil (`calm`) on every screen but the calendar. It also sets the colour of the phone's own buttons (`darkBottom`).
- `ui/theme/Designs.kt`: `DesignColors` and `scheme()`. Background and surface are **see-through** and `surfaceContainerLow` (cards) half: for anything that must hide what's behind it use `solidCard()` (rows with a swipe background), `solidSurface()`, and `containerColor = sheetColor()` in **every** `ModalBottomSheet`. Read special colours from `LocalDesign.current` (null without a design).
- Screens have no background of their own then, so `ScreenTransitions(seeThrough)` fades the old one out first.
- New design: enum value, colours, drawing, two strings, `labelRes`/`hintRes`, an icon background (`tools/icons.py`). `DesignsTest` checks the contrast of every text and that the drawing fills the screen and never changes.
- Emulator: `set_pref design AURORA` (tools/device.sh) switches without tapping. Tags: `setting_design`, `design_<NAME>`.

## UI kit (expressive pass)
- `ui/components/Expressive.kt` holds the shared look; use it for new screens instead of bare `Card`/`ListItem`:
  - `GroupCard` (titled rounded group) with `NavRow` / `SwitchRow` / `ValueRow(icon=…)` rows separated by `GroupDivider` (inset gradient line); `LabeledDivider` for a text separator.
  - `RowIcon` (emoji in a tonal badge, `Tone`), `FeatureTile` (grid tile), `HeroCard` (gradient banner), `StatusPill`, `AppCard` (28 dp, springs on press via `pressScale`).
  - `MoneyStatTile` (in `MoneyText.kt`) for spent/income/net tiles; `SectionHeader` has an accent bar.
- The floating "+ Add …" button is `AddButton(label, onClick)`: Material hides the label of an `ExtendedFloatingActionButton` from screen readers and reads only its icon, so a bare one has no name there. Shares are written with `InsightsCalculator.share` ("<1%", never "0%" for something).
- A tick box or switch with a text is one thing to tap and to hear: `Modifier.toggleable(value, role = …)` on the row, and `onCheckedChange = null` on the box (then it needs `padding(12.dp)` to keep its size). A box of its own next to a row with another action gets a `contentDescription`.
- A tappable card is `AppCard(onClick, …)`; `Modifier.clickable` on a card gives a square ripple. An empty list says so with `EmptyState(emoji, text) { button }`, only once loading is over. `TransactionItem` has no background of its own; `SwipeableRow` needs one (`onSheet`).
- **Pop-ups** all come from `ui/components/Choices.kt`; don't use Material's `AlertDialog` or radio lists. Choosing: `ChoiceSheet` (badge, hint, `columns`, footer), `OptionDialog` (the same without extras), `MultiOptionDialog`, `MonthDaySheet`, `SearchablePickerDialog`. Asking: `AskDialog` with an `emoji`, `danger` for what can't be undone, and `AskConfirm`/`AskDismiss` as buttons. A label that starts with an emoji gets it as its badge. The choice is applied after the sheet has closed, because a new language or theme rebuilds the screen.
- Tags: `choice_sheet`, `picker_search`, `month_day_<n>`, `language_more`.
- **Figures are never shown before they're read** (a "₹0.00" that jumps): `StartPicture` holds the start picture until the calendar's figures are there (1.5 s at most), `figuresRead` hides them until then, a month opens with `lastTotals`, and the day sheet opens once its day is read.
- **Large text on a small phone** (font 1.3 on 360 dp is common on budget phones; how to try it: `docs/TESTING.md`): what must stay on one line gets its style from `rememberFittingStyle` / `TextMeasurer.fitting` (`FitText.kt`), the longest text deciding for all. The add sheet keeps Save and, while there's no text to type, the keypad in sight (`tall`, `keypadStays`), with messages right above them; `tight` saves height.
- Android 16+ gives some dark colour schemes a *light* tertiary container: `ColorScheme.withMatchingContainers` replaces what doesn't fit, or tiles thinned over the background become unreadable (`DesignsTest`).
- `ValueRow` without an icon is a form field and shows a small arrow.
- Theme shapes are rounder (`AppShapes` in `theme/Type.kt`). Settings, More and AI settings use `LargeTopAppBar` with `exitUntilCollapsedScrollBehavior`.
- Totals tiles (`MoneyStatTile`) show the full amount when it fits, else `MoneyFormatter.formatCompactCurrency` with 2→1→0 decimals, then a smaller font. Compact units come from ICU per region (K/M/B, Mio., 万/億); English in IN/PK/BD/NP/LK always uses K/L/Cr (Android before 12 lacks them in CLDR).
- Home tiles open `TotalsSheet` (`ui/feature/home/TotalsSheet.kt`): Spent/Income list the period's entries 20 at a time (growing LIMIT on `TransactionDao.observeTypeBetween`, loans excluded like the calendar totals) with "Load more"; Net shows income − spending plus every account balance and net worth. Tags: `stat_spent|income|net`, `totals_sheet`, `totals_row`, `totals_more`, `totals_net_worth`.
- Account detail lists one card per month (in, out, count from `TransactionDao.observeAccountMonths`; they add up to the balance). Only opened months are read, 30 entries at a time (`observeAccountMonth`, growing LIMIT); the newest is open at first. Before, it read up to 500 at once and hid older ones. Tags: `account_month_<yyyyMM>`, `account_more`.
- Months: tapping the title (`month_title`) opens `MonthPicker.kt` (`month_sheet`, `month_wheel`, `month_<yyyyMM>`, `month_open`), a snapping wheel over `TransactionDao.observeMonthTotals`; the figures above follow while sliding and the calendar moves there when it rests. Until the first swipe (`monthSwipeSeen`) a pill below the calendar (`month_swipe_hint`) says so and the calendar peeks sideways once.
- The home checklist shows progress ("n of 8 done") and the next two items; the rest sit behind "Show n more".
- AI playground (`ui/feature/ai/AiPlayground.kt`, `AiPlaygroundRoute`, from AI settings): runs a task (bank message, quick entry, merchant clean-up, summary) through the rules and one chosen provider via `AiEngine.trace` (`AiTrace`: raw reply, parsed JSON, validated value, `Stage`, time). Bank messages never go to the cloud provider here either.
- Tell AI (`ui/feature/smartadd/SmartAdd.kt`, `SmartAddRoute(detectionId)`): the user describes one or many entries in words. `domain/DayEntryParser` splits the text (commas, "and", lines; number-less pieces join the entry before, a leading "Yesterday:" the one after) and reads each piece with `QuickEntryParser` plus `CategoryKeywords` (everyday words for default categories by `nameResKey`). If an AI provider is ready, `AiTasks.dayEntries` (amounts must be in the text, names from the lists) replaces the reading and the rules fill its gaps. Each draft card asks for what's missing (amount/category/account block saving; an assumed account or day shows "Check"); saving needs a confirmation summary; saved entries can be undone. Opened from the Home "Tell AI" FAB (`fab_ai`) and the playground's "Whole day" task shows both readings.
- Chat in Tell AI (`SmartAddViewModel.converse`), in this order: a waiting yes/no, distress, commands (`domain/ChatCommands`, rules), follow-ups ("and last week?", `SmallTalk.followUp`), questions answered from the database, clear entries, then the AI assistant. Without one: a fixed line per kind once, after that `NoteKind.NEEDS_AI` with a setup button. Never fake a conversation with canned lines.
  - `AiTasks.assistant` gets the user's words, the last exchanges and category names; figures only with `cloudSeesData` (otherwise `forAi` hides the app's own answers). It returns an `Answer`: words to show, or an action for the app. Shown words are rejected if they invent amounts or claim something was done; amounts must be in the user's text. `AiRequest.creative` turns on sampling for the local model (extraction stays deterministic); `AiTask.parseText` accepts plain text from small models.
  - `ChatCommandRunner` finds the entry (newest match, never loan payments) and applies a `PendingChange` only after the user confirms; every change returns its undo. Add a `ChatCommandsTest` case for new wordings.
  - Chats are stored since DB v6 (user's request): see "Chat history". Tags: `chat_reply`, `chat_yes`, `chat_no`, `chat_entry`, `chat_setup_ai`, `chat_chip_example`, `smart_streak`.
- Fix with AI (Review inbox `review_ai` → `SmartAddRoute(id)`): shows the message(s) (`smart_message`), reads them again (rules, then an on-device model for the gaps) into the entry, incl. `smart_merchant`; below it the user can say what's still wrong: rules (`QuickEntryParser` + income/expense words) then `AiTasks.correction` change only what was mentioned. The model gets only the user's words and the app's own values (type, amount, category, account, date), never the bank message or its merchant, so any provider may run it. Saving keeps the detection's source/merchant and calls `markAccepted`.
- Test tags: `fab_ai`, `smart_input`, `smart_understand`, `smart_draft`, `smart_amount`, `smart_cat_<id>`, `smart_cat_more`, `smart_acct_<id>`, `smart_remove`, `smart_save`, `smart_saved`, `smart_undo`, `review_ai` (the dialog's "Yes, save" button sits outside the tagged column: tap it by text).
- Test tags: `ai_playground`, `play_task_<task>`, `play_input`, `play_run`, `play_rules`, `play_result`, `more_recurring`, `more_settings`.

## AI chat, setup step and app tour
- Gemini Nano (ML Kit) is gone (user's decision). The downloaded model is Qwen3.5 (`LocalModel.recommended(ram)`: 2B or 0.8B); an own API key is optional, OpenRouter first (`CloudVendor`, default `openrouter/free`). `KeyHelpDialog` explains per vendor how to get a key.
- In the chat `AiEngine.talker()` picks the own key when on, else the downloaded model. A cloud model gets the JSON `AiTasks.assistant` task; the small one (`AiProvider.small`) goes through `ai/SmallChat.kt`.
- `SmallChat`: a short system prompt plus the real earlier turns (`AiRequest.history` → LiteRT `initialMessages`). Measured with the real model: a long JSON prompt makes 0.8B lose the thread, plain turns don't. Texts that may be a command in other words (Hinglish) are classified with one word, then rules read every amount, date and category, so the model can't invent them. Penalties (`noRepeat`) only on a retry after a loop or repeat, because they make normal answers worse. If the runtime fails on a history, it retries without it.
- Free conversation in Hinglish is weak on 0.8B whatever the settings; Hinglish commands work.
- `ChatCommands` "make it X" counts as an edit only if X is a known category, when an AI is there to talk instead.
- The running chat stays in `ChatHistory.turns` while the app runs; "New chat" starts another. The on-device model may see the figures the app showed, a cloud model only with `cloudSeesData` (`forAi`).
- **Chat history** (`ChatHistory`, `ChatHistorySheet`; tables `chats`, `chat_turns`): keeps each exchange as the text that was shown (`fullText` in `ChatBubbles`, handed over by `KeepTurn`, unmasked), so a new `Reply` needs a text in `replyText`. Opened answers come back as `Reply.Past` (an AI only learns "(The app answered.)", as they may hold loans or figures) or `Reply.FromAi`. Saved entries add a `Reply.Saved` turn. Never from Fix with AI (bank messages). Off with `keepChats`. Tags: `chat_history`, `history_sheet|row|menu|search|keep|delete_all|delete_selected`.
- **Who answers** (`ModelSheet`, chip `chat_model`): switches between installed models, the own key (with its warning) and the rules. Tags: `model_sheet`, `brain_<id>`, `brain_online`, `brain_rules`.
- Setup has 4 steps; the last offers the model download (`onboarding_ai_download`, `onboarding_ai_later`). `AiDownloadCard` shows progress on Home and in Tell AI.
- Tour: `ui/tour/Tour.kt`. Mark elements with `Modifier.tourTarget(TourTarget.X)` and list steps in `TourStep`; `TourOverlay` in `MainScaffold` switches tabs. Runs once (`tour_done`), again from Settings → App tour. Add a step when a new main feature arrives.
- **Keeping a model beyond an uninstall** (`ai/ModelCopies`, `ui/feature/ai/ModelCopy.kt`): a copy goes to Downloads/Accurate Money Tracker through MediaStore (no permission); a new install can't see it, so the user picks it (`UseSavedCopy` in setup, Tell AI and AI settings). A picked file must start with `LITERTLM` and is matched to the catalog by size, then SHA-256; others become `FILE_ID`. `hasFragileUserData` lets Android offer to keep the app's data. Tags: `ai_keep_<id>`, `ai_keep_save_<id>`, `ai_use_copy`, `ai_copying`, `ai_copy_done`, `ai_copy_error`.
- **Tools for the model on the phone** (`SmartAddViewModel.act`): the rules answer what they surely know (`MoneyQuestions`, undo, reminders, budgets, plain entries); everything else goes to `ai/RequestReader`, which has the model turn the message into one `ToolRequest` (show, total, compare, status, afford, advice, add, delete, change, budget, remind, help, chat).
  - The model sees the 12 examples most like the message (`RequestExamples`; letter triples) instead of explanations. Measured on 50 messages not in the bank: 0.8B picked the right tool 42 times, 2B 44. With fixed examples 0.8B got 20 of 30; LiteRT's own tool calling was far worse. Teach a new wording with a line in `RequestExamples`.
  - `RequestRepair` corrects every request from the text: amounts, dates and names must be in the message, the user's word wins over the model's, and deleting needs a delete word. Its tests hold real model replies; add one per new mistake.
  - `MoneyTools` finds the entries: category name, broad word (`CategoryKeywords.broad`: "vehicle" = Transport), entries mentioning it, keyword, then a typo. An unknown word gives `Reply.Missing` with ideas to tap; never answer about everything instead. It only reads.
  - **Permission**: looking is free; every `Tool.changes` ends in `Reply.Confirm` (or drafts to check) and can be undone. At most 20 deletions at once, and never "everything". Made-up examples are only added on request, as drafts.
  - `ChatTurn.request` is what "and last month?" builds on; "it"/"those" are the entries the last answer showed (`shownIds`).
  - Small talk (`SmallChat.reply`, the assistant is called Penny) sees only earlier small talk and the figures just shown: a "delete" further up coloured every later answer.
- **Setting things up in Tell AI** (`domain/MakeCommands`, `smartadd/MakeRunner`): loans, paying back, budgets (also weekly), recurring payments, habits, categories, projects. Rules read them first in `converse`, with or without an AI; a model only names the kind (`Tool.makes`, `AiTasks.Answer.Make`) and `readAs` takes every name, amount and date from the user's words.
  - A missing part is asked for (`Reply.Ask`, `MakeCommands.fill` reads the answer), then `NewThing` is confirmed, saved, and can be undone. Several loans in one message aren't guessed (`OneAtATime`).
  - Add a `MakeCommandsTest` case for new wordings, also under `otherMessagesAreLeftAlone`: "paid monthly rent 15000" stays an entry. Keyboards turn "lent" into "let", which is understood.
  - Measured with 0.8B on messages of the new kinds: 16 of 20 right; 30 older ones 24 (25 before the new tools).
  - Tried on the user's Xiaomi with 0.8B (2026-12-21): it finds the kind, and `MakeCommands.named` takes the name it cut out of a long sentence. Those sentences are in `freeWordings`.
  - "owes", "must give", "have to give" are only debts (`Loan.moved = false`): no account changes until they're paid.
  - Regex replacements with an optional group need a lambda: Android 10 writes "null" for `$1` when the group is empty, a PC doesn't.
- **Merchant or payee** in Tell AI's cards (`smart_merchant`): filled by `domain/PayeeReader` ("from sharma store", "paid Ramesh", known brands; rather nothing than a wrong name) or an online AI's `merchant`, and editable. A known one also suggests its learned category.
- **Amounts come from where a thing stands**: `EntryThinker.pair` gives each thing the amount beside it, whatever the model said. Without commas 0.8B got 42 of 60 amounts right ("250 geyser repair 200 pani puri" became geyser 200). `EntryThinkerTest` holds its real replies.
- **Entries are read in steps** (`ai/EntryThinker`, in `readEntries` for the phone's model): first every thing with its amount, then one thing at a time what it is and where it belongs ("a street snack -> Restaurants"). Measured with 0.8B: 24 of 24 amounts; categories 9 of 24 when done together, 25 of 30 one by one. 2B: 24 of 24 and 20 of 24 even together. Qwen's own thinking mode (`ThinkingConfig(true)`) took 20 s and gave no answer: don't use it.
  - Amounts must be in the text as often as they're used; amounts the model missed come from the rules. Known words and how the user filed the same note before (`categoryBefore`) go before thinking. A category the model picked is marked `categoryAssumed` ("I think it belongs here. Right?"); "Other" means it doesn't know, so the user is asked.
  - The rules (`DayEntryParser`) split on "aur", "200pani", "chai 20 samosa 30" and "40 auto 80 momos". Several things with prices are entries even if no word is known (`looksLikeEntries`).
  - `UnlockAiCard` in Tell AI says that only simple rules are on and offers the downloads; AI settings say the same at the top.
- Questions about the user's data (`domain/MoneyQuestions`, English and Hinglish; `converse` tries them before commands): compare, biggest, where the money goes, average, last time, budget left, bills, loans, "can I afford", advice, overview. `MoneyFacts` looks them up (sums in `MoneyMath`) and returns `Fact`s; `ChatBubbles.factText` words them for the screen, `Fact.forAi` for a model. Add a `MoneyQuestionsTest` case for new wordings and a `MoneyFactsTest` case for new facts.
  - Measured with the real 0.8B model: given exact facts it still draws wrong conclusions and gives bad advice ("drink less water", "pay the bill with a credit card"). So tips come from the app (`tips_*` arrays), and the model only words an answer (`Reply.Facts.lead`) that passes `AnswerCheck` (figures, more/less, yes/no, what's left, who is first); otherwise the app's own words are shown. The exact facts always stay below it. Its tests hold real replies of both models: add one for every new mistake seen.
  - Two models (`LocalModel`): ACCURATE = Qwen3.5 2B (8 GB RAM, suggested from 12 GB) words all kinds but loans; BETTER = 0.8B (4 GB) only compare, biggest and afford. Measured on about 10 questions each: 2B got 8 right, 0.8B about half; the check caught the wrong ones. LIGHT (0.6B) is offered only where nothing else runs. `ModelDetails` shows what each needs next to what the phone has.
  - `SmallChat.fromFacts` gets only the few facts for the question, each starting with its conclusion. With the whole month's data even 2B mixed things up and talked about money when asked about cricket; classifying questions with a model failed too (4 and 7 of 16), so the kinds stay regexes. Don't add derived figures like "per day": they get taken for the main one.
  - Not verified on a device: 2B in the app (the emulators have too little RAM) and its speed on phones; it was measured on a PC with the same LiteRT-LM runtime.
  - An online model gets facts only with `AiPrefs.cloudSeesData` (off by default, `ai_cloud_data` in AI settings): then `AiTasks.assistant(facts = …)`, and amounts in its reply must be in the facts. Never loans (other people's names) or bank messages.
  - Comparisons use the same number of days of the period before. Like the calendar totals, loans and transfers don't count.
- Test tags: `tour`, `tour_next`, `tour_skip`, `setting_tour`, `ai_key_help`, `ai_download_card`, `ai_mobile_data`, `chat_new`, `chat_tip`, `ai_cloud_data`, `onboarding_model_<id>`, `chat_idea`, `ai_unlock_card`, `unlock_<model id>`. An emulator with 2 GB RAM shows the "not enough memory" text instead of the download button.

## Crash reports, voice, more in Tell AI
- Crash reports (`core/crash/CrashReports.kt`, installed first in `App.onCreate`): a crash writes `files/crashes/crash-*.txt` (5 kept) with version, phone, Android and the stack's classes and lines, **never exception messages** (they can hold amounts or names; `CrashReportsTest`). `ui/CrashPrompt.kt` asks on the next start and opens the share sheet; nothing is sent by itself. Tags `crash_send`, `crash_dismiss`. Emulator: `adb shell am crash <pkg>`.
- Voice input (`smartadd/Voice.kt`): 🎤 in Tell AI's field uses the phone's speech typing (`RecognizerIntent`, `<queries>` in the manifest, prefer offline); the words are appended to the text for the user to check. Hidden where no recognizer exists. Tag `smart_voice`. On many phones Google hears the voice: said in `privacy_text` and PRIVACY.md.
- Tell AI also adds accounts and takes away loans, habits and budgets (`MakeCommands.Account`/`Remove`, `NewThing.Account|RemoveLoans|RemoveHabit|RemoveBudget`), each confirmed and undoable. Habits are archived (ticks kept), budgets deleted and restored, and only settled loans are taken off the list (`setRemoved`); an open loan gets `NoteKind.OPEN_LOAN`, because it moved real money. Cases in `MakeCommandsTest` (`accounts`, `takingAway`) and `Phase4RepositoryTest`.
- Savings goals (`ui/feature/goals/Goals.kt`, More → Savings goals, `GoalsRoute` in `moreRoutes`): tables `goals` and `goal_deposits` (DB v9, `MIGRATION_8_9`). Money put aside is only noted (sum of deposits, negative = taken out): accounts never change, so balances, stats and budgets ignore it. `GoalRepository` (delete returns an undo that restores goal and deposits with their ids), `domain/GoalMath` (ring, what's left, per month counting this month, rounded up to whole units; tested). Tags: `more_goals`, `goal_new|card|saved|add|take|sheet|name|target|date|save|delete|delete_confirm|amount|amount_done`. Tell AI starts goals and puts money in or takes it out (`MakeCommands.Goal`/`GoalMoney`, `NewThing.Goal`/`GoalMoney`, undoable; with one goal no name is needed); cases in `MakeCommandsTest.goals`.
- `tools/device.sh` opens the real package unless `P=com.androidwalesir.accuratemoneytracker.debug` is set: the emulator has both installed.

## Decisions log
- Phase 1: all Phase 1–4 tables are created in Room v1. Phase 5 and 6 tables will arrive through migrations.
- Phase 1: the account list-detail pane is deferred to Phase 2, when account detail has content (transactions).
- Phase 1: net worth sums base-currency accounts only. Other currencies are listed per currency until FX rates exist (Phase 3).
- Phase 1: the Room migration test is instrumented, because Robolectric unit tests can't read the schema assets.
- Phase 1: an account's currency is locked after creation, to keep history consistent.
- Phase 2: the launcher shortcut is dynamic (`ShortcutManagerCompat`), not `shortcuts.xml`, because static shortcuts need a fixed target package and `foss` has a suffix.
- Phase 2: a foreign-currency expense without a rate is saved with a null base amount. It shows "Not converted" and is left out of totals, with a note in the header. Phase 3 FX rates will fill these in.
- Phase 2: search uses LIKE. Text starting with `#` searches by tag. FTS is not needed at this scale. Since 0.2.12 every word has to be found in the note, a name (shop, category, account, project, person), a tag or the amount (`domain/SearchText`); `SearchNames` brings the categories' names on screen, because built-in ones are stored as keys. The results load as the user scrolls, `searchTotals` adds up all of them. Tags: `search_text`, `search_found`.
- Phase 2: no budget ring on the calendar header yet; that arrives with budgets in Phase 3.
- Phase 3: no DB migration needed; budgets, recurring rules, rates and merchant rules use the v1 tables.
- Phase 3: a recurring rule never back-fills: saving schedules from the first occurrence on or after today. Monthly/yearly rules on the 29th–31st clamp to month end.
- Phase 3: rollover carries exactly one period (leftover or overspend), never accumulates.
- Phase 3: a budget alert fires once per threshold per period, and only the highest new threshold (crossing 50% and 80% at once sends 80%).
- Phase 3: reference rates are display/suggestion only. They never write `baseAmountMinor`; auto-created foreign recurring entries stay unconverted. **Replaced on 2026-12-21** (user's wish): while exchange rates are on, `FxFiller` writes `fxRate` and `baseAmountMinor` for every entry in another currency that has none, with the rate of the entry's own day (`FxRepository.history`). `App` watches `observeUnconverted`, so it covers all sources; offline, `convertWhenOnline` does it later. A typed rate is never changed. Off: the calendar's note offers it (`convert_all`).
- Phase 3: recurring rules require a category, because `TransactionBuilder` rejects uncategorized income/expense.
- Phase 3: ranges over 62 days are charted by month; the 6-month trend uses budget months (`monthStartDay`).
- Phase 3: ECB's CDN (myracloud) answered the emulators with a 503 "Security Check" page, while desktop clients got 200. Rates fail soft (retry with backoff, "Not downloaded yet"). Verify on a real device before relying on it.
- Phase 3: on API 29 the ECB download fails TLS ("Trust anchor not found"): ecb.europa.eu chains to Sectigo Root E46, which is missing from Android 10's trust store. Fix dropped (user's decision): bundling that public root would need a secret-scanner exception for the certificate file. On older devices whose trust store lacks that root (seen on API 29), rates stay "Not downloaded yet"; the app works without them.
- Phase 4: no DB migration needed; all Phase 4 tables were in v1.
- Phase 4: project totals are in the base currency (unconverted entries are counted, not summed); there is no separate project currency.
- Phase 4: a loan's account must be in the loan's currency. Loan payments need no category.
- Phase 4: app lock uses the device's biometrics/screen lock, with no app PIN. Unlocking returns to the start screen, because the lock screen replaces the whole UI (this also keeps sheets from showing over it). Pending launch events are handled after unlock.
- Phase 4: backups have no attachments yet (the app stores none). Restore is offered in Settings only, not during onboarding.
- Phase 4: Android Auto Backup excludes all app data from cloud backup and allows device-to-device transfer only.
- Phase 4: the habit nudge is one inexact evening (~20:00) notification for habits still at risk.
- Phase 5: DB v2 adds `detected_transactions` (`MIGRATION_1_2`); backups need no step (older archives just have no rows).
- Phase 5: only parsed fields and a SHA-256 of the normalized text are stored, never the message.
- Phase 5: the date is the time the message arrived, not a date parsed from the text.
- Phase 5: the generic parser is English plus a few common German/Spanish/French/Portuguese verbs; broader language support is left to the Phase 6 AI engine.
- Phase 5: a possible duplicate (rules under Duplicates) stays in the inbox labelled, with no notification. The same text from SMS and the SMS app's notification is deduped by hash.
- Phase 5: the account is filled only when recognised; Add (one tap) needs an account and a category, otherwise the user completes it in the sheet.
- Phase 5: an ATM withdrawal becomes a transfer to a cash account in the same currency when one exists, else an expense.
- Phase 5: notifications are read only from an allowlist (SMS apps, payment/bank apps, any package containing "bank").
- Phase 5: detection prefs are device-only (not in backups).
- Phase 5: Android 15+ hides OTP-bearing notifications from third-party listeners. A messaging-app notification bundles the whole thread, so a bank thread that recently had an OTP arrives as "Sensitive notification content hidden" and can't be read. The `foss` SMS receiver isn't affected; on `play` this lasts until the SMS declaration is approved.
- Phase 5: `play` ships without SMS permission until Play's "SMS-based money management" declaration is filed and approved.
- Phase 6: DB v3 adds `import_batches` and `import_templates` (`MIGRATION_2_3`); backups need no step (the table list is dynamic).
- After Phase 7: DB v4 adds `refNo` and `mergedInto` to `detected_transactions` (`MIGRATION_3_4`), v5 adds `rawText` (`MIGRATION_4_5`), v6 adds the chat history (`MIGRATION_5_6`), v7 adds `splitTxId` to loans (`MIGRATION_6_7`), v8 `isRemoved` (`MIGRATION_7_8`), v9 the savings goal tables (`MIGRATION_8_9`); backups need no step (nullable columns, new tables).
- After Phase 7: the message text is now stored while an item waits (user's request, for Fix with AI). This replaces the Phase 5 "never the message" rule.
- Phase 6: imported rows are always income/expense; no transfer detection.
- Phase 6: old binary Excel (.xls) isn't supported (no POI); the user is asked to save as XLSX/CSV. PDF parsing is line-based and heuristic; JPEG 2000 images in PDFs are ignored.
- Phase 6: downloadable models are ungated Apache-2.0 litert-community files (Qwen3 0.6B light, Qwen3.5 0.8B better) because Gemma files need a Hugging Face login. Both load and run in LiteRT-LM 0.21 on the x86_64 emulator, but scored only 1/7 on the eval set there (~20–35 s per call on emulated CPU); the rules stay primary.
- Phase 6: LiteRT-LM adds ~10 MB native code per ABI (arm64-v8a, x86_64 only).
- Phase 6: the Anthropic provider uses `claude-opus-5-5` by default with structured output and server-side fallback (`fallbacks: "default"`); Gemini defaults to `gemini-flash-latest`, OpenAI to `gpt-5-mini`. Untested against live APIs (no keys).
- Phase 6: bank messages never go to a cloud provider; the message fallback runs only on-device and only when the rules saw something financial.
- Phase 7: Drive is called over raw REST instead of the Google API client library (a large dependency); auth is `AuthorizationClient` with `drive.appdata` only.
- Phase 7: scheduled backups need the password without the user, so it's sealed with a Keystore key on the device. It never leaves the device and isn't in backups; after a device transfer the user turns Drive backup off and on to set it again.
- Phase 7: the Drive file is the same encrypted archive as a local backup (password-derived key), so Google can't read it and restore uses the same validation.
- Phase 7: no failure notification; the last error shows in Settings. Access revoked in the Google account stops backups until the user reconnects.
- Phase 7: restore from Drive is in Settings only, not in onboarding (same as local restore).
- Phase 7: untested against a real Google account: the emulators have none, and the app has no OAuth client registered yet. Verified on the emulators: the consent screen launches, cancelling shows an error and saves nothing, and the foss build hides the section. The REST calls are tested against a local server.
