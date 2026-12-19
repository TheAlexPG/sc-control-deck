# Contributing

Issues and pull requests are welcome. Reports from real flights help most: the ship, the game version, what the deck showed and what the game showed.
Never post your telemetry passphrase.

## Where things are

| Folder | What |
|---|---|
| `app/.../telemetry` | Link to the game, frame mapping, tracking of threats, jumps and boarding, the demo flight |
| `app/.../model` | What the screens can show |
| `app/.../style`, `app/.../ui` | The look: fourteen makers, instruments, screens, effects. Start with `docs/design/direction.md` |
| `app/.../text` | Every word on the tablet, in both languages |
| `desktop` | Control Deck Link: Rust in `src`, the window in `frontend` |
| `tools/mock-game` | A stand-in for the game, built on RSI's own test server |

## Test without the game

```powershell
$env:PROTOC = "C:\path\to\protoc.exe"
cargo run --manifest-path tools\mock-game\Cargo.toml     # prints PORT <number> and every action it receives
adb reverse tcp:2942 tcp:<number>                        # quit Control Deck Link first, it would restore its own link
```

Enter `test-passphrase` on the tablet. With `MOCK_PORT=<number>` set, `gradlew :app:testDebugUnitTest` also runs the connection tests.

## Rules

- **The player presses, the game acts.** Nothing may send an action by itself. This is RSI's rule and not up for discussion.
- **Never invent data.** A value the game does not report is not drawn. No guessed maximum speed, no fake attitude indicator.
- **No logos and no game art**, also not redrawn.
- **Both languages.** New words go into `Strings`, `EnglishStrings` and `UkrainianStrings`. Tests catch text written into a screen.
- **Readable first.** `StylesTest` checks the contrast of every style. Status is shown by a shape or a word as well as a colour.
- **Cheap frames.** Telemetry arrives 20 times a second. Static art is rendered once; only live marks redraw.

## Adding a manufacturer

Add a style in `Styles.kt`, the class prefix and name in `StyleMatch.kt`, and a demo ship in `DemoFlight.kt`. The tests tell you what is missing.
