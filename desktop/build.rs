use std::{env, fs, path::Path};

/// Puts the tablet app inside the executable, so one file is all a player needs.
/// Without a built APK the program still compiles, and simply does not offer to install.
fn main() {
    let out = env::var("OUT_DIR").unwrap();
    let apk = Path::new("../app/build/outputs/apk/release/app-release.apk");
    println!("cargo:rerun-if-changed={}", apk.display());
    fs::write(Path::new(&out).join("deck.apk"), fs::read(apk).unwrap_or_default()).unwrap();

    let gradle = "../app/build.gradle.kts";
    println!("cargo:rerun-if-changed={gradle}");
    let version = fs::read_to_string(gradle)
        .ok()
        .and_then(|t| t.split("versionName = \"").nth(1)?.split('"').next().map(str::to_owned))
        .unwrap_or_default();
    println!("cargo:rustc-env=DECK_VERSION={version}");

    tauri_build::build()
}
