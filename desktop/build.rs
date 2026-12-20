use flate2::{write::GzEncoder, Compression};
use std::{
    collections::hash_map::DefaultHasher,
    env,
    fmt::Write as _,
    fs,
    hash::{Hash, Hasher},
    io::Write as _,
    path::{Path, PathBuf},
};

/// Puts the tablet app and the web deck inside the executable, so one file is all a player needs.
/// Without them the program still compiles, and simply does not offer what is missing.
fn main() {
    let out = PathBuf::from(env::var("OUT_DIR").unwrap());
    let apk = Path::new("../app/build/outputs/apk/release/app-release.apk");
    println!("cargo:rerun-if-changed={}", apk.display());
    fs::write(out.join("deck.apk"), fs::read(apk).unwrap_or_default()).unwrap();

    let gradle = "../app/build.gradle.kts";
    println!("cargo:rerun-if-changed={gradle}");
    let version = fs::read_to_string(gradle)
        .ok()
        .and_then(|t| t.split("versionName = \"").nth(1)?.split('"').next().map(str::to_owned))
        .unwrap_or_default();
    println!("cargo:rustc-env=DECK_VERSION={version}");

    let web = Path::new("../web/build/deck");
    println!("cargo:rerun-if-changed={}", web.display());
    embed(web, &out);

    tauri_build::build()
}

/// Writes deck.rs, a list of `File` with everything in the folder.
fn embed(web: &Path, out: &Path) {
    let mut files = Vec::new();
    collect(web, &mut files);
    files.sort();
    let mut list = String::from("&[\n");
    for (i, file) in files.iter().enumerate() {
        let plain = fs::read(file).unwrap();
        let mut packer = GzEncoder::new(Vec::new(), Compression::best());
        packer.write_all(&plain).unwrap();
        let packed = packer.finish().unwrap();
        // Pictures and the like are compressed already and gain next to nothing. Browsers ask for videos
        // in pieces, which does not go together with gzip.
        let video = file.extension().is_some_and(|e| e == "mp4" || e == "webm");
        let gzip = !video && packed.len() < plain.len() / 10 * 9;
        let body = out.join(format!("deck-{i}"));
        fs::write(&body, if gzip { &packed } else { &plain }).unwrap();

        let mut hash = DefaultHasher::new();
        plain.hash(&mut hash);
        let etag = format!("\"{:016x}\"", hash.finish());
        let path = file.strip_prefix(web).unwrap().to_str().expect("file names are UTF-8").replace('\\', "/");
        writeln!(list, "File {{ path: {path:?}, etag: {etag:?}, gzip: {gzip}, body: include_bytes!({body:?}) }},").unwrap();
    }
    list.push(']');
    fs::write(out.join("deck.rs"), list).unwrap();
}

fn collect(folder: &Path, files: &mut Vec<PathBuf>) {
    for entry in fs::read_dir(folder).into_iter().flatten().flatten() {
        let path = entry.path();
        if path.is_dir() { collect(&path, files) } else { files.push(path) }
    }
}
