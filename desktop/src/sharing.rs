//! Sharing the deck on the home network: what the window shows about it and what its buttons do.

use crate::{
    game,
    lan::{self, Hub, Server},
    net::{self, Address},
    own_folder, read_passphrase,
    store::{new_key as fresh_key, Saved},
    update_tray,
};
use qrcode::{Color, EcLevel, QrCode};
use serde::Serialize;
use std::{
    net::Ipv4Addr,
    path::PathBuf,
    sync::{Arc, Mutex},
};
use tauri::{AppHandle, Emitter, Manager, State};

pub struct Sharing {
    hub: Arc<Hub>,
    file: PathBuf,
    saved: Mutex<Saved>,
    server: tokio::sync::Mutex<Option<Server>>,
    /// The port of the running server.
    port: Mutex<Option<u16>>,
    last: Mutex<Option<View>>,
}

#[derive(Clone, PartialEq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct View {
    running: bool,
    /// What the QR code holds, the key included. None when this PC has no private address.
    url: Option<String>,
    qr: Option<Qr>,
    addresses: Vec<Address>,
    address: Option<Ipv4Addr>,
    browsers: usize,
    /// The state of the game as a connected browser sees it.
    game: Option<&'static str>,
    /// A passphrase is stored. The passphrase itself never leaves the program.
    saved: bool,
    at_start: bool,
}

/// The dark modules as an SVG path, one unit each.
#[derive(Clone, PartialEq, Serialize)]
struct Qr {
    size: usize,
    path: String,
}

impl Qr {
    fn of(text: &str) -> Option<Qr> {
        let code = QrCode::with_error_correction_level(text, EcLevel::M).ok()?;
        let size = code.width();
        let mut path = String::new();
        for (y, row) in code.to_colors().chunks(size).enumerate() {
            let mut x = 0;
            for run in row.chunk_by(|a, b| a == b) {
                if run[0] == Color::Dark {
                    path += &format!("M{x} {y}h{n}v1h-{n}z", n = run.len());
                }
                x += run.len();
            }
        }
        Some(Qr { size, path })
    }
}

impl Sharing {
    pub fn new(app: &AppHandle) -> Sharing {
        let file = own_folder(app).join("sharing.bin");
        let saved = Saved::load(&file);
        let handle = app.clone();
        // The connection to the game needs the async runtime around it when it is made.
        let hub = tauri::async_runtime::block_on(async {
            Hub::new(saved.key.clone(), saved.passphrase.clone(), game::address(), move || publish(&handle))
        });
        Sharing {
            hub,
            file,
            saved: Mutex::new(saved),
            server: Default::default(),
            port: Mutex::default(),
            last: Mutex::default(),
        }
    }

    /// How many browsers are connected, or None while sharing is off.
    pub fn browsers(&self) -> Option<usize> {
        self.port.lock().unwrap().map(|_| self.hub.browsers())
    }

    fn view(&self) -> View {
        let saved = self.saved.lock().unwrap();
        let port = *self.port.lock().unwrap();
        let addresses = net::addresses();
        let address = addresses.iter().find(|a| Some(a.ip) == saved.address).or(addresses.first()).map(|a| a.ip);
        let url = port.zip(address).map(|(port, ip)| format!("http://{ip}:{port}/#{}", saved.key));
        View {
            running: port.is_some(),
            qr: url.as_deref().and_then(Qr::of),
            url,
            addresses,
            address,
            browsers: self.hub.browsers(),
            game: self.hub.heard(),
            saved: saved.passphrase.is_some(),
            at_start: saved.at_start,
        }
    }

    /// Changes what is remembered, on disk first.
    fn remember(&self, change: impl FnOnce(&mut Saved)) -> Result<(), String> {
        let mut saved = self.saved.lock().unwrap();
        let mut next = saved.clone();
        change(&mut next);
        next.store(&self.file)?;
        *saved = next;
        Ok(())
    }

    fn use_passphrase(&self, passphrase: String) -> Result<(), String> {
        self.remember(|saved| saved.passphrase = Some(passphrase.clone()))?;
        self.hub.passphrase.send_replace(Some(passphrase));
        Ok(())
    }

    async fn start(&self) -> Result<(), String> {
        let mut server = self.server.lock().await;
        if server.is_none() {
            // The key has to outlive this run before anyone sees it.
            self.remember(|_| {})?;
            let started = Server::start(self.hub.clone(), lan::DECK, Ipv4Addr::UNSPECIFIED.into(), lan::PORTS).await.map_err(|_| "port")?;
            *self.port.lock().unwrap() = Some(started.port);
            *server = Some(started);
        }
        Ok(())
    }

    async fn stop(&self) {
        if let Some(server) = self.server.lock().await.take() {
            *self.port.lock().unwrap() = None;
            server.stop().await;
        }
    }
}

/// Shows the window and the tray what changed, if anything did.
pub fn publish(app: &AppHandle) {
    let sharing = app.state::<Sharing>();
    let mut last = sharing.last.lock().unwrap();
    let now = sharing.view();
    if last.as_ref() != Some(&now) {
        *last = Some(now.clone());
        let _ = app.emit("sharing", now);
        drop(last);
        update_tray(app);
    }
}

pub fn start_if_wanted(app: &AppHandle) {
    // After an update sharing goes on as it was.
    let resume = std::env::args().any(|a| a == crate::update::SHARE);
    if resume || app.state::<Sharing>().saved.lock().unwrap().at_start {
        let app = app.clone();
        tauri::async_runtime::spawn(async move {
            let _ = app.state::<Sharing>().start().await;
            publish(&app);
        });
    }
}

#[tauri::command]
pub fn sharing(state: State<Sharing>) -> View {
    state.view()
}

/// An empty passphrase means the one stored earlier.
#[tauri::command]
pub async fn start_sharing(app: AppHandle, passphrase: String) -> Result<(), String> {
    let sharing = app.state::<Sharing>();
    if !passphrase.trim().is_empty() {
        sharing.use_passphrase(read_passphrase(&passphrase)?)?;
    } else if sharing.saved.lock().unwrap().passphrase.is_none() {
        return Err("no-passphrase".into());
    }
    let result = sharing.start().await;
    publish(&app);
    result
}

#[tauri::command]
pub async fn stop_sharing(app: AppHandle) {
    app.state::<Sharing>().stop().await;
    publish(&app);
}

#[tauri::command]
pub async fn save_passphrase(app: AppHandle, passphrase: String) -> Result<(), String> {
    app.state::<Sharing>().use_passphrase(read_passphrase(&passphrase)?)?;
    publish(&app);
    Ok(())
}

#[tauri::command]
pub async fn new_key(app: AppHandle) -> Result<(), String> {
    let sharing = app.state::<Sharing>();
    let key = fresh_key();
    sharing.remember(|saved| saved.key = key.clone())?;
    sharing.hub.key.send_replace(key);
    publish(&app);
    Ok(())
}

#[tauri::command]
pub async fn choose_address(app: AppHandle, ip: Ipv4Addr) -> Result<(), String> {
    app.state::<Sharing>().remember(|saved| saved.address = Some(ip))?;
    publish(&app);
    Ok(())
}

#[tauri::command]
pub async fn share_at_start(app: AppHandle, on: bool) -> Result<(), String> {
    app.state::<Sharing>().remember(|saved| saved.at_start = on)?;
    publish(&app);
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    /// Draws the path again and compares it with the code.
    #[test]
    fn the_drawing_holds_every_module_of_the_code() {
        let text = format!("http://192.168.178.123:2944/#{}", fresh_key());
        let code = QrCode::with_error_correction_level(&text, EcLevel::M).unwrap();
        let qr = Qr::of(&text).unwrap();
        assert_eq!(qr.size, code.width());
        let mut drawn = vec![Color::Light; qr.size * qr.size];
        for run in qr.path.split_terminator('z') {
            let numbers: Vec<usize> = run.split(|c: char| !c.is_ascii_digit()).filter_map(|n| n.parse().ok()).collect();
            let [x, y, width, ..] = numbers[..] else { panic!("{run}") };
            drawn[y * qr.size + x..][..width].fill(Color::Dark);
        }
        assert!(drawn == code.to_colors());
    }
}
