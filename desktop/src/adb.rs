//! Everything that talks to the tablet, through Google's adb.

use serde::Serialize;
use std::{
    env, fs,
    os::windows::process::CommandExt,
    path::{Path, PathBuf},
    process::{Command, Stdio},
    time::{Duration, Instant},
};

pub const PACKAGE: &str = "app.controldeck";
const ACTIVITY: &str = "app.controldeck/.MainActivity";
/// Only the app itself and adb can read this folder on Android 11 and newer.
const PAIR_FILE: &str = "/sdcard/Android/data/app.controldeck/files/pair.txt";
const GLOSSARY_FILES: &str = "/sdcard/Android/data/app.controldeck/files";
const GLOSSARY_EN: &str = "/sdcard/Android/data/app.controldeck/files/global-en.ini";
const GLOSSARY_LOCALIZED: &str = "/sdcard/Android/data/app.controldeck/files/global-localized.ini";
const PLATFORM_TOOLS: &str = "https://dl.google.com/android/repository/platform-tools-latest-windows.zip";
const NO_WINDOW: u32 = 0x0800_0000;

#[derive(Clone, Debug, PartialEq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Device {
    pub serial: String,
    pub model: String,
    /// False until the player accepts USB debugging on the device.
    pub allowed: bool,
}

pub struct Adb(PathBuf);

impl Adb {
    /// Looks where Android Studio, winget and this program put it, then on PATH.
    pub fn find(own: &Path) -> Option<Adb> {
        let sdk = env::var_os("LOCALAPPDATA").map(|p| PathBuf::from(p).join("Android/Sdk/platform-tools/adb.exe"));
        let home = env::var_os("ANDROID_HOME").map(|p| PathBuf::from(p).join("platform-tools/adb.exe"));
        let path = env::var_os("PATH").into_iter().flat_map(|p| env::split_paths(&p).collect::<Vec<_>>()).map(|d| d.join("adb.exe"));
        [Some(own.join("platform-tools/adb.exe")), home, sdk]
            .into_iter()
            .flatten()
            .chain(path)
            .find(|p| p.is_file())
            .map(Adb)
    }

    fn run(&self, args: &[&str], limit: Duration) -> Result<String, String> {
        run(Command::new(&self.0).args(args), limit)
    }

    fn on(&self, serial: &str, args: &[&str], secs: u64) -> Result<String, String> {
        self.run(&[&["-s", serial], args].concat(), Duration::from_secs(secs))
    }

    pub fn devices(&self) -> Result<Vec<Device>, String> {
        self.run(&["devices", "-l"], Duration::from_secs(10)).map(|t| parse_devices(&t))
    }

    pub fn linked(&self, serial: &str, port: u16) -> bool {
        self.on(serial, &["reverse", "--list"], 5).is_ok_and(|t| parse_reverse(&t, port))
    }

    pub fn link(&self, serial: &str, port: u16) -> Result<(), String> {
        let p = format!("tcp:{port}");
        self.on(serial, &["reverse", &p, &p], 5).map(drop)
    }

    /// The tablet's UI language, used to pick the matching game localization.
    pub fn locale(&self, serial: &str) -> Option<String> {
        self.on(serial, &["shell", "getprop", "persist.sys.locale"], 5)
            .ok()
            .map(|s| s.trim().to_owned())
            .filter(|s| !s.is_empty())
    }

    /// Copies the selected game `global.ini` pair into the app's own USB folder.
    /// MainActivity reloads them in onNewIntent/onResume.
    pub fn push_glossary(&self, serial: &str, english: &Path, localized: &Path) -> Result<(), String> {
        self.on(serial, &["shell", "mkdir", "-p", GLOSSARY_FILES], 10)?;
        self.on(serial, &["push", &english.to_string_lossy(), GLOSSARY_EN], 30)?;
        self.on(serial, &["push", &localized.to_string_lossy(), GLOSSARY_LOCALIZED], 30).map(drop)
    }

    /// The installed version of Control Deck, or None when it is not there.
    pub fn app_version(&self, serial: &str) -> Option<String> {
        parse_version(&self.on(serial, &["shell", "dumpsys", "package", PACKAGE], 8).ok()?)
    }

    pub fn install(&self, serial: &str, apk: &[u8]) -> Result<(), String> {
        let file = env::temp_dir().join(format!("control-deck-{}.apk", std::process::id()));
        fs::write(&file, apk).map_err(|e| e.to_string())?;
        // The tablet may ask the player to confirm, so leave time to walk over to it.
        let result = self.on(serial, &["install", "-r", &file.to_string_lossy()], 120);
        let _ = fs::remove_file(&file);
        match result {
            Ok(t) if t.contains("Success") => Ok(()),
            Ok(t) | Err(t) => Err(install_error(&t).to_owned()),
        }
    }

    pub fn open_app(&self, serial: &str) -> Result<(), String> {
        self.on(serial, &["shell", "am", "start", "-n", ACTIVITY], 10).map(drop)
    }

    /// Hands the passphrase over as a file, so it never appears on a command line. The app reads
    /// the file when it comes to the front, then deletes it.
    pub fn pair(&self, serial: &str, passphrase: &str) -> Result<(), String> {
        let file = env::temp_dir().join(format!("control-deck-pair-{}.txt", std::process::id()));
        fs::write(&file, passphrase).map_err(|e| e.to_string())?;
        let sent = self.on(serial, &["push", &file.to_string_lossy(), PAIR_FILE], 10);
        let _ = fs::remove_file(&file);
        sent?;
        self.open_app(serial)
    }
}

/// Downloads Google's platform-tools with the curl and tar that ship with Windows.
pub fn download(own: &Path) -> Result<(), String> {
    fs::create_dir_all(own).map_err(|e| e.to_string())?;
    let zip = own.join("platform-tools.zip");
    run(
        Command::new(system("curl.exe")).args(["-fsSL", "--proto", "=https", "-o"]).arg(&zip).arg(PLATFORM_TOOLS),
        Duration::from_secs(180),
    )?;
    let unpacked = run(Command::new(system("tar.exe")).arg("-xf").arg(&zip).arg("-C").arg(own), Duration::from_secs(60));
    let _ = fs::remove_file(&zip);
    unpacked.map(drop)
}

/// One of the tools that come with Windows.
pub fn system(tool: &str) -> PathBuf {
    PathBuf::from(env::var_os("SystemRoot").unwrap_or("C:\\Windows".into())).join("System32").join(tool)
}

/// Runs to the end or kills the process, so a stuck cable cannot hang the program.
pub fn run(command: &mut Command, limit: Duration) -> Result<String, String> {
    let mut child = command
        .creation_flags(NO_WINDOW)
        .stdin(Stdio::null())
        .stdout(Stdio::piped())
        .stderr(Stdio::piped())
        .spawn()
        .map_err(|e| e.to_string())?;
    // Read on other threads: a full pipe would block the child and look like a hang.
    let mut out = child.stdout.take().unwrap();
    let mut err = child.stderr.take().unwrap();
    let out = std::thread::spawn(move || std::io::read_to_string(&mut out).unwrap_or_default());
    let err = std::thread::spawn(move || std::io::read_to_string(&mut err).unwrap_or_default());
    let started = Instant::now();
    let status = loop {
        match child.try_wait().map_err(|e| e.to_string())? {
            Some(status) => break status,
            None if started.elapsed() > limit => {
                let _ = child.kill();
                let _ = child.wait();
                return Err("timeout".into());
            }
            None => std::thread::sleep(Duration::from_millis(30)),
        }
    };
    // The first adb call starts a server that keeps the pipes open, so do not wait for them forever.
    let finish = |t: std::thread::JoinHandle<String>| {
        let until = Instant::now() + Duration::from_secs(2);
        while !t.is_finished() && Instant::now() < until {
            std::thread::sleep(Duration::from_millis(10));
        }
        if t.is_finished() { t.join().unwrap_or_default() } else { String::new() }
    };
    let (out, err) = (finish(out), finish(err));
    if status.success() { Ok(out) } else { Err(format!("{out}{err}").trim().to_owned()) }
}

fn parse_devices(text: &str) -> Vec<Device> {
    text.lines()
        .filter_map(|line| {
            let mut words = line.split_whitespace();
            let (serial, state) = (words.next()?, words.next()?);
            if !matches!(state, "device" | "unauthorized") {
                return None;
            }
            let model = words.find_map(|w| w.strip_prefix("model:")).unwrap_or(serial).replace('_', " ");
            Some(Device { serial: serial.into(), model, allowed: state == "device" })
        })
        .collect()
}

fn parse_reverse(text: &str, port: u16) -> bool {
    let p = format!("tcp:{port}");
    text.lines().any(|l| l.split_whitespace().skip(1).eq([p.as_str(), p.as_str()]))
}

fn parse_version(text: &str) -> Option<String> {
    text.lines().find_map(|l| l.trim().strip_prefix("versionName=")).map(str::to_owned)
}

/// A short code that the window translates.
fn install_error(text: &str) -> &'static str {
    if text.contains("USER_RESTRICTED") {
        "refused"
    } else if text.contains("UPDATE_INCOMPATIBLE") || text.contains("signatures do not match") {
        "signature"
    } else if text.contains("INSUFFICIENT_STORAGE") {
        "storage"
    } else if text.contains("timeout") {
        "timeout"
    } else {
        "failed"
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn reads_allowed_and_waiting_devices() {
        let text = "List of devices attached\n* daemon started successfully\n\
            abc123                 device product:nabu_global model:21051182G device:nabu transport_id:1\n\
            def456                 unauthorized transport_id:2\n\
            ghi789                 offline transport_id:3\n\n";
        assert_eq!(
            parse_devices(text),
            vec![
                Device { serial: "abc123".into(), model: "21051182G".into(), allowed: true },
                Device { serial: "def456".into(), model: "def456".into(), allowed: false },
            ]
        );
    }

    #[test]
    fn only_the_right_port_counts_as_linked() {
        assert!(parse_reverse("UsbFfs tcp:2942 tcp:2942\r\n", 2942));
        assert!(!parse_reverse("UsbFfs tcp:2942 tcp:50760\n", 2942));
        assert!(!parse_reverse("", 2942));
    }

    #[test]
    fn finds_the_installed_version() {
        assert_eq!(parse_version("Packages:\n    versionCode=1 minSdk=29\n    versionName=0.1.0\n"), Some("0.1.0".into()));
        assert_eq!(parse_version("Unable to find package: app.controldeck"), None);
    }

    #[test]
    fn explains_why_an_install_failed() {
        assert_eq!(install_error("Failure [INSTALL_FAILED_USER_RESTRICTED: Install canceled by user]"), "refused");
        assert_eq!(install_error("Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE: ...]"), "signature");
        assert_eq!(install_error("something new"), "failed");
    }

    #[test]
    fn a_stuck_command_is_stopped() {
        let started = Instant::now();
        let result = run(Command::new("ping").args(["-n", "30", "127.0.0.1"]), Duration::from_millis(300));
        assert_eq!(result, Err("timeout".into()));
        assert!(started.elapsed() < Duration::from_secs(5));
    }
}
