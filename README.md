# Accurate Money Tracker

A calendar-first expense tracker for Android with an AI assistant that runs **on your phone**. Free, no account, no ads, no tracking.

<table>
<tr>
<td align="center"><img src="docs/screenshots/calendar.png" width="200" alt="Calendar with the spending of each day, the monthly budget and totals"><br><b>Every day at a glance</b></td>
<td align="center"><img src="docs/screenshots/entries.png" width="200" alt="Three entries read from one sentence, ready to check and save"><br><b>Just say what you spent</b></td>
<td align="center"><img src="docs/screenshots/ask.png" width="200" alt="Chat: where the money went this month and whether shoes for 3,000 rupees fit the budget"><br><b>Ask about your money</b></td>
<td align="center"><img src="docs/screenshots/tell-setup.png" width="200" alt="Chat: a savings goal started, money put aside and a monthly payment set up"><br><b>It sets things up too</b></td>
</tr>
<tr>
<td align="center"><img src="docs/screenshots/goals.png" width="200" alt="Savings goals with rings: a trip, a laptop, a bike and an emergency fund"><br><b>Save up for something</b></td>
<td align="center"><img src="docs/screenshots/lending.png" width="200" alt="Who owes you and whom you owe, with Settle up"><br><b>Know who owes you</b></td>
<td align="center"><img src="docs/screenshots/months.png" width="200" alt="A wheel of months with entries and spending"><br><b>Slide through the months</b></td>
<td align="center"><img src="docs/screenshots/charts.png" width="200" alt="Ring chart of spending by category"><br><b>See where it goes</b></td>
</tr>
<tr>
<td align="center"><img src="docs/screenshots/budgets.png" width="200" alt="Budgets with how much is left or over"><br><b>Budgets that warn you</b></td>
<td align="center"><img src="docs/screenshots/accounts.png" width="200" alt="Net worth with bank, cash and credit card"><br><b>All accounts together</b></td>
<td align="center"><img src="docs/screenshots/dark.png" width="200" alt="The calendar in the dark theme"><br><b>Light and dark</b></td>
</tr>
<tr>
<td align="center"><img src="docs/screenshots/design-aurora.png" width="200" alt="The calendar on northern lights over a forest"><br><b>Aurora</b></td>
<td align="center"><img src="docs/screenshots/design-city.png" width="200" alt="The calendar on a city skyline at dusk"><br><b>City lights</b></td>
<td align="center"><img src="docs/screenshots/design-blockprint.png" width="200" alt="The calendar on Indian hand-block flowers"><br><b>Block print</b></td>
<td align="center"><img src="docs/screenshots/design-waves.png" width="200" alt="The calendar on Japanese waves with a red sun"><br><b>Great waves</b></td>
</tr>
</table>

<sub>The entries in the pictures are made up.</sub>

- **Tell AI:** write "250 geyser repair, 200 pani puri aur 60 sandwich" and check the entries it makes. Ask "where did my
  money go?" or "can I afford shoes for 3000?". English and Hinglish.
- **Tell AI sets things up too:** "save 40000 for a new laptop by may", "put 5000 in laptop goal", "netflix 199 every
  month", "add account Kotak with 5000". Every change asks first and can be undone. Or tap 🎤 and say it
- **Card bills:** what's on the bill, when it's due, a reminder before it, and one tap to note the payment
- **Your year in money:** the year as a short animated story, with a picture to share
- **Savings goals:** save up for a phone, a trip or a rainy day, with a ring that fills and what it takes each month
- **Calendar, budgets, charts and reports**, recurring payments, loans, projects and habits
- **Split bills with friends:** "dinner 1200 split with Raj and Amit". Only your share counts as spending, and you see who owes you
- **Reminders behind a bell:** money to get back, bills to pay and budgets running low, each cleared with one tap
- **Clear data:** delete old months, weeks or days for good, with your balances and open loans kept right
- **Month forecast:** what the month will come to, from bills still due and your usual days
- **Subscriptions:** found in your entries, with the yearly cost and price rises
- **Ask a friend for money:** a ready message with your UPI QR code, the amount already in it
- **Favourites and Quick Settings buttons:** tea or the bus fare with one tap, from any app
- **13 designs:** a wallpaper with matching colours for the whole app, and nine home screen widgets that wear it too
- **Several currencies:** entries are converted with the official rate of their day, if you turn exchange rates on
- **English, हिन्दी and मराठी.** [Add or ask for your language](docs/TRANSLATING.md)
- **Import** of bank statements (CSV, Excel, PDF)
- **Chat history** you can search, and a choice of who answers: a model on the phone, your own online key, or simple rules
- **Private:** your data stays on the phone, with app lock and encrypted backups. If the app ever crashes, it asks before
  sharing a report, and the report holds none of your entries. See [PRIVACY.md](PRIVACY.md)

## Install

1. Download **app-github-release.apk** from the [latest release](https://github.com/harshal20m/accurate-money-tracker/releases/latest).
2. Open it and allow the installation when Android asks.
3. In the setup, download the AI: *Accurate AI* needs a phone with 8 GB of RAM, *Standard AI* 4 GB.

Android 10 or newer. The GitHub edition doesn't read notifications or SMS, so bank payments aren't detected
automatically. In return it needs none of the permissions that Google Play Protect blocks outside the Play Store.

Download it only from here: a copy from another site may have been changed.

## Licence

Copyright © 2026 Harshal Mali. The code is public for transparency, but this is **not open source**: you may use the app
and read the code for noncommercial purposes, but not republish, change and share, rename or sell it.
[COPYRIGHT.md](COPYRIGHT.md) explains it in plain words, [LICENSE.md](LICENSE.md) is the licence.

## Build

Android Studio with JDK 17 or newer: `./gradlew assembleGithubDebug`. Notes for developers are in [CLAUDE.md](CLAUDE.md).

Made by Harshal Mali: [GitHub](https://github.com/harshal20m) · [Instagram](https://www.instagram.com/20harshal)
