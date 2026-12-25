# Add your language

The app speaks English, Hindi (हिन्दी) and Marathi (मराठी). You can ask for another language, or translate the app yourself. You don't need to know how to program.

## Ask for a language

[Open a request](https://github.com/harshal20m/accurate-money-tracker/issues/new?template=language.yml) and say which language you'd like. If someone already asked for it, add a 👍 there.

## Report a wrong or odd text

[Open a request](https://github.com/harshal20m/accurate-money-tracker/issues/new?template=language.yml) with the text as you see it and how it should read. A screenshot helps, but hide your amounts first (Settings → Hide amounts).

## Translate it yourself

1. Open [`app/src/main/res/values/strings.xml`](../app/src/main/res/values/strings.xml). It holds every English text.
2. Copy it to `app/src/main/res/values-xx/strings.xml`, where `xx` is your language's [two-letter code](https://en.wikipedia.org/wiki/List_of_ISO_639_language_codes): `gu` for Gujarati, `ta` for Tamil, `bn` for Bengali.
3. Translate the text between `>` and `</string>`. Leave the `name="..."` as it is.
4. Send it as a pull request, or attach the file to a [request](https://github.com/harshal20m/accurate-money-tracker/issues/new?template=language.yml) if you've never made one.

You don't have to finish. What's missing is shown in English, so delete the lines you didn't translate.

### Please keep

| What | Why |
|---|---|
| `%1$s`, `%2$d`, `%%` | The app puts names and amounts there. You may move them to where your language needs them, but use each one. |
| `\n`, `\'`, `\"` | A new line, and quotes. An apostrophe always needs the `\` before it. |
| Lines with `translatable="false"` | Names and links. Delete them from your file. |
| Texts whose name starts with `chat_`, `fact_`, `tips_`, `make_`, `made_` or `ask_` | What the app itself says in Tell AI. It understands English and Hinglish, so these stay in English. Delete them from your file. |

Short everyday words are best, the way people around you talk about money. Buttons have little room.

### For developers

- Add the code to `AppLanguage.supported` in `ui/AppLocale.kt`.
- `./gradlew testGithubDebugUnitTest --tests '*LanguagesTest*'` checks that no placeholder got lost.
- Amounts keep the digits 0-9 and the lakh grouping in every language. If the test complains about that, look at `MoneyFormatter`, which already helps Marathi.

## Rights

The app is [source-available](../LICENSE.md), not open source. By sending a translation you say that you wrote it yourself and that it may be used, changed and published as part of Accurate Money Tracker.
