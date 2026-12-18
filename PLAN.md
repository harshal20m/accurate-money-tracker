# Phase 0 Plan: Calendar-Based Expense Tracker

Status: **waiting for approval.** No feature code will be written until you approve this.

Starting point: the Android Studio template that's already here (AGP 9.5.3, Gradle 9.6, Kotlin 2.2.10, Compose BOM 2026.02.01, compileSdk/targetSdk 37, minSdk 29, package `com.androidwalesir.accuratemoneytracker`). AGP 9 has Kotlin built in, so we add no `kotlin-android` plugin. We only add KSP (for Room and Hilt), Hilt, serialization and the Room plugin.

---

## 1. Key decisions (one line each)

| Decision | Choice | Why |
|---|---|---|
| Navigation | **Navigation Compose 2.9+ type-safe routes** | It's stable and works with Hilt's `hiltViewModel()` and with deep links (widgets, shortcuts, notifications). Navigation 3 still has less tooling and fewer deep-link helpers. |
| Adaptive UI | `NavigationSuiteScaffold` + `ListDetailPaneScaffold` (M3 Adaptive) | These come from the official library: a bottom bar on phones, a rail or drawer on tablets, and list-detail views for Accounts, Projects and People. |
| Calendar | Our own Compose `LazyVerticalGrid` (no library) | The grid is simple, we need custom cells (amount + heat), and it saves adding a dependency. |
| Keypad math | A small hand-written parser for `+ - ×` over minor units | We don't need an expression library for this. |
| Money | `@JvmInline value class`-style `Money(minor: Long, currency: CurrencyCode)` | Required by the spec. Arithmetic across currencies throws. |
| Annotation processing | KSP only (no kapt) | Faster builds. Room and Hilt both support it. |
| Serialization | kotlinx.serialization | Used for nav routes, the backup JSON and the AI JSON schemas. One library covers all three. |
| PDF export | Platform `PdfDocument` | Required by the spec. No added weight. |
| PDF import (Phase 6) | PdfBox-Android (Apache-2.0, ~3 MB) **in both flavors** | It's the only mature option that handles password-protected PDFs. We'll recheck APK size in Phase 6. |
| XLSX import (Phase 6) | Read XLSX ourselves with `ZipInputStream` + XmlPullParser. Legacy `.xls` support is decided later. | Apache POI adds about 10 MB and has problems on Android. XLSX is just zipped XML. |

## 2. Package structure (single `:app` module)

```
com.androidwalesir.accuratemoneytracker
├── App.kt                      // @HiltAndroidApp, WorkManager config
├── MainActivity.kt             // single activity, edge-to-edge, app lock gate
├── core/
│   ├── money/                  // Money, CurrencyCode, MoneyFormatter (ICU), MinorUnits, KeypadExpression
│   ├── time/                   // LocalDay bucketing, MonthPeriod (custom month start), Clock
│   ├── locale/                 // RegionDefaults (payment modes, week start, categories seed)
│   └── result/                 // tiny Outcome type if needed
├── data/
│   ├── db/                     // AppDatabase, Converters, migrations/
│   │   ├── entity/             // *Entity classes
│   │   └── dao/
│   ├── prefs/                  // UserPrefs (DataStore)
│   ├── repo/                   // AccountRepository, TransactionRepository, ... (interfaces in domain only if 2+ impls)
│   └── fx/                     // ECB rate fetcher (opt-in), cache
├── domain/
│   ├── model/                  // Account, Transaction, Category, ... (UI-facing models)
│   └── usecase/                // only non-trivial logic: CalendarMonthSummary, BudgetEvaluator, HabitEvaluator, ProjectTotals
├── ui/
│   ├── theme/                  // M3 Expressive theme, fallback palette, AMOLED
│   ├── navigation/             // Routes, AppNavHost, NavigationSuite
│   ├── components/             // MoneyText, AmountKeypad, CategoryChip, EmptyState...
│   └── feature/
│       ├── onboarding/  home/  daysheet/  addtx/  accounts/  categories/
│       ├── insights/  budgets/  recurring/  reports/  projects/
│       ├── lending/  habits/  search/  settings/  backup/  review/  importer/
├── widget/                     // Glance widgets + update worker
├── notification/               // channels, NotificationHelper, workers
├── security/                   // AppLock (BiometricPrompt), secure flag
├── backup/                     // encrypted zip format, restore validator
├── detection/                  // Phase 5: parser, NotificationListener, SMS receiver
├── importer/                   // Phase 6: extractors, templates (assets/templates/*.json), mapper, reconciler
└── ai/                         // Phase 6: AiEngine, RulesProvider, NanoProvider(play), LiteRtProvider, ByoKeyProvider
```
Flavor source sets: `src/play/` holds the ML Kit Nano provider and Drive backup. `src/foss/` holds no-op stubs and the SMS receiver manifest entries.

## 3. Database schema (Room v1, schemas exported to `app/schemas/`)

Every money column is `*Minor: Long` + `currency: String` (ISO 4217). Time columns are `Long` epoch millis UTC, plus `zoneId: String`. `localDate` is an `Int` in yyyyMMdd form, set when a row is saved. It lets the calendar group by day with one indexed query, independent of time zone.

**accounts**: `id PK`, `name`, `type` (BANK/CASH/CREDIT_CARD/DEBIT_CARD/WALLET/OTHER), `currency`, `institution?`, `last4?`, `openingBalanceMinor`, `creditLimitMinor?`, `statementDay?`, `dueDay?`, `linkedAccountId? FK→accounts`, `color`, `icon`, `isArchived`, `sortOrder`, `createdAt`, `updatedAt`

**categories**: `id PK`, `parentId? FK→categories`, `name`, `nameResKey?` (default categories stay translatable until the user renames them), `icon`, `color`, `type` (EXPENSE/INCOME), `isArchived`, `sortOrder`

**transactions**: `id PK`, `type` (EXPENSE/INCOME/TRANSFER), `amountMinor` (always positive), `currency`, `accountId FK`, `toAccountId? FK`, `toAmountMinor?`, `fxRate? (String decimal)`, `baseAmountMinor?` (value in the base currency at entry time, used for totals), `categoryId? FK`, `projectId? FK`, `note?`, `merchant?`, `paymentMode?`, `dateTime`, `zoneId`, `localDate`, `attachmentUri?`, `source` (MANUAL/SMS/NOTIFICATION/STATEMENT_IMPORT/RECURRING), `importBatchId? FK`, `recurringRuleId? FK`, `lendBorrowId? FK`, `createdAt`, `updatedAt`, `isDeleted`
- Indexes: `(localDate, isDeleted)`, `accountId`, `categoryId`, `projectId`, `importBatchId`
- We store fx rates as decimal strings and do the maths with `BigDecimal`, so there are no float errors.

**tags** `id, name` + **transaction_tags** `(transactionId, tagId)`: a join table, so filtering by tag is a query and not string parsing.

**budgets**: `id`, `categoryId?` (null = overall), `amountMinor` (in base currency), `period` (WEEKLY/MONTHLY/CUSTOM), `customStart?`, `customEnd?`, `rollover`, `alertThresholds` (e.g. "50,80,100"), `isActive`

**recurring_rules**: `id`, `kind` (SUBSCRIPTION/RENT/EMI/SALARY/OTHER), a transaction template (`type, amountMinor, currency, accountId, categoryId, note, merchant`), `frequency` (DAILY/WEEKLY/MONTHLY/YEARLY), `interval`, `dayOfPeriod`, `startDate`, `endDate?`, `occurrencesLeft?`, `mode` (AUTO_CREATE/REMIND), `nextDueLocalDate`

**people**: `id`, `name`, `phone?`, `note?`
**lend_borrow**: `id`, `personId FK`, `direction` (LENT/BORROWED), `amountMinor`, `currency`, `localDate`, `dueDate?`, `note?`, `status` (OPEN/PARTIAL/SETTLED). The settled amount is calculated from linked transactions (`transactions.lendBorrowId`), so it's never stored twice.

**habits**: `id`, `name`, `ruleType` (NO_SPEND_CATEGORY/MAX_PER_PERIOD/NO_SPEND_DAY/LOG_EVERY_DAY/MANUAL), `targetMinor?`, `currency?`, `categoryId?`, `period` (DAY/WEEK), `evaluation` (AUTO/MANUAL), `createdAt`, `isArchived`
**habit_checkins**: `habitId`, `localDate`, `result` (MET/MISSED/SKIPPED). Auto habits are cached here after evaluation. Manual habits are stored here.

**projects**: `id`, `name`, `type` (TRIP/EVENT/HOME/OTHER), `icon`, `color`, `startDate`, `endDate?`, `budgetMinor?`, `budgetCurrency?`, `excludeFromMonthlyStats`, `notes?`, `status` (ACTIVE/COMPLETED/ARCHIVED)

**exchange_rates**: `(base, quote, date) PK`, `rate (String)`, `source`

Added later, each with a migration and a test:
- **detected_transactions** (Phase 5): `id`, `source`, `textHash`, `sender?`, parsed fields, `confidence`, `status` (PENDING/ACCEPTED/REJECTED/DUPLICATE), `transactionId?`, `receivedAt`
- **import_batches** (Phase 6): `id`, `fileName`, `templateId`, `fromDate`, `toDate`, `rowsTotal`, `rowsImported`, `rowsSkipped`, `reconciliation` (OK/MISMATCH/UNKNOWN), `status` (DONE/UNDONE)
- **import_templates** (Phase 6): built-in templates are asset JSON files. Templates the user creates are stored in this table.
- **merchant_rules**: `merchantKey → categoryId`, learned from the user's edits (Phase 3, used by the rules engine).

**DataStore prefs**: `onboardingDone`, `region`, `baseCurrency`, `monthStartDay`, `firstDayOfWeek`, `theme` (SYSTEM/LIGHT/DARK/AMOLED), `dynamicColor`, `hideAmounts`, `secureScreen`, `appLock`, `fxOnlineEnabled`, `setupChecklistDismissed` + completed items, `lastUsedAccountId`, `aiProviderOrder`, `detectionEnabled`.

## 4. Navigation map

Top level (`NavigationSuiteScaffold`): **Calendar · Accounts · Insights · More**. Projects gets its own top-level item only after the first project exists. Until then it lives under More.

```
Onboarding (graph, shown until onboardingDone)
  Language/Region → BaseCurrency → FirstAccount → Home
Calendar (home)
  ├─ DaySheet (bottom sheet) → AddEditTx (sheet) 
  ├─ AddEditTx (FAB; deep link: amt://add?date=&accountId=)
  └─ Search & Filters
Accounts  (list-detail) → AccountDetail → AddEditAccount, Transfer
Insights  → tabs: Charts | Budgets | Reports → BudgetEdit, ReportExport
More
  ├─ Projects (list-detail) → ProjectDetail → ProjectEdit
  ├─ Lending → Person detail → Settle up
  ├─ Habits → HabitEdit
  ├─ Recurring → RuleEdit
  ├─ Categories → CategoryEdit
  ├─ Review inbox (P5)   ├─ Import statement (P6)
  └─ Settings → Currency/Region/Language, Appearance, Security, Backup, AI, Detection, Rerun setup, Reset
```

## 5. Screens (wireframe descriptions)

- **Onboarding 1 (Language & region):** a large title, then a language row and a region row, each opening a searchable picker and pre-filled from the device locale. A preview line shows sample formatting, e.g. "1,00,000.00 ₹ · Mon first · 18/12/2026". [Continue]
- **Onboarding 2 (Base currency):** a search field, the suggested currency pinned at the top, then every ISO currency as code · name · symbol. [Continue]
- **Onboarding 3 (First account):** a card pre-filled "Cash · CASH · INR · 0" with a [Use this] button, and an "Edit details" button that expands the form. Finishing goes to Home.
- **Home / Calendar:** the header shows a budget ring on the left and three stats on the right (Spent, Income, Net) in base currency. Below it are the month title with ‹ › buttons, a Today chip, a Month/Week toggle, and a weekday row that respects the first day of the week. Each grid cell shows the day number, the expense in compact form ("1.2k") and a background heat tint. The "Finish setting up" checklist card sits above the grid until it's dismissed. The FAB says "+ Add".
- **Day sheet:** the date and day totals, then the transaction list (category icon, merchant/note, account, project chip, amount coloured by type). Swipe to delete with Undo. Long-press to duplicate. A big [Add for this day] button.
- **Add/Edit sheet:** a type segmented button (Expense/Income/Transfer), a large amount display, a recent-first row of category chips, account chip + date chip + "More" (note, merchant, payment mode, tags, receipt, project), the keypad (0–9, the decimal point when the currency's minor units are above 0, + − ×, ⌫), and [Save]. On a typical expense: type the amount → tap a category → Save. That's 2 taps when the account and date defaults are right.
- **Accounts:** a net worth header, accounts grouped by type, each with its balance in its own currency and the converted value underneath. Credit cards show a utilization bar and their due date.
- **Insights:** a filter bar, then cards: category donut, daily bars, MoM trend, income vs expense, by account/payment mode, top merchants, weekday heatmap.
- **Budgets:** one progress bar per budget, plus rollover info.
- **Reports:** pick a week or month, see the summary, export CSV/PDF.
- **Projects / Lending / Habits / Recurring / Categories / Settings:** standard M3 lists with detail panes on tablets, as described in the spec.

## 6. Onboarding flow

Required (3 screens, about 30 seconds) → Home, with a **"Finish setting up" checklist card** listing these items: More accounts & cards · Monthly budget · Month start & week start · Review categories · Notifications · App lock · Backup · Auto-detection (P5) · AI assistant (P6). Each item deep-links to its Settings screen and has its own Skip. Items for phases not yet built are hidden. Permission screens always show an explanation first and request the permission second. Settings → "Re-run setup".

## 7. Libraries (exact versions pinned in Phase 1)

All are Apache-2.0 unless noted. Versions are pinned to the latest stable release when Phase 1 starts, and recorded in `libs.versions.toml` and CLAUDE.md.

| Library | Use | Phase |
|---|---|---|
| Compose BOM / Material 3 (+ Expressive APIs) / material-icons-extended* | UI | 1 |
| androidx.compose.material3.adaptive + adaptive-navigation-suite | adaptive layout | 1 |
| Navigation Compose (type-safe) | navigation | 1 |
| Lifecycle ViewModel/runtime-compose | MVVM | 1 |
| Hilt + hilt-navigation-compose + hilt-work | DI | 1 |
| KSP | codegen | 1 |
| Room (runtime, ktx, compiler, Room Gradle plugin for schemas) | DB | 1 |
| DataStore Preferences | prefs | 1 |
| kotlinx-serialization-json, kotlinx-coroutines | routes, JSON | 1 |
| AppCompat (only for `AppCompatDelegate.setApplicationLocales` on API 29–32) | per-app language fallback | 1 |
| WorkManager | background | 3 |
| Vico compose-m3 | charts | 3 |
| Glance appwidget + material3 | widgets | 4 |
| androidx.biometric | app lock | 4 |
| PdfBox-Android | PDF import | 6 |
| ML Kit GenAI Prompt API (`play` only; Google ML Kit terms) | Gemini Nano | 6 |
| LiteRT-LM | on-device LLM | 6 |
| OkHttp (only if needed for ECB rates/BYO key; otherwise `HttpURLConnection`) | network | 3/6 |
| Google Drive REST + Play Services Auth (`play` only) | cloud backup | 7 |
| Test: JUnit4, Turbine, kotlinx-coroutines-test, Room testing, Compose UI test, Robolectric (for ICU/Room on JVM) | tests | 1 |

*We'll use a small hand-picked set of icons as vector drawables instead of icons-extended if R8 doesn't strip the unused ones well. We'll check the APK size in Phase 1.

## 8. API-level degradation (29 → 37)

| Feature | API 29–30 | 31–32 | 33+ | 35+/37 |
|---|---|---|---|---|
| Dynamic color | fallback palette | ✅ Monet | ✅ | ✅ |
| Per-app language | in-app picker via AppCompat | same | system per-app language (`localeConfig`) | ✅ |
| POST_NOTIFICATIONS | not needed | not needed | ask in context | ✅ |
| Photo Picker | `ActivityResultContracts.PickVisualMedia` (backport via Play services/Documents UI) | ✅ | native | ✅ |
| Splash screen | core-splashscreen compat | native | ✅ | ✅ |
| Exact alarms | not used (WorkManager / inexact) | – | – | – |
| Predictive back | n/a | n/a | opt-in 33 | default on |
| Edge-to-edge | `enableEdgeToEdge()` compat | ✅ | ✅ | enforced (35+) |
| Large-screen resizability | handled by adaptive layouts | ✅ | ✅ | **mandatory** at 37: no orientation locks, no fixed aspect |
| Themed icon | none | none | monochrome icon | ✅ |
| Glance widget dynamic color | static colors | ✅ | ✅ | ✅ |
| Biometric | BIOMETRIC_WEAK or DEVICE_CREDENTIAL fallback | ✅ | ✅ | ✅ |
| Gemini Nano | hidden | hidden | only on supported devices (`checkStatus`) | ✅ |
| Restricted settings for NotificationListener (sideloaded `foss`) | n/a | n/a | 33+ shows "allow restricted settings" steps | ✅ |

## 9. Testing strategy

- **JVM unit tests (fast, run on every phase):** Money arithmetic and the cross-currency guard. Formatting for en-IN, en-US, de-DE, ja-JP, ar-SA (Robolectric, so ICU gives the same output as on a device). Minor units for JPY, KWD and BHD. Keypad expressions. Day bucketing across zones (UTC+5:30, UTC−8, DST transitions). Custom month periods. Budget evaluation, including excluded projects. Project totals. Habit evaluation. Later: SMS parser fixtures, statement templates + reconciliation, AI JSON validation, backup round-trip.
- **Room:** DAO tests on an in-memory DB, plus a `MigrationTestHelper` test for every migration, using the exported schemas.
- **Compose UI tests (instrumented):** onboarding happy path + skip path, the add-transaction flow (tap count asserted), and day sheet delete/undo.
- **Per-phase gate:** `./gradlew assemblePlayDebug assembleFossDebug testPlayDebugUnitTest lint`, then launch on API 29 and API 37 emulators, then give you a summary + a manual checklist.
- **Accessibility:** Compose semantics checks in UI tests. Amounts get a content description in spoken form, e.g. "250 rupees" from ICU `MeasureFormat`/currency long names. Manual pass at 200% font scale and in RTL (pseudo-locale `ar-XB`).

## 10. Risks & mitigations

1. **Wrong totals across currencies.** We store `baseAmountMinor` at entry time, using the rate the user entered or the cached reference rate. Totals only ever add base amounts. A transaction with no rate is flagged as "unconverted" and never silently counted as 1:1.
2. **Time zone and day boundary bugs.** The `localDate` column is fixed when the user saves. Travelling later never moves a transaction to another day.
3. **Calendar performance.** One `GROUP BY localDate` query per month, backed by an index. Heat levels are computed in the ViewModel.
4. **Play policy on SMS (Phase 5).** The `play` flavor uses only NotificationListener until the declaration is approved. SMS code lives only in the `foss` source set.
5. **AI model size, licences and RAM.** We check RAM and storage before offering a model, download over Wi-Fi only, and show the Gemma terms and attribution. Everything has a non-AI path.
6. **PDF parsing reliability.** We use known templates first and keep a fixtures corpus. The reconciliation check catches bad parses.
7. **Backup security.** We use PBKDF2/Argon2-class key derivation (PBKDF2-HMAC-SHA256 is available on API 29 without a library) + AES-GCM. The format version is stored in the zip manifest.
8. **Material 3 Expressive APIs may still be experimental.** Expressive components are isolated in `ui/theme` and `ui/components`, so API churn only touches those files.
9. **The newest library versions may not support AGP 9.5 yet** (e.g. KSP or Hilt). We'll check this first in Phase 1. If something isn't compatible, we use its newest compatible version and record the choice in CLAUDE.md.

## 11. Phase 1 deliverables (what I'll build after approval)

Version catalog + plugins (KSP, Hilt, Room, serialization), `play`/`foss` flavors, R8 release. The theme (Expressive, fallback palette, AMOLED). `core/money` + `core/time` + `core/locale`, with tests. Room v1 with every Phase 1–4 table above + an exported schema. DataStore prefs. Onboarding (3 required screens + the checklist card + optional-step stubs that link to Settings). Accounts CRUD and Categories CRUD (hierarchical, with region-aware seeds). A minimal Settings screen. `strings.xml` everywhere, `localeConfig`, RTL. CLAUDE.md.

**Questions for you before Phase 1 (defaults in bold, used if you just say "approved"):**
1. Keep the existing package/applicationId `com.androidwalesir.accuratemoneytracker`? **Yes.**
2. App display name: **"Accurate Money Tracker"**.
3. Create all Phase 1–4 tables in Room v1 now (fewer migrations), or add each table in the phase that uses it? **All in v1 now.** Phase 5 and 6 tables come later with real migrations, so migrations still get tested.
4. Should I `git init` and commit after each phase? **Yes, local only.**
