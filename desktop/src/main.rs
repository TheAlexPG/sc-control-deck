#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]
//! Control Deck Link: keeps the tablet connected to the game while you play.

mod adb;
mod game;
mod gameini;
mod lan;
mod net;
mod sharing;
mod store;
mod update;

use adb::{Adb, Device};
use game::PORT;
use serde::Serialize;
use sharing::Sharing;
use update::Updates;
use std::{
    net::TcpStream,
    path::PathBuf,
    sync::Mutex,
    time::{Duration, Instant},
};
use tauri::{
    menu::{Menu, MenuItem},
    tray::{MouseButton, MouseButtonState, TrayIconBuilder, TrayIconEvent},
    AppHandle, Emitter, Manager, State, WindowEvent,
};
use tauri_plugin_autostart::ManagerExt;

static APK: &[u8] = include_bytes!(concat!(env!("OUT_DIR"), "/deck.apk"));
const DECK_VERSION: &str = env!("DECK_VERSION");
/// The size the page is designed for, as in tauri.conf.json.
const WIDTH: f64 = 460.0;
const HEIGHT: f64 = 718.0;

#[derive(Clone, Debug, Default, PartialEq, Serialize)]
#[serde(rename_all = "camelCase")]
struct Status {
    /// False until the first look at the cable is over, which takes a few seconds.
    checked: bool,
    adb: bool,
    devices: Vec<Device>,
    /// Serial of the tablet in use.
    tablet: Option<String>,
    /// Version of Control Deck on that tablet.
    installed: Option<String>,
    linked: bool,
    /// Something listens on the telemetry port, so the game is running with telemetry on.
    game: bool,
}

#[derive(Default)]
struct Shared {
    status: Mutex<Status>,
    chosen: Mutex<Option<String>>,
    glossary_checked: Mutex<Option<Instant>>,
    glossary_sent: Mutex<Option<String>>,
}

fn own_folder(app: &AppHandle) -> PathBuf {
    app.path().app_local_data_dir().unwrap_or_else(|_| std::env::temp_dir().join("control-deck-link"))
}

fn find_adb(app: &AppHandle) -> Result<Adb, String> {
    Adb::find(&own_folder(app)).ok_or_else(|| "adb".into())
}

/// The tablet the player picked, or the only sensible one. With several, the one that has the app.
fn pick(devices: &[Device], chosen: Option<&str>, has_app: impl Fn(&str) -> bool) -> Option<String> {
    let allowed: Vec<_> = devices.iter().filter(|d| d.allowed).collect();
    if let Some(d) = allowed.iter().find(|d| Some(d.serial.as_str()) == chosen) {
        return Some(d.serial.clone());
    }
    match allowed.as_slice() {
        [] => None,
        [one] => Some(one.serial.clone()),
        many => many.iter().find(|d| has_app(&d.serial)).map(|d| d.serial.clone()),
    }
}

fn check(app: &AppHandle, shared: &Shared) -> Status {
    let mut status = Status { game: TcpStream::connect_timeout(&game::address(), Duration::from_millis(250)).is_ok(), checked: true, ..Default::default() };
    let Ok(adb) = find_adb(app) else { return status };
    status.adb = true;
    status.devices = adb.devices().unwrap_or_default();
    let chosen = shared.chosen.lock().unwrap().clone();
    status.tablet = pick(&status.devices, chosen.as_deref(), |serial| adb.app_version(serial).is_some());
    if let Some(serial) = &status.tablet {
        status.installed = adb.app_version(serial);
        // Unplugging the cable drops the link, so restore it every time it is missing.
        status.linked = adb.linked(serial, PORT) || (adb.link(serial, PORT).is_ok() && adb.linked(serial, PORT));
    }
    status
}

fn refresh(app: &AppHandle) {
    let shared = app.state::<Shared>();
    let now = check(app, &shared);
    let mut last = shared.status.lock().unwrap();
    if *last != now {
        *last = now.clone();
        drop(last);
        update_tray(app);
        let _ = app.emit("status", now.clone());
    }
    auto_glossary(app, &now);
}

/// If the game's localization folder has a file in the tablet's UI language,
/// copy the English reference and that translation over USB. If none matches,
/// the tablet's Link screen offers the system file picker instead.
fn auto_glossary(app: &AppHandle, status: &Status) {
    let Some(serial) = status.tablet.as_deref() else { return };
    if status.installed.is_none() {
        return;
    }
    let shared = app.state::<Shared>();
    {
        let mut checked = shared.glossary_checked.lock().unwrap();
        if checked.is_some_and(|at| at.elapsed() < Duration::from_secs(15)) {
            return;
        }
        *checked = Some(Instant::now());
    }
    let Ok(adb) = find_adb(app) else { return };
    let Some(locale) = adb.locale(serial) else { return };
    let Some(found) = gameini::find(&locale) else { return };
    let signature = format!(
        "{}|{}|{}|{}",
        serial,
        found.english.display(),
        found.localized.display(),
        std::fs::metadata(&found.localized).ok().and_then(|m| m.modified().ok()).and_then(|t| t.duration_since(std::time::UNIX_EPOCH).ok()).map(|d| d.as_secs()).unwrap_or(0),
    );
    if shared.glossary_sent.lock().unwrap().as_deref() == Some(signature.as_str()) {
        return;
    }
    if adb.push_glossary(serial, &found.english, &found.localized).is_ok() {
        *shared.glossary_sent.lock().unwrap() = Some(signature);
        let _ = adb.open_app(serial);
    }
}

fn update_tray(app: &AppHandle) {
    let newer = app.state::<Updates>().version();
    let text = tray_text(&app.state::<Shared>().status.lock().unwrap(), app.state::<Sharing>().browsers(), newer.as_deref());
    if let Some(tray) = app.tray_by_id("main") {
        let _ = tray.set_tooltip(Some(text));
    }
}

/// `browsers` is None while sharing is off. `newer` is a version that can be installed.
fn tray_text(status: &Status, browsers: Option<usize>, newer: Option<&str>) -> String {
    let usb = if status.linked && status.game { "linked to the game" } else if status.linked { "tablet linked" } else { "waiting for the tablet" };
    let text = match browsers {
        Some(n) if status.linked => format!("{usb}, shared on the network ({n} connected)"),
        Some(n) => format!("shared on the network ({n} connected)"),
        None => usb.into(),
    };
    let newer = newer.map(|v| format!(", version {v} is out")).unwrap_or_default();
    format!("Control Deck Link: {text}{newer}")
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct About {
    version: &'static str,
    deck: &'static str,
    can_install: bool,
    /// The web deck is inside, so browsers can be served.
    web: bool,
    autostart: bool,
    /// An older version has just replaced itself with this one.
    updated: bool,
}

struct Updated(bool);

#[tauri::command]
fn about(app: AppHandle) -> About {
    About {
        version: env!("CARGO_PKG_VERSION"),
        deck: DECK_VERSION,
        can_install: !APK.is_empty(),
        web: !lan::DECK.is_empty(),
        autostart: app.autolaunch().is_enabled().unwrap_or(false),
        updated: app.state::<Updated>().0,
    }
}

#[tauri::command]
fn status(shared: State<Shared>) -> Status {
    shared.status.lock().unwrap().clone()
}

/// Runs a slow tablet job away from the window's thread, then shows the new state at once.
async fn on_tablet(app: AppHandle, job: impl FnOnce(Adb, String) -> Result<(), String> + Send + 'static) -> Result<(), String> {
    let serial = app.state::<Shared>().status.lock().unwrap().tablet.clone().ok_or("tablet")?;
    let adb = find_adb(&app)?;
    tauri::async_runtime::spawn_blocking(move || {
        let result = job(adb, serial);
        refresh(&app);
        result
    })
    .await
    .map_err(|e| e.to_string())?
}

#[tauri::command]
async fn install_deck(app: AppHandle) -> Result<(), String> {
    on_tablet(app, |adb, serial| adb.install(&serial, APK).and_then(|()| adb.open_app(&serial))).await
}

#[tauri::command]
async fn open_deck(app: AppHandle) -> Result<(), String> {
    on_tablet(app, |adb, serial| adb.open_app(&serial)).await
}

/// The game allows up to 128 printable ASCII characters.
fn valid_passphrase(text: &str) -> bool {
    !text.is_empty() && text.len() <= 128 && text.bytes().all(|b| (0x20..0x7f).contains(&b))
}

/// The passphrase as the player typed it, checked.
fn read_passphrase(text: &str) -> Result<String, String> {
    let text = text.trim();
    if valid_passphrase(text) { Ok(text.to_owned()) } else { Err("passphrase".into()) }
}

#[tauri::command]
async fn send_passphrase(app: AppHandle, passphrase: String) -> Result<(), String> {
    let passphrase = read_passphrase(&passphrase)?;
    on_tablet(app, move |adb, serial| adb.pair(&serial, &passphrase)).await
}

#[tauri::command]
async fn download_adb(app: AppHandle) -> Result<(), String> {
    tauri::async_runtime::spawn_blocking(move || {
        adb::download(&own_folder(&app))?;
        refresh(&app);
        Ok(())
    })
    .await
    .map_err(|e| e.to_string())?
}

#[tauri::command]
async fn choose_tablet(app: AppHandle, serial: String) {
    *app.state::<Shared>().chosen.lock().unwrap() = Some(serial);
    let _ = tauri::async_runtime::spawn_blocking(move || refresh(&app)).await;
}

#[tauri::command]
fn set_autostart(app: AppHandle, on: bool) -> Result<(), String> {
    let auto = app.autolaunch();
    if on { auto.enable() } else { auto.disable() }.map_err(|e| e.to_string())
}

/// Windows can enlarge text for every program, which leaves the page less room than the window was
/// designed for. The page reports how much it needs, and the window grows to match.
#[tauri::command]
fn fit_window(window: tauri::WebviewWindow, scale: f64) -> Result<(), String> {
    window.set_size(fitted(scale)).map_err(|e| e.to_string())
}

fn fitted(scale: f64) -> tauri::LogicalSize<f64> {
    let scale = if scale.is_finite() { scale.clamp(1.0, 2.25) } else { 1.0 };
    tauri::LogicalSize::new(WIDTH * scale, HEIGHT * scale)
}

fn show(app: &AppHandle) {
    if let Some(window) = app.get_webview_window("main") {
        let _ = window.unminimize();
        let _ = window.show();
        let _ = window.set_focus();
    }
}

fn main() {
    // Before anything else: only one Control Deck Link may run, and an older one may still be leaving.
    let updated = update::take_over();
    tauri::Builder::default()
        .plugin(tauri_plugin_single_instance::init(|app, _, _| show(app)))
        .plugin(tauri_plugin_autostart::init(tauri_plugin_autostart::MacosLauncher::LaunchAgent, Some(vec!["--hidden"])))
        .manage(Shared::default())
        .manage(Updates::default())
        .manage(Updated(updated))
        .invoke_handler(tauri::generate_handler![
            about, status, install_deck, open_deck, send_passphrase, download_adb, choose_tablet, set_autostart, fit_window,
            sharing::sharing, sharing::start_sharing, sharing::stop_sharing, sharing::save_passphrase, sharing::new_key,
            sharing::choose_address, sharing::share_at_start, update::check_update, update::install_update, update::open_news
        ])
        .setup(|app| {
            app.manage(Sharing::new(app.handle()));
            let open = MenuItem::with_id(app, "open", "Open Control Deck Link", true, None::<&str>)?;
            let quit = MenuItem::with_id(app, "quit", "Quit", true, None::<&str>)?;
            TrayIconBuilder::with_id("main")
                .icon(app.default_window_icon().cloned().expect("the bundle has an icon"))
                .tooltip("Control Deck Link")
                .menu(&Menu::with_items(app, &[&open, &quit])?)
                .show_menu_on_left_click(false)
                .on_menu_event(|app, event| match event.id.as_ref() {
                    "open" => show(app),
                    "quit" => app.exit(0),
                    _ => {}
                })
                .on_tray_icon_event(|tray, event| {
                    if let TrayIconEvent::Click { button: MouseButton::Left, button_state: MouseButtonState::Up, .. } = event {
                        show(tray.app_handle());
                    }
                })
                .build(app)?;
            if !std::env::args().any(|a| a == "--hidden") {
                show(app.handle());
            }
            sharing::start_if_wanted(app.handle());
            let handle = app.handle().clone();
            std::thread::spawn(move || loop {
                refresh(&handle);
                sharing::publish(&handle);
                std::thread::sleep(Duration::from_secs(2));
            });
            Ok(())
        })
        .on_window_event(|window, event| {
            // Closing the window keeps the link alive in the tray. Quit is in the tray menu.
            if let WindowEvent::CloseRequested { api, .. } = event {
                api.prevent_close();
                let _ = window.hide();
            }
        })
        .run(tauri::generate_context!())
        .expect("Control Deck Link could not start");
}

#[cfg(test)]
mod tests {
    use super::*;

    fn device(serial: &str, allowed: bool) -> Device {
        Device { serial: serial.into(), model: serial.into(), allowed }
    }

    #[test]
    fn one_tablet_needs_no_choice() {
        assert_eq!(pick(&[device("a", true)], None, |_| false), Some("a".into()));
        assert_eq!(pick(&[device("a", false)], None, |_| true), None);
        assert_eq!(pick(&[], Some("a"), |_| true), None);
    }

    #[test]
    fn with_a_phone_plugged_in_too_it_does_not_guess() {
        let both = [device("phone", true), device("tablet", true)];
        assert_eq!(pick(&both, None, |_| false), None);
        assert_eq!(pick(&both, None, |s| s == "tablet"), Some("tablet".into()));
        assert_eq!(pick(&both, Some("phone"), |s| s == "tablet"), Some("phone".into()));
        assert_eq!(pick(&both, Some("gone"), |s| s == "tablet"), Some("tablet".into()));
    }

    #[test]
    fn the_window_grows_with_enlarged_text_but_never_shrinks() {
        assert_eq!(fitted(1.0), tauri::LogicalSize::new(460.0, 718.0));
        assert_eq!(fitted(1.5), tauri::LogicalSize::new(690.0, 1077.0));
        assert_eq!(fitted(0.4), fitted(1.0));
        assert_eq!(fitted(f64::NAN), fitted(1.0));
        assert_eq!(fitted(9.0), fitted(2.25));
    }

    #[test]
    fn the_tray_says_when_the_deck_is_shared() {
        let mut status = Status { game: true, ..Default::default() };
        assert_eq!(tray_text(&status, None, None), "Control Deck Link: waiting for the tablet");
        assert_eq!(tray_text(&status, Some(2), None), "Control Deck Link: shared on the network (2 connected)");
        status.linked = true;
        assert_eq!(tray_text(&status, Some(0), None), "Control Deck Link: linked to the game, shared on the network (0 connected)");
        // Windows cuts longer tooltips.
        let longest = tray_text(&status, Some(6), Some("10.10.10"));
        assert!(longest.ends_with(", version 10.10.10 is out") && longest.len() < 128, "{longest}");
    }

    #[test]
    fn passphrases_follow_the_game_rules() {
        assert!(valid_passphrase("MySecret123"));
        assert!(!valid_passphrase(""));
        assert!(!valid_passphrase("фраза"));
        assert!(!valid_passphrase(&"x".repeat(129)));
    }
}
