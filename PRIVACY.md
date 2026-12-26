# Privacy

Last changed: 26 December 2026. Applies to Accurate Money Tracker by Harshal Mali.

**In short: your entries stay on your phone.** There is no account, no advertising, no tracking or analytics, and no
server of ours. The developer never sees your data.

## What is stored, and where

Everything you enter (entries, accounts, categories, budgets, loans, projects, habits, settings) is stored in the app's
private storage on your phone. So are your conversations in Tell AI, so you can read them again; under *Your chats* there
you can delete them or switch that off. They are part of your encrypted backups.

If the app crashes, it saves a short report in its private storage: the app's version, the phone's model and Android
version, and where in the app's code it broke. Error messages are left out, so none of your entries are in it. On the
next start the app asks whether to send it; if you say yes, Android's share sheet opens and you choose how and to
whom. Nothing is sent by itself.

The picture at the end of *Your year in money* leaves the app only when you tap Share and choose an app. It says no
amounts and no shop unless you tick them.

If you ask a friend for money, the message and the QR code with your UPI ID go only to the app and the person you
choose. The UPI ID stays on your phone and isn't in your backups.

## When the app goes online

Only for features you use or turn on, and the check for new versions, which you can switch off:

| Feature | Goes to | What is sent |
|---|---|---|
| Downloading the AI model | Hugging Face | A normal download request, nothing about you. Afterwards the model works offline |
| Check for a new version (GitHub edition only, once a day; switch it off in Settings → Help & about → About) | GitHub | A normal request for the public release page, nothing about you |
| Exchange rates (off by default) | [Frankfurter](https://frankfurter.dev), which passes on the European Central Bank's rates; the bank itself if that fails | A normal download request. For older entries in another currency also the span of days, never the currency or an amount |
| Your own AI key (off by default) | The service you choose: OpenRouter, Google, OpenAI, Anthropic or your own server | What that job needs: the text you write, category and account names, descriptions and a few sample rows when importing a statement, or monthly totals for a summary. In Tell AI your figures go along only with a second switch, also off by default |
| The microphone in Tell AI (only when you tap it) | Your phone's own speech typing; on many phones that is Google's speech service, unless its offline language pack is installed | Your voice, to turn it into words. The app itself gets only the words |
| Google Drive backup (Play edition only, off by default) | Your own Google Drive | A backup encrypted with your password |

As with every connection, these services see your IP address and handle the request under their own privacy terms.
**Bank messages and the names of people you lent to are never sent to an AI service.**

## Bank messages

- **GitHub edition:** can't read messages or notifications at all.
- **Other editions:** only after you allow it in Android's settings. Messages are read on the phone, the text is deleted
  a day after you have dealt with the entry, and it is never part of a backup.

## Permissions

Internet (the features above), notifications (reminders and alerts you turn on), start after reboot (so reminders
survive it). Notification access or SMS only in the editions that detect payments.

## Security

Backups are encrypted with AES-256 and a key made from your password; without it nobody, including the developer, can
open them. AI keys are encrypted with Android's Keystore. You can lock the app with your fingerprint or screen lock.

## Deleting your data

Delete single entries in the app, or everything by uninstalling it or clearing its data in Android's settings. If Android
asks whether to keep the app's data when you uninstall it, say no. Backups and copies of the AI model you saved elsewhere
stay until you delete them.

## Children

The app isn't directed at children, and it collects no data from anyone.

## Changes and questions

Changes are published on this page. Questions: open an issue, or write to
[@harshal20m](https://github.com/harshal20m).
