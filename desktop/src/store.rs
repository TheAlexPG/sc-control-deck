//! What network sharing remembers, encrypted for this Windows user.

use serde::{Deserialize, Serialize};
use std::{fs, net::Ipv4Addr, path::Path, ptr, slice};
use windows::{
    core::PCWSTR,
    Win32::{
        Foundation::{LocalFree, HLOCAL},
        Security::Cryptography::{CryptProtectData, CryptUnprotectData, CRYPTPROTECT_UI_FORBIDDEN, CRYPT_INTEGER_BLOB},
    },
};

/// Has no Debug on purpose: the passphrase and the key must not end up in a message.
#[derive(Clone, Deserialize, Serialize)]
pub struct Saved {
    pub passphrase: Option<String>,
    /// What a browser must know to connect.
    pub key: String,
    /// The address the player picked.
    pub address: Option<Ipv4Addr>,
    /// Start sharing together with the program.
    pub at_start: bool,
}

impl Saved {
    /// A missing or unreadable file gives a fresh start with a new key.
    pub fn load(file: &Path) -> Saved {
        fs::read(file)
            .ok()
            .and_then(|bytes| unprotect(&bytes))
            .and_then(|text| serde_json::from_slice(&text).ok())
            .unwrap_or_else(|| Saved { passphrase: None, key: new_key(), address: None, at_start: false })
    }

    pub fn store(&self, file: &Path) -> Result<(), String> {
        let text = serde_json::to_vec(self).map_err(|e| e.to_string())?;
        let bytes = protect(&text).ok_or("DPAPI")?;
        if let Some(folder) = file.parent() {
            fs::create_dir_all(folder).map_err(|e| e.to_string())?;
        }
        // Written aside first, so a crash cannot leave half a file and with it a lost key.
        let aside = file.with_extension("new");
        fs::write(&aside, bytes).and_then(|()| fs::rename(&aside, file)).map_err(|e| e.to_string())
    }
}

/// 128 random bits as text that fits in a web address.
pub fn new_key() -> String {
    let mut bytes = [0u8; 16];
    getrandom::fill(&mut bytes).expect("Windows has random numbers");
    bytes.iter().map(|b| format!("{b:02x}")).collect()
}

fn blob(bytes: &[u8]) -> CRYPT_INTEGER_BLOB {
    CRYPT_INTEGER_BLOB { cbData: bytes.len() as u32, pbData: bytes.as_ptr().cast_mut() }
}

/// SAFETY: `out` must come from a DPAPI call that succeeded.
unsafe fn take(out: CRYPT_INTEGER_BLOB) -> Vec<u8> {
    let bytes = slice::from_raw_parts(out.pbData, out.cbData as usize).to_vec();
    LocalFree(Some(HLOCAL(out.pbData.cast())));
    bytes
}

fn protect(bytes: &[u8]) -> Option<Vec<u8>> {
    let mut out = CRYPT_INTEGER_BLOB { cbData: 0, pbData: ptr::null_mut() };
    // SAFETY: Windows only reads `bytes`, and fills `out` when it succeeds.
    unsafe {
        CryptProtectData(&blob(bytes), PCWSTR::null(), None, None, None, CRYPTPROTECT_UI_FORBIDDEN, &mut out).ok()?;
        Some(take(out))
    }
}

fn unprotect(bytes: &[u8]) -> Option<Vec<u8>> {
    let mut out = CRYPT_INTEGER_BLOB { cbData: 0, pbData: ptr::null_mut() };
    // SAFETY: as above.
    unsafe {
        CryptUnprotectData(&blob(bytes), None, None, None, None, CRYPTPROTECT_UI_FORBIDDEN, &mut out).ok()?;
        Some(take(out))
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn remembers_everything_but_never_in_the_clear() {
        let file = std::env::temp_dir().join(format!("control-deck-test-{}", std::process::id())).join("sharing.bin");
        let saved = Saved { passphrase: Some("MySecret123".into()), key: new_key(), address: Some([192, 168, 0, 10].into()), at_start: true };
        saved.store(&file).unwrap();
        let bytes = fs::read(&file).unwrap();
        for secret in ["MySecret123", &saved.key] {
            assert!(!bytes.windows(secret.len()).any(|w| w == secret.as_bytes()));
        }
        let back = Saved::load(&file);
        assert!(back.passphrase == saved.passphrase && back.key == saved.key && back.address == saved.address && back.at_start);

        fs::write(&file, b"broken").unwrap();
        let fresh = Saved::load(&file);
        assert!(fresh.passphrase.is_none() && fresh.key != saved.key && !fresh.at_start);
        fs::remove_dir_all(file.parent().unwrap()).unwrap();
    }

    #[test]
    fn keys_are_long_random_and_safe_in_an_address() {
        let key = new_key();
        assert_eq!(key.len(), 32);
        assert!(key.bytes().all(|b| b.is_ascii_alphanumeric()));
        assert_ne!(key, new_key());
    }
}
