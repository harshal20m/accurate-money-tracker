# Claude Code Prompt — Calendar-Based Expense Tracker (Android)

> Paste everything below the line into Claude Code, run from an empty project folder.
> Phase 0 only produces the plan. Nothing gets built until you approve it.

---

## Role & ground rules

You are a senior Android engineer building a production-quality personal finance app in Kotlin + Jetpack Compose. Work in phases. **Do not write feature code until I approve the Phase 0 plan.** After each phase: build passes, tests pass, app launches on an API 29 and an API 37 emulator, then stop and give me a short summary + what to test manually.

Keep it simple. No speculative abstractions, no extra modules, no libraries we don't need yet. When there's a trade-off, pick the simpler option and tell me in one line.

## Product summary

A calendar-first expense tracker for anyone, in any country and currency. The home screen is a month calendar where every day shows how much went out and came in. Tap a day to see and add transactions. Around that sit fast entry, multiple accounts/cards in different currencies, budgets, lending, spending habits, charts, reports, widgets and notifications. Later phases add automatic transaction detection (bank SMS/notifications, user confirms each one) and bank statement import, both helped by an optional AI engine that can run fully on-device.

There is **no direct bank linking** in this app. Bank history comes in through statement import only.

## Platform & tech constraints

- **minSdk 29 (Android 10), targetSdk/compileSdk 37 (Android 17).** Every core feature must work on API 29. Newer-only features degrade gracefully behind `Build.VERSION.SDK_INT` checks (list them in the plan).
- Android 17 targeting means the app **must be resizable and orientation-agnostic on large screens**. Use adaptive layouts (Material 3 Adaptive / `NavigationSuiteScaffold`, list-detail on tablets/foldables). Never lock orientation.
- Kotlin 2.x, Jetpack Compose, **Material 3 Expressive** theme, dynamic color on 12+ with a hand-tuned fallback palette for 10–11, light/dark/AMOLED.
- Architecture: single activity, MVVM with unidirectional data flow (`UiState` + events), Kotlin Coroutines/Flow.
- **One `:app` module** with clean package boundaries (`data/`, `domain/`, `ui/feature/...`, `widget/`, `notification/`, `ai/`, `importer/`). Do not split into Gradle modules unless build times force it.
- DI: Hilt. DB: Room (with migrations + exported schemas from day one). Preferences: DataStore. Background: WorkManager. Widgets: Jetpack Glance. Charts: Vico (Compose). Navigation: Navigation Compose (type-safe routes) or Navigation 3 — pick one and justify in one line.
- All user-facing strings in `strings.xml` from day one (ready for translation), RTL layout support, per-app language picker on 13+ with an in-app fallback on 10–12.
- Gradle version catalog, R8 enabled for release, baseline profile later.
- Product flavors: `play` and `foss`. The `foss` flavor has no Google Play Services (no ML Kit, no Drive API) and may use SMS permissions freely; the `play` flavor follows Play policy.

## Currency & locale (must be correct everywhere)

- Support **all ISO 4217 currencies** via `java.util.Currency` / `android.icu`. Respect each currency's minor units (JPY = 0, INR/USD = 2, KWD/BHD = 3).
- **Money is stored as `Long` in minor units plus a currency code.** Never `Double`/`Float` for money. One `Money` value class with safe arithmetic that refuses to add different currencies.
- Format with `android.icu.text.NumberFormat` using the user's locale (gives Indian grouping 1,00,000 for en-IN, 1.000,00 for de-DE, symbol position, etc.). Never hand-build currency strings.
- Each account has its own currency. The user picks one **base currency** for totals, budgets and reports.
- Conversion: user-entered rate per transaction when it crosses currencies (the rate that actually happened). Optional online reference rates (free ECB-based source, cached, user opt-in) only for showing converted totals; app must work fully with rates turned off.
- Region-aware defaults: payment modes (show UPI only when region is India, show e.g. PIX for Brazil, otherwise generic), default categories, first day of week, date formats — all derived from locale and editable.
- Dates stored as UTC epoch millis + zone; a transaction belongs to the local calendar day the user picked.

## First-run setup (onboarding)

Split clearly into **required** and **optional**. Required must be finishable in under a minute; everything optional is skippable and shows up later as a "Finish setting up" checklist card on the home screen (dismissible).

**Required (max 3 screens):**
1. Language + region confirmation (pre-filled from device locale).
2. Base currency (pre-filled from region, searchable list of all currencies).
3. First account: name, type, currency, opening balance (pre-filled with a "Cash" account the user can accept with one tap).

**Optional (each skippable, each reachable later from Settings):**
- More accounts and cards (credit limit, statement and due dates).
- Monthly budget (overall or per category).
- Month start day (e.g. salary on the 25th) and first day of week.
- Review default categories.
- Notifications permission (API 33+), explained with what the user will get.
- App lock (biometric / device credential).
- Backup location and frequency.
- Automatic transaction detection (explains permissions and privacy before asking).
- AI assistant setup (on-device model download, Gemini Nano if available, or own API key).

Rules: never ask for a permission before explaining why; every optional step has a visible "Skip"; the user can re-run setup from Settings.

## Data model (propose final schema in Phase 0)

- **Account**: id, name, type (BANK, CASH, CREDIT_CARD, DEBIT_CARD, WALLET, OTHER), currency, institution, last4 (optional, display only), openingBalanceMinor, creditLimitMinor, statementDay, dueDay, color/icon, isArchived, sortOrder. A card can be linked to its bank account.
- **Transaction**: id, type (EXPENSE, INCOME, TRANSFER), amountMinor, currency, accountId, toAccountId + toAmountMinor + fxRate (transfers / cross-currency), categoryId, note, merchant, paymentMode, dateTime, tags, attachmentUri (receipt via Photo Picker), source (MANUAL, SMS, NOTIFICATION, STATEMENT_IMPORT), importBatchId, recurringRuleId, createdAt/updatedAt, isDeleted (soft delete).
- **Category**: hierarchical (parent/child), icon, color, type. Region-aware default set.
- **Budget**: per-category or overall, in base currency, period (WEEKLY/MONTHLY/CUSTOM), amount, rollover flag, alert thresholds.
- **RecurringRule**: subscriptions, rent, EMIs/loans, salary; interval/frequency/day, autoCreate vs remind-only.
- **Person / LendBorrow**: who, direction (LENT, BORROWED), amount + currency, date, due date, partial settlements, linked transactions, status.
- **Habit**: spending habits with streaks ("No food delivery", "Coffee ≤ X/day", "No-spend day", "Log every expense"); rule type, target, period, linked category, auto-evaluated vs manual check-in.
- **Project** (optional feature): id, name, type (TRIP, EVENT, HOME, OTHER), icon, color, startDate, endDate (nullable = open-ended), budgetMinor + currency (optional, can differ from base, e.g. a trip abroad), excludeFromMonthlyStats (default false), notes, status (ACTIVE, COMPLETED, ARCHIVED). A transaction has a nullable `projectId` — one project per transaction (use tags for anything more).
- **DetectedTransaction** (Phase 5): source, text hash (not full message), parsed fields, confidence, status (PENDING, ACCEPTED, REJECTED, DUPLICATE).
- **ImportBatch** (Phase 6): file name, bank/template id, date range, row counts, reconciliation result, status — lets the user undo a whole import.
- **ExchangeRate** (optional cache): base, quote, rate, date, source.

## Feature spec by area

**Home — Calendar**
- Month grid; each cell shows the day's expense (in base currency) and a heat intensity. Swipe between months, jump to today, week view toggle.
- Tap a day → bottom sheet with that day's transactions + "Add" pre-filled with that date.
- Header: month spent, income, net, budget remaining ring.

**Adding transactions (must be extremely fast)**
- FAB opens a bottom sheet with a custom numeric keypad (supports `+ - ×`), category chips (recent first), account picker (last used default), date defaults to the selected calendar day. Decimal key respects the currency's minor units (hidden for JPY).
- Target: a typical expense saved in **≤ 3 taps after typing the amount**.
- Optional natural-language entry box ("250 coffee yesterday card") — rule-based parser first, AI engine as fallback.
- Swipe-to-delete with undo, long-press to duplicate, edit in place.
- Entry points: FAB, widget, launcher shortcut, Quick Settings tile, notification action.

**Accounts & cards** — live balances per account currency, total net worth in base currency, credit card utilization, statement/due reminders, transfers (incl. cross-currency).

**Insights & charts** — category donut, daily bars, month-over-month trend, debit vs credit trend, by account/payment mode, top merchants, day-of-week heatmap. Filters: date range, account, category, tag, currency.

**Reports** — weekly and monthly summaries; export CSV and PDF (`PdfDocument`, no heavy library); optional summary notification.

**Lending & borrowing** — per-person balances, partial settlements, due reminders, "settle up" creates the matching transaction.

**Projects (optional — trips, weddings, home renovation, festivals)**
- Fully optional: hidden from the main navigation until the user creates their first project (entry point in the add sheet's "More" options and in Settings).
- A project groups transactions; it does **not** duplicate them. Every project transaction still appears in the normal calendar, accounts, charts and reports, with a small project chip so it's recognizable. No searching needed to find them — the project screen lists them all.
- While a project is ACTIVE and today is within its dates, the add sheet pre-selects it as a removable chip, so trip expenses get tagged automatically. Users can also assign or move existing transactions in bulk (multi-select → "Add to project").
- Project screen: total spent vs project budget, spend by category, by day (mini calendar for the project's date range), by account/payment mode, multi-currency totals converted to the project currency, transaction list with filters.
- `excludeFromMonthlyStats`: optional toggle so a one-off big project (e.g. a wedding) doesn't distort monthly budgets and trends; transactions still show in the calendar and account balances.
- Complete/archive a project, export its report as PDF/CSV, duplicate it as a template for the next trip.
- Transactions detected from SMS/notifications or imported from statements during an active project's dates are suggested for that project in the review screen (user confirms).

**Habits** — list with streaks, habit calendar strip, auto-evaluation from transactions, gentle nudges.

**Widgets (Glance)** — small: today's spend + quick add; medium: month spent vs budget; large: mini calendar heatmap. Resizable, dynamic color on 12+, updated after DB writes via WorkManager (no polling).

**Notifications** — channels: Reminders, Budget alerts, Bills & EMIs, Lending, Detected transactions, Import results, Reports. Request `POST_NOTIFICATIONS` contextually on 33+. WorkManager / inexact alarms; no exact-alarm permissions unless truly needed.

**Security & privacy** — optional app lock, hide-amounts toggle, FLAG_SECURE option. Core app works fully offline. No analytics SDKs. Financial data never leaves the device unless the user explicitly turns on cloud backup or a cloud AI key.

**Backup & restore**
- Phase 4: local encrypted backup (zip of JSON + attachments, password-derived key) via Storage Access Framework; versioned format; validated restore with migrations. Android Auto Backup with include/exclude rules.
- Phase 7 (`play` flavor): optional scheduled backup to the user's Google Drive app data folder (`drive.appdata`). Not Gmail.

**Settings** — base currency, region, language, month start day, first day of week, theme, categories, AI settings, data export/import, re-run setup, reset.

## AI engine (optional, privacy-first)

One `AiEngine` interface used by: statement column mapping, merchant name cleanup, auto-categorization, SMS/notification parsing fallback, natural-language entry, and plain-language monthly summaries. **AI is never required** — every feature has a non-AI path, and AI output is always shown to the user for confirmation, never written silently.

Providers, tried in the order the user allows:
1. **Rules engine** (always on): regex/templates + learned merchant→category mappings from the user's own past edits.
2. **Gemini Nano via ML Kit GenAI Prompt API** (`play` flavor only): use when `checkStatus()` reports it available. No download needed, but only on supported recent devices — treat as a bonus, not a baseline.
3. **Downloadable on-device model via LiteRT-LM**: user opts in, downloads on Wi-Fi with size shown up front, can delete anytime. Offer a light option (Gemma 3 270M class, roughly 300 MB) and a better option (Gemma 3 1B class, roughly 500 MB, recommend 4 GB+ RAM). Check RAM/storage before offering; hide on devices that can't run it. Model file is not bundled in the APK. Check the model's license terms and show attribution.
4. **Bring-your-own API key** (Gemini / OpenAI / Anthropic / OpenRouter-compatible): key stored with Android Keystore-backed encryption; clear warning that data is sent to that provider; send only the minimum needed (e.g. a header row and a few sample rows, never the full statement unless the user agrees).

Design rules for small models: short, structured prompts asking for JSON with a fixed schema; validate and reject bad output; process in small chunks (a header, a row, a merchant string), never a whole statement at once; keep a fixtures-based eval set so we can measure accuracy per provider.

## Bank statement import (replaces bank linking)

- Inputs: CSV, XLS/XLSX, and PDF (including password-protected PDFs — ask for the password, never store it).
- Pipeline: extract text/tables (PDF via a PdfBox-Android-class library; check license and APK size) → detect bank/template → map columns (date, description, debit, credit, amount with sign, balance) → normalize dates/amounts per locale → dedupe against existing transactions → categorize → **preview screen** where the user edits, unticks rows, and confirms.
- Known-bank templates first (deterministic, fast, offline). Unknown layouts → column-mapping UI where the user maps columns once and the mapping is saved as a template; the AI engine can pre-fill this mapping.
- **Reconciliation check**: opening balance + credits − debits must equal closing balance; flag the import if it doesn't.
- Every import is one `ImportBatch` the user can undo entirely.
- Ship with templates for a handful of common banks and an anonymized fixtures folder for tests; make adding a template a data change, not a code change.

## Phases

- **Phase 0 — Plan only.** Final schema, package structure, navigation map, screen list with wireframe descriptions, onboarding flow, library list with versions and licenses, API-level degradation table (29 → 37), testing strategy, risks. Wait for approval.
- **Phase 1 — Foundation.** Project setup, theme, `Money`/currency/locale layer with tests, Room + migrations scaffold, onboarding (required + optional steps + home checklist), accounts & categories CRUD.
- **Phase 2 — Core loop.** Calendar home, day sheet, fast add/edit/delete, transfers incl. cross-currency, search & filters.
- **Phase 3 — Insights.** Charts, budgets with alerts, recurring rules, reports + CSV/PDF export.
- **Phase 4 — Life features.** Projects, lending/borrowing, habits, widgets, notifications, app lock, local encrypted backup/restore.
- **Phase 5 — Auto-detection (feature flag).** Pure-Kotlin parser with per-bank rules + generic fallback, heavy fixture tests; ignore OTPs/promos/failed transactions; dedupe by amount + time window + last4. Sources: `NotificationListenerService` (both flavors) and SMS (`foss` freely; `play` only after filing Play's SMS permission declaration under "SMS-based money management"). Every detection goes to a Review inbox + notification with Add / Edit / Ignore. Local processing only.
- **Phase 6 — Statement import + AI engine.** Importer pipeline as above, rules provider, then Gemini Nano, LiteRT-LM download flow, BYO key — in that order, each behind a setting.
- **Phase 7 — Cloud backup.** Google Drive app-data auto-backup (`play` flavor).

## Quality bar

- Unit tests for: `Money` math and formatting across locales (en-IN, en-US, de-DE, ja-JP, ar-SA), minor units (JPY, KWD), date/day bucketing across time zones, budgets (incl. projects excluded from monthly stats), project totals, SMS parser, statement templates + reconciliation, AI output validation, backup round-trip, Room migrations.
- Compose UI tests for onboarding and the add-transaction flow.
- Accessibility: content descriptions, 48dp targets, TalkBack-readable amounts in the user's language, font scaling to 200%, RTL.
- Performance: calendar month from one aggregated query; no main-thread work; AI inference only in background with progress and cancel.
- Keep a `CLAUDE.md` with conventions, commands and decisions; update it at the end of each phase.

Start with Phase 0 now.
