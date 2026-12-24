# Localization

Control Deck speaks **English**, **Ukrainian** and **Russian** in the tablet app, the browser deck and the Link window on Windows.

| Language | Tag | Deck (`Strings`) | Link window (`texts.js`) |
|---|---|---|---|
| English | `en` | `EnglishStrings` | `texts.en` |
| Ukrainian | `uk` | `UkrainianStrings` | `texts.uk` |
| Russian | `ru` | `RussianStrings` | `texts.ru` |

## Choose a language

- **Deck (Android and browser):** open **Link** and pick a language in the Language panel: `English`, `Українська` or `Русский`. The change applies at once, including an open demo flight. The choice is saved as `language=<tag>` by `DeckViewModel`: in the tablet's preferences or in `localStorage["deck.language"]` in a browser. On a first Android launch with no saved choice the app follows the tablet's UI locale (`Preferences.read`, e.g. `ru-RU` → Russian); a saved choice always wins and unknown system languages fall back to English.
- **Link window (Windows):** use the `EN` / `УКР` / `РУС` switch in the header. The window is redrawn immediately and the choice is saved in `localStorage["language"]`. `chooseLanguage` in `desktop/frontend/language.js` restores it; a first launch without a saved value follows the Windows/WebView locale, unknown values stay English.
- Both `Language.of` and `chooseLanguage` also accept a locale with a region, such as `ru-RU`, `RU_ru` or `uk-UA`, and use its language part. Unknown tags fall back to English.

The product name, ship and manufacturer names, game settings and game actions are shown as the game or the brand writes them. The native Windows tray tooltip and menu are outside the deck dictionaries and remain English, as they were for Ukrainian.

## Where the words live

- **Deck:** `shared/kotlin/app/controldeck/text/`. `Strings.kt` is the interface, `EnglishStrings.kt`, `UkrainianStrings.kt` and `RussianStrings.kt` are the dictionaries, and `Language` lists the tags and autonyms. Game action and category names are in `ActionTexts.kt`; each entry now holds `en`, `uk` and `ru`. An id that the game adds later is still shown as readable English by `ActionNames`.
- **Number formats:** English uses `.` for decimals and `,` for thousands. Ukrainian and Russian use a decimal comma; Ukrainian groups thousands with a thin space and Russian with a non-breaking space. Russian distances use `млн км` and `тыс. км`.
- **Link window:** `desktop/frontend/texts.js` holds flat texts plus `gameStates` and `errors`. `desktop/frontend/app.js` applies them with `t(key, values)`, and `data-text` / `data-label` attributes in `index.html`. Placeholders such as `{n}`, `{v}`, `{model}` and `{e}` must keep the same names in every language.
- **No web deck:** the static fallback page in `desktop/src/lan.rs` has a line for each of the three languages.

## Add or change a text

1. **Deck:** add a member to `Strings.kt` and implement it in all three `*Strings.kt` files. The build fails until every language has it. For a game action or category, add `ru "…"` to its existing `("English" uk "Українська" …)` entry in `ActionTexts.kt`.
2. **Link window:** add the key to `texts.en`, `texts.uk` and `texts.ru` in `texts.js` and keep every `{placeholder}`. Use `data-text` / `data-label` in `index.html` or `t("key")` in `app.js`; do not write sentences straight into a screen.
3. Keep game-sent names, units and technical tokens (`NAV`, `SCM`, `Stealth`, `VTOL`, `G-Safe`, `ESP`, `mobiGlas`, `lead`, `lag`, `IFCS`, …) untranslated.
4. Run the checks below.

## Add a new language

The dictionaries are typed and compiled into the app. There is no runtime locale-file loader, and adding a language does not require one.

1. **Deck:** create `YourStrings.kt` implementing `Strings`, then add `Your("xx", "Autonym", YourStrings)` to `Language` in `Strings.kt`. The Link screen builds its buttons from `Language.entries`, so the new button appears automatically. Check whether `decimal`, `grouped` and `distance` need your separators and units.
2. **Game actions:** `ActionTexts.Pair` and its `uk` / `ru` helpers currently name three languages explicitly. Add a field and a helper for yours, extend `Strings.action` / `category`, and fill it in for all 210 entries in `ActionTexts.kt`. If many more languages are planned, a `Map<String, String>` keyed by tag is the natural replacement; the existing dictionaries do not have to be rewritten for that.
3. **Link window:** add `xx: { … }` to `texts.js` with the same keys as English, then add a `<button data-language="xx" lang="xx" title="Autonym" aria-label="Autonym">…</button>` to `.languages` in `index.html`. `app.js` saves and restores the tag and `chooseLanguage` accepts any key present in `texts`; adjust the header width in `style.css` if the new label is wider.
4. **Tests and docs:** update the explicit language lists in `app/src/test/java/app/controldeck/LanguageTest.kt` and `desktop/tests/texts.test.mjs`, plus the tables here and in `README.md`.

## Checks

```powershell
.\gradlew.bat :app:testDebugUnitTest          # LanguageTest and the rest of the shared/Android unit tests
.\gradlew.bat :web:deck                       # compiles the shared deck for the browser
node --test desktop/tests                     # Link window dictionaries, placeholders, switch and fallback
node --check desktop/frontend/app.js
node --check desktop/frontend/texts.js
node --check desktop/frontend/language.js
```

`LanguageTest` reflects every deck string, every action and category id in `en`, `uk` and `ru`, checks that key sets match, no value is blank, Ukrainian and Russian are Cyrillic (apart from the technical allowlist), English has no Cyrillic, placeholders match, locale tags are parsed and the format helpers keep their arguments. `noScreenHasItsOwnText` still rejects text written directly into a screen. The Node tests do the same for the Link window, check that every visible switch language has a button, and exercise saved-choice restoration and the English fallback.

## Optional game glossary: importing Star Citizen's `global.ini`

The app's own interface is translated by the typed dictionaries above. Separately, Control Deck can use **the player's own game localization files** for the game-provided display names in the live telemetry: ship name/manufacturer, quantum origin and destination, seat, location hierarchy, jurisdiction, contract title/giver/objective, weapon group and weapon names. This is optional and never changes the interface language.

Star Citizen stores translations as UTF-8 `key=value` files in `data/Localization/<language>/global.ini`. Telemetry sends English display text, not keys, so the importer reads two files from the same game release — `english/global.ini` and the wanted language's `global.ini` — and indexes English value → translated value for identical keys. It deliberately skips ambiguous values (one English word translated differently in different contexts), multi-line story text, templates with placeholders and very long paragraphs; unknown strings are shown exactly as sent. Proper names/brands that are identical in both files stay unchanged.

### How a file is found or chosen

- **On the PC (Control Deck Link):** every ~15 seconds while a tablet with Control Deck is linked, Link looks for the game localization in `%STAR_CITIZEN_PATH%`, the default `Program Files\Roberts Space Industries\StarCitizen\{LIVE,PTU,EPTU}`, `%LOCALAPPDATA%\StarCitizen\{LIVE,PTU}`, `StarCitizen\Local\LIVE` and common `X:\StarCitizen`, `X:\Games\StarCitizen`, `X:\Program Files\...` layouts on local drives. It reads the tablet's locale with `adb shell getprop persist.sys.locale` and picks the folder matching it (Russian → `russian*`, German → `german*`, Korean → `korean*`, Ukrainian → `ukrain*`, and so on). When found, it copies the two files into the app's USB folder as `global-en.ini` and `global-localized.ini`, then brings the app to the front; Android picks them up in `onNewIntent`/`onResume`. If several game channels exist, the environment variables `STAR_CITIZEN_PATH`, `CONTROLDECK_GLOBAL_INI_EN` (English reference path) and `CONTROLDECK_GLOBAL_INI` (localized file path) select a particular pair.
- **On the tablet:** on resume/launch the app automatically uses files in its private `filesDir`, its external app files folder (`Android/data/app.controldeck/files/global-en.ini` + `global-localized.ini`), or a copied `StarCitizen/{LIVE,PTU}/data/Localization` tree in tablet storage.
- **If nothing is found:** the **Link** screen on the tablet shows a **Game localization / Локализация игры** panel with “No game global.ini found…” and the **Choose global.ini / Выбрать global.ini** button. The system document picker opens; choose any language's localized `global.ini` (Russian, German, Korean, French… — it need not be Russian and need not match the interface language). If the English reference is not stored yet, the button changes to **Choose English global.ini / Выбрать английский global.ini** and the picker opens for the original English file. Both files are copied into the app's private storage, so following launches load them automatically. **Clear / Очистить** forgets the imported pair.

The implementation is pure Kotlin in `shared/kotlin/app/controldeck/text/GameGlossary.kt` (JVM, Android and Kotlin/JS compatible), with Android file handling in `app/src/main/java/app/controldeck/glossary/GlossaryFiles.kt` and MainActivity's `OpenDocument` contracts, and PC detection/push in `desktop/src/gameini.rs`, `adb.rs` and `main.rs`. `GameGlossaryTest` covers unambiguous values, whitespace/case, ambiguous/multi-line/template skipping, localized state mapping, and keeping ids/className/player name intact.

**Privacy and licences:** the game files are read locally from the player's installation or chosen on the device; they are not downloaded, modified, committed to this repository or bundled into the APK/exe. The repository's glossary tables remain small manually curated references. Other languages can use the same importer by selecting their own `global.ini`; no new app UI language is required to display translated game names.

## Proposal for maintainers: community language files like Star Citizen

Star Citizen keeps each language in `Data\Localization\<lang>\global.ini`: plain UTF-8 `key=value` lines. Control Deck deliberately uses typed strings instead, because the compiler and tests can then prove that no language is missing a text. That architecture should stay.

To make community translation easier, I suggest an **optional, generated export** rather than a second hand-written dictionary or a runtime loader in this change:

- A small maintainer tool or Gradle task exports the live dictionaries to `locales/<tag>.ini` in UTF-8, one `key=value` per line, with namespaced keys such as `deck.navFlight=Полёт`, `deck.action.v_lights=Внешнее освещение` and `link.desktop.errors.adb=adb не найден.`. Generated files are never edited as the source of truth; they are rebuilt from `Strings`, `ActionTexts` and `texts.js` when those change.
- CI compares every exported language against `locales/en.ini`: same keys, non-empty values, identical `{placeholders}`. A community patch can then be reviewed as a familiar `.ini` diff, or fed into a generator that updates the typed dictionaries, with the same tests as today.
- If hot-reloadable community packs are wanted later, an external loader could sit behind an opt-in switch and reuse the same validator. It is not needed for English, Ukrainian or Russian to work in the app now, so this PR keeps the simpler compiled path.
