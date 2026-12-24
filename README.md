<div align="center">

# Control Deck

### Your tablet, iPad or phone becomes the cockpit of the ship you are flying

A live control panel for Star Citizen, as an Android app or in any browser on your home network.
Board a Drake and it turns to rusted steel. Board an Origin and it is porcelain.

![Android](https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white)
![Browser](https://img.shields.io/badge/Browser-iPad%2C%20phone%2C%20PC-1E88E5?logo=safari&logoColor=white)
![Kotlin](https://img.shields.io/badge/Jetpack%20Compose-Kotlin-7F52FF?logo=kotlin&logoColor=white)
![Windows](https://img.shields.io/badge/Windows%20link-Rust%20%2B%20Tauri-24C8DB?logo=tauri&logoColor=white)
![License](https://img.shields.io/badge/license-MIT-blue)

![Control Deck in four of its fourteen styles, under fire and in quantum travel](docs/images/hero.jpg)

</div>

> **Unofficial fan project.** Control Deck is independent. It is not endorsed or supported by Roberts Space Industries or Cloud Imperium Games.

## What it does

- **Fourteen cockpits.** Each ship manufacturer has its own instrument, materials and light. The deck changes by itself when you board, or you pick a style and keep it.
- **Shields and hull at a glance.** Your ship stands between its shield faces. You see which side is weak, whether it is falling, and how the hull holds.
- **Warnings you cannot miss.** Missiles, hits, collisions, a lost shield face and a critical hull take over the screen. A hit lights the side it came from.
- **Quantum travel as a journey.** A small ship moves along the route with the time and distance left, while the main instrument opens into a warp tunnel and its electronics glitch.
- **Keys that work.** Landing gear, lights, ATC, quantum drive, power, flight assists: every action the game offers, up to 191 of them. Pin the ones you use.
- **A boarding moment.** Take the pilot seat and the cockpit assembles around you, each maker in its own way.
- **On foot too.** Vitals, surroundings, location, balance and the tracked contract.
- **Any screen.** An app for Android tablets, or a page in the browser of an iPad, a phone or another computer. Upright or on its side.
- **English, Ukrainian and Russian**, and a demo flight to look around without the game.

![Alarms, quantum travel, systems and the style showroom](docs/images/screens.jpg)

![The deck on an upright tablet and on two phones](docs/images/anywhere.jpg)

## See it move

Recorded on a Xiaomi Pad 5 during a simulated flight.

**Quantum travel** in a Drake, a Mirai, an Esperia and a Banu

![The main instrument of four makers turning into a warp tunnel](docs/images/quantum.gif)

**Boarding** a Drake, a Mirai and an Origin

![The cockpit assembling itself in three styles](docs/images/boarding.gif)

**Under fire** in an Aegis

![Hits from several sides followed by a missile warning](docs/images/alarm.gif)

To turn the motion off, switch off **Display effects** on the Link screen.

### Languages

The deck and Control Deck Link speak English, Ukrainian and Russian. Pick a language on the deck's Link screen or with the `EN` / `УКР` / `РУС` switch in the Link window; the choice is saved and applied at once. English is the default for an unknown or missing choice. See [docs/LOCALIZATION.md](docs/LOCALIZATION.md) for where the strings live, how to add a language or a text, checks, and the proposal for generated Star Citizen style `locales/<lang>.ini` files.

## Get started

You need a PC with Star Citizen 5.0 or newer. Download **control-deck-link.exe** from [Releases](../../releases/latest) and start it.

In the game open **Options > Comms, FOIP, VR & Head Tracking**, turn on **Game Telemetry** and **Game Telemetry Actions**, and copy **Game Telemetry Passphrase**. Then choose one of two ways.

### Android tablet, over USB

The fastest link, and nothing goes through the network. Needs Android 10 or newer and a cable.

1. Connect the tablet and allow USB debugging. [How to turn it on](https://developer.android.com/studio/debug/dev-options)
2. Press **Install** in the program and confirm on the tablet.
3. Paste the passphrase into the program and press **Send to tablet**.

From then on just plug in the tablet. The program waits in the tray and restores the link whenever the cable is reconnected.

### iPad, phone or another computer, in the browser

Nothing to install on the device. It has to be on the same network as the PC.

1. In the program choose **Browser**, paste the passphrase and press **Start**. Windows asks once about the firewall: allow it for the kind of network your PC is on. Many homes are set to *public* there.
2. Scan the QR code with the device's camera.
3. On an iPad or iPhone, **Share > Add to Home Screen** opens the deck full screen from then on.

Sharing is off until you start it. The QR code carries an access key, and **New key** locks out every device that has the old one. The connection inside your network is not encrypted, so share only on a network you trust.

<img src="docs/images/link.jpg" width="700" alt="Control Deck Link with the cable and the browser side">

### Updates

When a newer version is out, Control Deck Link shows it under the title bar. Press **Update**, and it downloads the new program, checks that it was signed by this project, and restarts. The tablet app is inside, so the program then offers
to update the tablet too. A browser gets the new deck when you reload the page. Nothing is installed without your press.

**Good to know**

- If a device cannot open the page, check that it is on the same network and that the Windows firewall allows Control Deck Link on it.
- Windows may warn about an unknown publisher, because the program has no paid signing certificate. The source is here and you can build it yourself.
- On Xiaomi tablets also turn on **Install via USB** in the developer options.
- The program uses Google's `adb`. If you do not have it, it offers to download it from Google.

## Your data

The deck talks to the game through the official [Star Citizen Telemetry API](https://developers.robertsspaceindustries.com/sc/sdk/5.0.0/telemetry/). With a tablet on the cable, everything stays
between your PC and that tablet. In a browser it travels through your home network, only after you turn sharing on, only to devices with the access key, and only to addresses inside the network. No game data is sent anywhere else, there are no
accounts and no analytics, and the page loads nothing from the internet.

Once a day, and when it starts, the program asks GitHub for the number of the newest version. It sends nothing about you or the game. Switch off **Look for updates** to stop that.

The tablet app stores the passphrase and your settings. Uninstalling it deletes both. For the browser the passphrase stays on the PC, encrypted for your Windows account. The browser stores the access key and your settings.

## What the game does not allow

- **Power levels.** Systems can be switched on and off. The game neither reports nor accepts how much power a component gets.
- **Cargo, targets and radar contacts** are not in the telemetry.
- **Some ground vehicles.** For a Tumbril Cyclone the game names the seat but sends no speed, shields or hull. The deck then shows the vehicle, its style and the keys, and says what is missing.
- **Automation.** An action is sent only when you press a key. RSI's terms forbid anything else, and so does this project.

Tested with Star Citizen 5.0.205 (LIVE) on a Xiaomi Pad 5. The browser version was tested in Chrome and in WebKit, the engine of Safari, with a simulated game. The API is new and may change between game versions. If something stops working after a patch, please [open an issue](../../issues).

## Build it

| Part | Where | Needs |
|---|---|---|
| Tablet app | `app/`, `shared/` | JDK 21, Android SDK 37.2 |
| Page for the browser | `web/`, `shared/` | JDK 21 |
| Windows program | `desktop/` | Rust, Visual Studio C++ tools |
| Stand-in for the game | `tools/mock-game/` | Rust, `protoc` |

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleRelease   # the tablet app
.\gradlew.bat :web:deck                                      # the page for the browser
.\desktop\build.ps1                                         # the Windows program, with both inside
```

The mock game streams a Drake and then an Origin, so the whole chain can be tested without Star Citizen. With `--show` it plays the two-minute flight from the animations above. See [CONTRIBUTING](CONTRIBUTING.md).

```
Star Citizen ──gRPC──▶ 127.0.0.1:2942 ─┬─adb reverse, USB──▶ 127.0.0.1:2942 on the tablet ──▶ Control Deck
                                       └─Control Deck Link ──WebSocket, home network──▶ Control Deck in a browser
```

## License

The code is open source under the [MIT License](LICENSE).

Two parts have their own terms, included in `third_party/`:

- The telemetry `.proto` files come from the [Star Citizen SDK](https://github.com/cig-oss/starcitizen-sdk) and fall under the Star Citizen Developer Terms and Licence. These terms also apply to any tool that connects
  to the game. Among other things, such tools must stay free of charge.
- The fonts are under the SIL Open Font License.

Control Deck contains no game artwork or logos. Every instrument is drawn in code. Star Citizen®, Roberts Space Industries® and Cloud Imperium® are registered trademarks of Cloud Imperium Rights LLC and Cloud Imperium Rights Ltd.
Ship and manufacturer names are used only to describe compatibility.
