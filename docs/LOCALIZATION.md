# Localization

Control Deck speaks **English**, **Ukrainian** and **Russian** in the tablet app, the browser deck and the Link window on Windows.

| Language | Tag | Deck (`Strings`) | Link window (`texts.js`) |
|---|---|---|---|
| English | `en` | `EnglishStrings` | `texts.en` |
| Ukrainian | `uk` | `UkrainianStrings` | `texts.uk` |
| Russian | `ru` | `RussianStrings` | `texts.ru` |

## Choose a language

- **Deck (Android and browser):** open **Link** and pick a language in the Language panel: `English`, `Українська` or `Русский`. The change applies at once, including an open demo flight. The choice is saved as `language=<tag>` by `DeckViewModel`: in the tablet's preferences or in `localStorage["deck.language"]` in a browser. There is no automatic system-language detection: a missing or unknown value stays English.
- **Link window (Windows):** use the `EN` / `УКР` / `РУС` switch in the header. The window is redrawn immediately and the choice is saved in `localStorage["language"]`. `chooseLanguage` in `desktop/frontend/language.js` restores it; missing or unknown values stay English.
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

## Proposal for maintainers: community language files like Star Citizen

Star Citizen keeps each language in `Data\Localization\<lang>\global.ini`: plain UTF-8 `key=value` lines. Control Deck deliberately uses typed strings instead, because the compiler and tests can then prove that no language is missing a text. That architecture should stay.

To make community translation easier, I suggest an **optional, generated export** rather than a second hand-written dictionary or a runtime loader in this change:

- A small maintainer tool or Gradle task exports the live dictionaries to `locales/<tag>.ini` in UTF-8, one `key=value` per line, with namespaced keys such as `deck.navFlight=Полёт`, `deck.action.v_lights=Внешнее освещение` and `link.desktop.errors.adb=adb не найден.`. Generated files are never edited as the source of truth; they are rebuilt from `Strings`, `ActionTexts` and `texts.js` when those change.
- CI compares every exported language against `locales/en.ini`: same keys, non-empty values, identical `{placeholders}`. A community patch can then be reviewed as a familiar `.ini` diff, or fed into a generator that updates the typed dictionaries, with the same tests as today.
- If hot-reloadable community packs are wanted later, an external loader could sit behind an opt-in switch and reuse the same validator. It is not needed for English, Ukrainian or Russian to work in the app now, so this PR keeps the simpler compiled path.
