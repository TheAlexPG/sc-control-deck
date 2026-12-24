# Contributing

Issues and pull requests are welcome. Reports from real flights help most: the ship, the game version, what the deck showed and what the game showed.
Never post your telemetry passphrase.

## Where things are

| Folder | What |
|---|---|
| `shared` | The deck itself. Both `app` and `web` compile this folder, so it may not use Android or browser classes |
| `shared/.../telemetry` | Frame mapping, tracking of threats, jumps and boarding, the demo flight |
| `shared/.../model` | What the screens can show |
| `shared/.../style`, `shared/.../ui` | The look: fourteen makers, instruments, screens, effects. Start with `docs/design/direction.md`. `Form.kt` holds the four arrangements for tablets and phones |
| `shared/.../text` | Every word on the deck, in English, Ukrainian and Russian |
| `app` | What only Android has: the window, the link over USB, the fonts |
| `web` | What only a browser has: the page, the link through Control Deck Link |
| `proto` | RSI's telemetry messages as Kotlin classes |
| `desktop` | Control Deck Link: Rust in `src`, the window in `frontend` |
| `tools/mock-game` | A stand-in for the game, built on RSI's own test server |

What a screen needs from its device is in the two `Platform.kt` files, one in `app` and one in `web`, with the same functions.

## Test without the game

```powershell
$env:PROTOC = "C:\path\to\protoc.exe"
cargo run --manifest-path tools\mock-game\Cargo.toml     # prints PORT <number> and every action it receives
adb reverse tcp:2942 tcp:<number>                        # quit Control Deck Link first, it would restore its own link
```

Enter `test-passphrase` on the tablet. With `MOCK_PORT=<number>` set, `gradlew :app:testDebugUnitTest` also runs the connection tests.

For the browser, start Control Deck Link with `CONTROL_DECK_GAME=127.0.0.1:<number>` and turn on sharing. To look at a layout without any of this, build `:web:deck` and serve `web/build/deck` with any web server: without a
key the page opens the demo flight. Try 1180 x 820, 820 x 1180, 390 x 844 and 844 x 390.

## Rules

- **The player presses, the game acts.** Nothing may send an action by itself. This is RSI's rule and not up for discussion.
- **Never invent data.** A value the game does not report is not drawn. No guessed maximum speed, no fake attitude indicator.
- **No logos and no game art**, also not redrawn.
- **Every language.** New words go into `Strings`, `EnglishStrings`, `UkrainianStrings` and `RussianStrings`; game actions also take `ru` in `ActionTexts.kt`, and the Link window takes all three in `desktop/frontend/texts.js`. Tests catch missing or blank texts, lost placeholders and text written into a screen. See [docs/LOCALIZATION.md](docs/LOCALIZATION.md).
- **Readable first.** `StylesTest` checks the contrast of every style. Status is shown by a shape or a word as well as a colour.
- **Cheap frames.** Telemetry arrives 20 times a second. Static art is rendered once; only live marks redraw.

## Making a release

Only for the maintainer. Raise the version in `app/build.gradle.kts` and `desktop/Cargo.toml`, build the app, the page and the program in that order, then run

```powershell
.\tools\release.ps1 -Key <the signing key>
```

and attach everything in `build\release` to a GitHub release with the tag `v<version>`, marked as the latest. Programs that are already out look at `update.txt` there. If it is missing or not signed with the key in `desktop/src/update.rs`,
nobody is offered the update. In a fork, put your own key and address into that file.

## Adding a manufacturer

Add a style in `Styles.kt`, the class prefix and name in `StyleMatch.kt`, and a demo ship in `DemoFlight.kt`. The tests tell you what is missing.
