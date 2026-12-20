//! Looks for a newer Control Deck Link on GitHub and, when the player says so, puts it in place.
//!
//! Every release has a small file, update.txt, with its version and the hash of the program, and a
//! signature of that file. The key that signs is not on GitHub, so nobody who gets into the account there
//! can hand this program something else to run.

use crate::adb::{run, system};
use ed25519_compact::{PublicKey, Signature};
use sha2::{Digest, Sha256};
use std::{
    env, fs,
    path::{Path, PathBuf},
    process::Command,
    sync::Mutex,
    time::Duration,
};
use tauri::{AppHandle, Manager, State};
use windows::Win32::{
    Foundation::CloseHandle,
    System::Threading::{OpenProcess, WaitForSingleObject, PROCESS_SYNCHRONIZE},
};

const RELEASES: &str = "https://github.com/TheAlexPG/sc-control-deck/releases";
const PROGRAM: &str = "control-deck-link.exe";
const KEY: &str = "d499b9a651d7774084644c640e7a4781b47b8e9016222cf295be4e9d9abd6e95";
/// The first argument of a program that takes over from an older one, followed by the process to wait for.
const AFTER: &str = "--after";
pub const SHARE: &str = "--share";

#[derive(Clone, Debug, PartialEq)]
struct Release {
    version: String,
    sha256: String,
}

/// The newer release that the last look found.
#[derive(Default)]
pub struct Updates(Mutex<Option<Release>>);

impl Updates {
    pub fn version(&self) -> Option<String> {
        self.0.lock().unwrap().as_ref().map(|r| r.version.clone())
    }
}

/// Reads update.txt, if it was signed with the key.
fn read(text: &[u8], signature: &[u8], key: &str) -> Option<Release> {
    let key = PublicKey::from_slice(&unhex(key)?).ok()?;
    key.verify(text, &Signature::from_slice(signature).ok()?).ok()?;
    let text = std::str::from_utf8(text).ok()?;
    let field = |name: &str| text.lines().find_map(|l| l.strip_prefix(name)?.strip_prefix(' ')).map(str::to_owned);
    let release = Release { version: field("version")?, sha256: field("sha256")? };
    (text.starts_with("control-deck-link\n") && number(&release.version).is_some()).then_some(release)
}

/// "0.12.3" as numbers that can be compared.
fn number(version: &str) -> Option<[u32; 3]> {
    let parts: Vec<u32> = version.split('.').map(|p| p.parse().ok()).collect::<Option<_>>()?;
    parts.try_into().ok()
}

fn newer(version: &str, than: &str) -> bool {
    matches!((number(version), number(than)), (Some(a), Some(b)) if a > b)
}

fn unhex(text: &str) -> Option<Vec<u8>> {
    text.as_bytes().chunks(2).map(|two| u8::from_str_radix(std::str::from_utf8(two).ok()?, 16).ok()).collect()
}

/// `CONTROL_DECK_UPDATES` points the program at a stand-in on this PC. The signature is checked all the same.
fn releases() -> String {
    env::var("CONTROL_DECK_UPDATES").ok().filter(|u| u.starts_with("http://127.0.0.1:")).unwrap_or(RELEASES.into())
}

fn fetch(url: &str, to: &Path, largest: u64, seconds: u64) -> Result<(), String> {
    let only = if url.starts_with("https:") { "=https" } else { "=http" };
    let (largest, limit) = (largest.to_string(), Duration::from_secs(seconds));
    let mut curl = Command::new(system("curl.exe"));
    curl.args(["-fsSL", "--proto", only, "--connect-timeout", "10", "--max-filesize", &largest, "-o"]).arg(to).arg(url);
    run(&mut curl, limit).map(drop)
}

/// Asks GitHub for the newest release. None means that this is it.
fn look(folder: &Path) -> Result<Option<Release>, String> {
    let offline = |_| "update-offline".to_owned();
    fs::create_dir_all(folder).map_err(|_| "update-folder")?;
    let (text, signature) = (folder.join("update.txt"), folder.join("update.txt.sig"));
    let latest = format!("{}/latest/download", releases());
    fetch(&format!("{latest}/update.txt"), &text, 4096, 30).map_err(offline)?;
    fetch(&format!("{latest}/update.txt.sig"), &signature, 4096, 30).map_err(offline)?;
    let release = read(&fs::read(&text).unwrap_or_default(), &fs::read(&signature).unwrap_or_default(), KEY);
    let _ = (fs::remove_file(text), fs::remove_file(signature));
    let release = release.ok_or("update-broken")?;
    Ok(newer(&release.version, env!("CARGO_PKG_VERSION")).then_some(release))
}

/// Where the running program is, and the names its successor and predecessor have for a moment.
struct Place {
    exe: PathBuf,
    new: PathBuf,
    old: PathBuf,
}

impl Place {
    fn of(exe: PathBuf) -> Place {
        Place { new: exe.with_extension("new.exe"), old: exe.with_extension("old.exe"), exe }
    }

    /// Downloads into the program's own folder, so that the swap is only two renames.
    fn download(&self, release: &Release) -> Result<(), String> {
        fs::write(&self.new, b"").map_err(|_| "update-folder")?;
        let url = format!("{}/download/v{}/{PROGRAM}", releases(), release.version);
        let result = fetch(&url, &self.new, 200_000_000, 900).map_err(|_| "update-offline").and_then(|()| {
            let bytes = fs::read(&self.new).map_err(|_| "update-folder")?;
            let hash: String = Sha256::digest(&bytes).iter().map(|b| format!("{b:02x}")).collect();
            if hash == release.sha256 { Ok(()) } else { Err("update-broken") }
        });
        if result.is_err() {
            let _ = fs::remove_file(&self.new);
        }
        result.map_err(Into::into)
    }

    /// Windows lets a running program be renamed, though not overwritten. `start` runs the new one, and
    /// when anything fails the old one is put back.
    fn swap(&self, start: impl FnOnce(&Path) -> bool) -> Result<(), String> {
        let _ = fs::remove_file(&self.old);
        let moved = fs::rename(&self.exe, &self.old).is_ok();
        if moved && fs::rename(&self.new, &self.exe).is_ok() && start(&self.exe) {
            return Ok(());
        }
        if moved {
            let _ = fs::remove_file(&self.exe);
            let _ = fs::rename(&self.old, &self.exe);
        }
        let _ = fs::remove_file(&self.new);
        Err("update-folder".into())
    }
}

/// At the start of the program. Waits for the version that started this one to leave, then removes it.
/// Says whether there was one.
pub fn take_over() -> bool {
    let args: Vec<String> = env::args().collect();
    let before = args.iter().position(|a| a == AFTER).and_then(|i| args.get(i + 1)?.parse::<u32>().ok());
    if let Some(id) = before {
        // SAFETY: the handle comes from OpenProcess and is closed once.
        unsafe {
            if let Ok(process) = OpenProcess(PROCESS_SYNCHRONIZE, false, id) {
                WaitForSingleObject(process, 15_000);
                let _ = CloseHandle(process);
            }
        }
    }
    if let Ok(exe) = env::current_exe() {
        let _ = fs::remove_file(Place::of(exe).old);
    }
    before.is_some()
}

/// The version of a newer release, or None.
#[tauri::command]
pub async fn check_update(app: AppHandle) -> Result<Option<String>, String> {
    let folder = crate::own_folder(&app);
    let found = tauri::async_runtime::spawn_blocking(move || look(&folder)).await.map_err(|e| e.to_string())??;
    let version = found.as_ref().map(|r| r.version.clone());
    *app.state::<Updates>().0.lock().unwrap() = found;
    crate::update_tray(&app);
    Ok(version)
}

/// Replaces this program with the release found before, and starts it. Only the Update key calls this.
#[tauri::command]
pub async fn install_update(app: AppHandle, updates: State<'_, Updates>) -> Result<(), String> {
    let release = updates.0.lock().unwrap().clone().ok_or("update-offline")?;
    let sharing = app.state::<crate::sharing::Sharing>().browsers().is_some();
    tauri::async_runtime::spawn_blocking(move || {
        let place = Place::of(env::current_exe().map_err(|_| "update-folder")?);
        place.download(&release)?;
        place.swap(|exe| {
            let mut next = Command::new(exe);
            next.args([AFTER, &std::process::id().to_string()]);
            if sharing {
                next.arg(SHARE);
            }
            next.spawn().is_ok()
        })
    })
    .await
    .map_err(|e| e.to_string())??;
    app.exit(0);
    Ok(())
}

/// Opens the list of releases in the player's browser.
#[tauri::command]
pub fn open_news() -> Result<(), String> {
    Command::new("explorer.exe").arg(RELEASES).spawn().map(drop).map_err(|e| e.to_string())
}

#[cfg(test)]
mod tests {
    use super::*;
    use ed25519_compact::{KeyPair, Seed};

    fn hex(bytes: &[u8]) -> String {
        bytes.iter().map(|b| format!("{b:02x}")).collect()
    }

    fn signed(text: &str) -> (Vec<u8>, String) {
        let pair = KeyPair::from_seed(Seed::new([7; 32]));
        (pair.sk.sign(text, None).to_vec(), hex(&*pair.pk))
    }

    #[test]
    fn only_what_the_key_signed_is_believed() {
        let text = "control-deck-link\nversion 1.2.3\nsha256 abc\n";
        let (signature, key) = signed(text);
        assert_eq!(read(text.as_bytes(), &signature, &key), Some(Release { version: "1.2.3".into(), sha256: "abc".into() }));
        assert_eq!(read(text.replace("abc", "abd").as_bytes(), &signature, &key), None);
        assert_eq!(read(text.as_bytes(), &signature[1..], &key), None);
        assert_eq!(read(text.as_bytes(), &signature, KEY), None);
        for odd in ["something-else\nversion 1.2.3\nsha256 abc\n", "control-deck-link\nversion 1.2\nsha256 abc\n", "control-deck-link\nversion 1.2.3\n", ""] {
            let (signature, key) = signed(odd);
            assert_eq!(read(odd.as_bytes(), &signature, &key), None, "{odd}");
        }
    }

    #[test]
    fn an_older_or_the_same_version_is_no_update() {
        assert!(newer("0.3.1", "0.3.0") && newer("0.10.0", "0.9.9") && newer("1.0.0", "0.99.99"));
        assert!(!newer("0.3.0", "0.3.0") && !newer("0.2.9", "0.3.0") && !newer("new", "0.3.0"));
        assert!(number(env!("CARGO_PKG_VERSION")).is_some());
    }

    #[test]
    fn a_failed_swap_puts_the_old_program_back() {
        let folder = env::temp_dir().join(format!("control-deck-swap-{}", std::process::id()));
        fs::create_dir_all(&folder).unwrap();
        let place = Place::of(folder.join("my link.exe"));
        let is = |path: &Path, text: &str| fs::read_to_string(path).is_ok_and(|t| t == text);
        fs::write(&place.exe, "old").unwrap();

        fs::write(&place.new, "new").unwrap();
        assert!(place.swap(|_| false).is_err());
        assert!(is(&place.exe, "old") && !place.new.exists() && !place.old.exists());

        assert!(place.swap(|_| panic!("there is nothing to start")).is_err());
        assert!(is(&place.exe, "old"));

        fs::write(&place.new, "new").unwrap();
        assert!(place.swap(|exe| is(exe, "new")).is_ok());
        assert!(is(&place.exe, "new") && is(&place.old, "old"));
        fs::remove_dir_all(folder).unwrap();
    }
}
