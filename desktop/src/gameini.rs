//! Finds Star Citizen's own `global.ini` files on this PC.
//!
//! The game ships `data/Localization/<language>/global.ini`; the English file
//! supplies the keys/display text and a second language supplies the same keys
//! translated. Link pushes both to the tablet, where the app uses them as a
//! display-name dictionary. Nothing is downloaded or modified in the game.

use std::{
    env, fs,
    path::{Path, PathBuf},
};

#[derive(Clone, Debug)]
pub struct Found {
    pub english: PathBuf,
    pub localized: PathBuf,
}

pub fn find(locale: &str) -> Option<Found> {
    let tag = locale.trim().to_lowercase().split(['-', '_']).next().unwrap_or("").to_string();
    if tag.is_empty() || tag == "en" {
        return None;
    }
    let english = match env::var_os("CONTROLDECK_GLOBAL_INI_EN") {
        Some(path) => PathBuf::from(path),
        None => roots().into_iter().find_map(|root| {
            let p = root.join("data/Localization/english/global.ini");
            usable(&p).then_some(p)
        })?,
    };
    let localized = match env::var_os("CONTROLDECK_GLOBAL_INI") {
        Some(path) => PathBuf::from(path),
        None => {
            let base = english.parent()?.parent()?;
            let dirs = fs::read_dir(base).ok()?;
            dirs.flatten()
                .map(|entry| entry.path())
                .filter(|path| path.is_dir() && matches_language(path, &tag))
                .map(|dir| dir.join("global.ini"))
                .find(|file| usable(file))?
        }
    };
    if !usable(&english) || !usable(&localized) || english == localized {
        return None;
    }
    Some(Found { english, localized })
}

fn usable(path: &Path) -> bool {
    fs::metadata(path).is_ok_and(|m| m.is_file() && (1024..=64 * 1024 * 1024).contains(&m.len()))
}

fn matches_language(dir: &Path, tag: &str) -> bool {
    let name = dir.file_name().and_then(|s| s.to_str()).unwrap_or("").to_lowercase();
    let known: &[&str] = match tag {
        "ru" => &["russian", "russ", "russia", "ru"],
        "uk" => &["ukrain", "uk"],
        "de" => &["german", "deutsch", "de"],
        "fr" => &["french", "franc", "fr"],
        "es" => &["spanish", "espa", "es"],
        "it" => &["italian", "italiano", "it"],
        "pl" => &["polish", "polski", "pl"],
        "pt" => &["portug", "pt"],
        "ja" => &["japan", "ja"],
        "ko" => &["korean", "ko"],
        "zh" => &["chinese", "zh"],
        _ => return name == tag || name.starts_with(&format!("{tag}_")),
    };
    known.iter().any(|k| name == *k || name.starts_with(k)) || name == tag || name.starts_with(&format!("{tag}_"))
}

fn roots() -> Vec<PathBuf> {
    let mut out = Vec::new();
    if let Some(path) = env::var_os("STAR_CITIZEN_PATH") {
        out.push(PathBuf::from(path));
    }
    for key in ["ProgramFiles", "ProgramFiles(x86)"] {
        if let Some(base) = env::var_os(key) {
            for channel in ["LIVE", "PTU", "EPTU"] {
                out.push(PathBuf::from(&base).join("Roberts Space Industries/StarCitizen").join(channel));
            }
        }
    }
    if let Some(base) = env::var_os("LOCALAPPDATA") {
        for channel in ["LIVE", "PTU"] {
            out.push(PathBuf::from(&base).join("StarCitizen").join(channel));
        }
    }
    // The launcher lets the player install the game on any drive. Check the
    // common layouts without requiring a registry value or a running launcher.
    for drive in b'C'..=b'Z' {
        let root = format!("{}:\\", drive as char);
        for relative in [
            "StarCitizen/LIVE",
            "StarCitizen/PTU",
            "StarCitizen/Local/LIVE",
            "Games/StarCitizen/LIVE",
            "Program Files/Roberts Space Industries/StarCitizen/LIVE",
            "Program Files/Roberts Space Industries/StarCitizen/PTU",
        ] {
            let path = PathBuf::from(&root).join(relative);
            if !out.contains(&path) {
                out.push(path);
            }
        }
    }
    out
}

#[cfg(test)]
mod tests {
    use super::matches_language;
    use std::path::Path;

    #[test]
    fn a_localization_folder_matches_the_tablet_language() {
        assert!(matches_language(Path::new("russian"), "ru"));
        assert!(matches_language(Path::new("russian_(russia)"), "ru"));
        assert!(matches_language(Path::new("german_(germany)"), "de"));
        assert!(matches_language(Path::new("korean_(south_korea)"), "ko"));
        assert!(!matches_language(Path::new("english"), "ru"));
        assert!(!matches_language(Path::new("german_(germany)"), "ru"));
    }
}
