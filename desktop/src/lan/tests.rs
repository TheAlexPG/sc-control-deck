use super::*;
use crate::game::Raw;
use axum::{body::Body, extract::Request, routing::post};
use futures_util::{stream, Stream};
use std::{
    net::Ipv4Addr,
    sync::atomic::{AtomicU16, Ordering},
};
use tokio::{
    io::{AsyncReadExt, AsyncWriteExt},
    net::TcpStream,
};
use tokio_tungstenite::{
    connect_async,
    tungstenite::{self, protocol::frame::coding::CloseCode},
    MaybeTlsStream, WebSocketStream,
};
use tonic::server::Grpc;

const KEY: &str = "0123456789abcdef0123456789abcdef";
const PASSPHRASE: &str = "test-passphrase";
/// Not valid protobuf on purpose: nobody on the way may look inside.
const STRANGE: &[u8] = &[0xff, 0x00, 0x80, 0x0a, 0xff, 0xff, 0x01];

static PAGE: &[File] = &[
    File { path: "index.html", etag: "\"1\"", gzip: false, body: b"<p>deck" },
    File { path: "app/deck.wasm", etag: "\"2\"", gzip: true, body: &[0x1f, 0x8b, 1, 2, 3] },
    File { path: "awake.mp4", etag: "\"3\"", gzip: false, body: b"0123456789" },
];

/// Speaks gRPC like the game does and writes down the actions it receives.
#[derive(Default)]
struct FakeGame {
    frames: Vec<Bytes>,
    actions: Mutex<Vec<Bytes>>,
    streams: Mutex<usize>,
}

impl FakeGame {
    fn check<T>(request: &tonic::Request<T>) -> Result<(), Status> {
        let right = request.metadata().get("authorization").is_some_and(|v| *v == format!("Bearer {PASSPHRASE}"));
        if right { Ok(()) } else { Err(Status::unauthenticated("wrong")) }
    }

    fn stream(&self, request: tonic::Request<Bytes>) -> Result<tonic::Response<impl Stream<Item = Result<Bytes, Status>>>, Status> {
        *self.streams.lock().unwrap() += 1;
        Self::check(&request)?;
        let frames = stream::iter(self.frames.clone()).then(|f| async {
            sleep(Duration::from_millis(1)).await;
            Ok(f)
        });
        Ok(tonic::Response::new(Box::pin(frames.chain(stream::pending()))))
    }

    fn answer(&self, method: &str, request: tonic::Request<Bytes>) -> Result<tonic::Response<Bytes>, Status> {
        Self::check(&request)?;
        let message = request.into_inner();
        if method == LIST {
            assert!(message.is_empty());
            return Ok(tonic::Response::new(STRANGE.into()));
        }
        self.actions.lock().unwrap().push(message.clone());
        if message == "forbidden" { Err(Status::permission_denied("no")) } else { Ok(tonic::Response::new(message)) }
    }

    async fn run(self) -> (Arc<FakeGame>, SocketAddr) {
        let game = Arc::new(self);
        let of = |method: &'static str| {
            let game = game.clone();
            post(move |request: Request| async move {
                let service = tower::service_fn(move |r| std::future::ready(game.answer(method, r)));
                Grpc::new(Raw).unary(service, request).await.map(Body::new)
            })
        };
        let streaming = game.clone();
        let app = Router::new()
            .route("/sc.game.telemetry.v1.GameTelemetryService/ListTriggerableActions", of(LIST))
            .route("/sc.game.telemetry.v1.GameTelemetryService/TriggerGameAction", of(TRIGGER))
            .route(
                "/sc.game.telemetry.v1.GameTelemetryService/TelemetryStream",
                post(move |request: Request| async move {
                    let service = tower::service_fn(move |r| std::future::ready(streaming.stream(r)));
                    Grpc::new(Raw).server_streaming(service, request).await.map(Body::new)
                }),
            );
        let listener = TcpListener::bind((Ipv4Addr::LOCALHOST, 0)).await.unwrap();
        let address = listener.local_addr().unwrap();
        tokio::spawn(async move { axum::serve(listener, app).await });
        (game, address)
    }
}

async fn serve(passphrase: Option<&str>, game: SocketAddr) -> (Arc<Hub>, Server) {
    let hub = Hub::new(KEY.into(), passphrase.map(Into::into), game, || {});
    let server = Server::start(hub.clone(), PAGE, Ipv4Addr::LOCALHOST.into(), 0..=0).await.unwrap();
    (hub, server)
}

struct Browser(WebSocketStream<MaybeTlsStream<TcpStream>>);

impl Browser {
    async fn open(server: &Server, first: &str) -> Browser {
        let (mut socket, _) = connect_async(format!("ws://127.0.0.1:{}/link", server.port)).await.unwrap();
        socket.send(first.into()).await.unwrap();
        Browser(socket)
    }

    /// The next message, or None once the server has hung up.
    async fn next(&mut self) -> Option<tungstenite::Message> {
        loop {
            match timeout(Duration::from_secs(8), self.0.next()).await.expect("the server is silent") {
                Some(Ok(tungstenite::Message::Ping(_))) => {}
                Some(Ok(message)) => return Some(message),
                Some(Err(_)) | None => return None,
            }
        }
    }

    async fn text(&mut self) -> String {
        loop {
            match self.next().await.expect("hung up") {
                tungstenite::Message::Text(text) => return text.to_string(),
                tungstenite::Message::Binary(_) => {}
                other => panic!("{other:?}"),
            }
        }
    }

    async fn binary(&mut self, kind: u8) -> Bytes {
        loop {
            match self.next().await.expect("hung up") {
                tungstenite::Message::Binary(bytes) if bytes[0] == kind => return bytes,
                _ => {}
            }
        }
    }

    async fn send(&mut self, kind: u8, id: u32, message: &[u8]) {
        let bytes = [&[kind][..], &id.to_be_bytes(), message].concat();
        self.0.send(tungstenite::Message::Binary(bytes.into())).await.unwrap();
    }
}

/// An address where nothing listens, another one each time. It is below the ports that Windows hands out
/// by itself, or a test that runs at the same time could get it.
fn nobody() -> SocketAddr {
    static NEXT: AtomicU16 = AtomicU16::new(29500);
    (Ipv4Addr::LOCALHOST, NEXT.fetch_add(1, Ordering::Relaxed)).into()
}

#[tokio::test]
async fn only_the_right_key_opens_the_link() {
    let (hub, server) = serve(None, nobody()).await;
    let mut wrong = Browser::open(&server, "key 0123456789abcdef0123456789abcdee").await;
    assert_eq!(wrong.text().await, "refused");
    assert!(matches!(wrong.next().await, Some(tungstenite::Message::Close(_)) | None));
    assert!(Browser::open(&server, "hello").await.next().await.is_none());
    assert_eq!(hub.browsers(), 0);

    let mut right = Browser::open(&server, &format!("key {KEY}")).await;
    assert_eq!(right.text().await, "ok");
    assert_eq!(right.text().await, "game no-passphrase");
    assert_eq!((hub.browsers(), hub.heard()), (1, Some("no-passphrase")));

    hub.key.send_replace("another".into());
    assert!(right.next().await.is_none());
    assert_eq!(Browser::open(&server, &format!("key {KEY}")).await.text().await, "refused");
    assert_eq!(Browser::open(&server, "key another").await.text().await, "ok");
}

#[tokio::test]
async fn everything_passes_through_unchanged() {
    let frames = vec![Bytes::from_static(STRANGE), Bytes::new(), Bytes::from(vec![7; 70_000])];
    let (game, address) = FakeGame { frames: frames.clone(), ..Default::default() }.run().await;
    let (hub, server) = serve(Some(PASSPHRASE), address).await;
    let mut browser = Browser::open(&server, &format!("key {KEY}")).await;
    for expected in ["ok", "game connecting", "game live"] {
        assert_eq!(browser.text().await, expected);
    }
    for frame in &frames {
        assert_eq!(browser.binary(FRAME).await[1..], frame[..]);
    }
    assert_eq!(hub.heard(), Some("live"));

    browser.send(ASK_LIST, 0x0102_0304, &[]).await;
    assert_eq!(browser.binary(ANSWER).await, [&[ANSWER, 1, 2, 3, 4, 0], STRANGE].concat());

    browser.send(ASK_TRIGGER, 7, STRANGE).await;
    assert_eq!(browser.binary(ANSWER).await, [&[ANSWER, 0, 0, 0, 7, 0], STRANGE].concat());
    browser.send(ASK_TRIGGER, 8, b"forbidden").await;
    assert_eq!(browser.binary(ANSWER).await[..], [ANSWER, 0, 0, 0, 8, Code::PermissionDenied as u8]);

    // Messages that are cut short or unknown reach nobody.
    browser.0.send(tungstenite::Message::Binary(Bytes::from_static(&[ASK_TRIGGER, 0, 0]))).await.unwrap();
    browser.send(0x03, 9, b"unknown").await;
    sleep(Duration::from_millis(300)).await;
    assert_eq!(*game.actions.lock().unwrap(), [STRANGE, b"forbidden"]);
}

#[tokio::test]
async fn an_action_for_a_game_that_is_away_is_lost_and_never_kept() {
    let away = nobody();
    let (_hub, server) = serve(Some(PASSPHRASE), away).await;
    let mut browser = Browser::open(&server, &format!("key {KEY}")).await;
    browser.send(ASK_TRIGGER, 1, b"late").await;
    assert_eq!(browser.binary(ANSWER).await[..], [ANSWER, 0, 0, 0, 1, Code::Unavailable as u8]);
}

#[tokio::test]
async fn the_passphrase_is_tried_again_only_when_it_changes() {
    let (game, address) = FakeGame { frames: vec!["frame".into()], ..Default::default() }.run().await;
    let (hub, server) = serve(Some("wrong"), address).await;
    let mut browser = Browser::open(&server, &format!("key {KEY}")).await;
    for expected in ["ok", "game connecting", "game wrong-passphrase"] {
        assert_eq!(browser.text().await, expected);
    }
    sleep(RETRY * 2).await;
    assert_eq!(*game.streams.lock().unwrap(), 1);
    hub.passphrase.send_replace(Some(PASSPHRASE.into()));
    for expected in ["game connecting", "game live"] {
        assert_eq!(browser.text().await, expected);
    }
}

#[tokio::test]
async fn it_finds_the_game_when_it_starts_later() {
    let address = nobody();
    let (_hub, server) = serve(Some(PASSPHRASE), address).await;
    let mut browser = Browser::open(&server, &format!("key {KEY}")).await;
    for expected in ["ok", "game connecting", "game unreachable"] {
        assert_eq!(browser.text().await, expected);
    }
    let (_game, real) = FakeGame { frames: vec!["frame".into()], ..Default::default() }.run().await;
    let place = TcpListener::bind(address).await.unwrap();
    tokio::spawn(async move {
        while let Ok((mut from, _)) = place.accept().await {
            let mut to = TcpStream::connect(real).await.unwrap();
            tokio::spawn(async move { tokio::io::copy_bidirectional(&mut from, &mut to).await });
        }
    });
    assert_eq!(browser.text().await, "game live");
}

#[tokio::test]
async fn a_slow_browser_gets_the_newest_frames() {
    const COUNT: u32 = 600;
    let frames = (0..COUNT).map(|i| [&i.to_be_bytes()[..], &[0; 60_000]].concat().into()).collect();
    let (_game, address) = FakeGame { frames, ..Default::default() }.run().await;
    let (_hub, server) = serve(Some(PASSPHRASE), address).await;
    let mut browser = Browser::open(&server, &format!("key {KEY}")).await;
    sleep(Duration::from_secs(4)).await;
    let mut seen = Vec::new();
    while seen.last() != Some(&(COUNT - 1)) {
        seen.push(u32::from_be_bytes(browser.binary(FRAME).await[1..5].try_into().unwrap()));
    }
    assert!(seen.is_sorted());
    assert!(seen.len() < COUNT as usize, "nothing was dropped");
    assert!(seen.ends_with(&(COUNT - FRAMES as u32..COUNT).collect::<Vec<_>>()));
}

#[test]
fn only_frames_are_dropped_and_the_oldest_first() {
    let outbox = Outbox::default();
    outbox.push("game live".into());
    for i in 0..50 {
        outbox.push(Message::Binary(Bytes::from(vec![FRAME, i])));
        outbox.push(Message::Binary(Bytes::from(vec![ANSWER, i])));
    }
    let queue = outbox.queue.into_inner().unwrap();
    let of = |kind| {
        let bytes = queue.iter().map(|m| m.clone().into_data());
        bytes.filter(|b| b[0] == kind).map(|b| b[1]).collect::<Vec<_>>()
    };
    assert_eq!(of(FRAME), (30..50).collect::<Vec<_>>());
    assert_eq!(of(ANSWER), (0..50).collect::<Vec<_>>());
    assert_eq!(queue[0], "game live".into());
}

#[tokio::test]
async fn there_is_room_for_six_browsers() {
    let (hub, server) = serve(None, nobody()).await;
    let mut browsers = Vec::new();
    for _ in 0..BROWSERS {
        browsers.push(Browser::open(&server, &format!("key {KEY}")).await);
        assert_eq!(browsers.last_mut().unwrap().text().await, "ok");
    }
    let mut seventh = Browser::open(&server, &format!("key {KEY}")).await;
    let Some(tungstenite::Message::Close(Some(close))) = seventh.next().await else { panic!("let in") };
    assert_eq!(close.code, CloseCode::Again);
    drop(browsers.pop());
    while hub.browsers() == BROWSERS {
        sleep(Duration::from_millis(10)).await;
    }
    assert_eq!(Browser::open(&server, &format!("key {KEY}")).await.text().await, "ok");
}

#[tokio::test]
async fn stopping_disconnects_everyone_and_frees_the_port() {
    let hub = Hub::new(KEY.into(), None, nobody(), || {});
    let server = Server::start(hub.clone(), PAGE, Ipv4Addr::LOCALHOST.into(), 29440..=29460).await.unwrap();
    let mut browser = Browser::open(&server, &format!("key {KEY}")).await;
    assert_eq!(browser.text().await, "ok");
    let _idle = TcpStream::connect((Ipv4Addr::LOCALHOST, server.port)).await.unwrap();
    let port = server.port;
    server.stop().await;
    while browser.next().await.is_some() {}
    let again = Server::start(hub.clone(), PAGE, Ipv4Addr::LOCALHOST.into(), port..=port).await.unwrap();
    assert_eq!(again.port, port);
    // Taken, so the next one moves on.
    let next = Server::start(hub, PAGE, Ipv4Addr::LOCALHOST.into(), port..=port + 5).await.unwrap();
    assert!(next.port > port);
}

#[tokio::test]
async fn a_message_that_is_too_long_ends_the_link() {
    let (_hub, server) = serve(None, nobody()).await;
    let mut browser = Browser::open(&server, &format!("key {KEY}")).await;
    assert_eq!(browser.text().await, "ok");
    browser.send(ASK_TRIGGER, 1, &[0; LARGEST_MESSAGE - 5]).await;
    assert_eq!(browser.binary(ANSWER).await[5], Code::Unauthenticated as u8);
    browser.send(ASK_TRIGGER, 2, &[0; LARGEST_MESSAGE]).await;
    while browser.next().await.is_some() {}
}

#[test]
fn guessing_gets_slow() {
    let mut gate = Gate::default();
    let (now, one, two) = (Instant::now(), IpAddr::from([192, 168, 0, 5]), IpAddr::from([192, 168, 0, 6]));
    let waits: Vec<_> = (0..10).map_while(|_| gate.turn(one, now)).map(|d| d.as_millis()).collect();
    assert_eq!(waits, [0, 0, 0, 0, 0, 0, 500, 1500, 3500, 7500]);
    assert_eq!(gate.turn(one, now), None);
    // Another device is not held up, and a right key clears the way.
    assert_eq!(gate.turn(two, now), Some(Duration::ZERO));
    assert_eq!(gate.turn(one, now + Duration::from_secs(3)), Some(Duration::from_millis(9500)));
    gate.passed(one);
    assert_eq!(gate.turn(one, now + Duration::from_secs(3)), Some(Duration::ZERO));
    assert_eq!(gate.all.count, 2);
}

#[test]
fn guessing_from_many_addresses_gets_slow_too() {
    let mut gate = Gate::default();
    let now = Instant::now();
    let waits: Vec<_> = (1..=255).map_while(|i| gate.turn([10, 0, 0, i].into(), now)).collect();
    assert_eq!(waits.len(), 41);
    assert_eq!(waits[40], Gate::LONGEST);
    let later = now + Gate::MEMORY * 2;
    assert_eq!(gate.turn([10, 0, 1, 1].into(), later), Some(Duration::ZERO));
    assert_eq!((gate.all.count, gate.by_address.len()), (1, 1));
}

#[test]
fn keys_are_compared_whole() {
    assert!(same(KEY, KEY));
    for wrong in ["", "0", &KEY[1..], "1123456789abcdef0123456789abcdef", "0123456789abcdef0123456789abcde0", "0123456789abcdef0123456789abcdef0"] {
        assert!(!same(wrong, KEY), "{wrong}");
    }
}

/// One request over a plain socket: the headers in lower case, then the body.
async fn ask(server: &Server, request: &str) -> (String, Vec<u8>) {
    let mut socket = TcpStream::connect((Ipv4Addr::LOCALHOST, server.port)).await.unwrap();
    let (first, more) = request.split_once('\n').unwrap_or((request, ""));
    socket.write_all(format!("{first} HTTP/1.1\r\nhost: deck\r\nconnection: close\r\n{more}\r\n").as_bytes()).await.unwrap();
    let mut all = Vec::new();
    socket.read_to_end(&mut all).await.unwrap();
    let end = all.windows(4).position(|w| w == b"\r\n\r\n").unwrap();
    (String::from_utf8(all[..end].to_vec()).unwrap().to_lowercase(), all[end + 4..].to_vec())
}

#[tokio::test]
async fn the_page_is_served_with_its_types_and_tags() {
    let (_hub, server) = serve(None, nobody()).await;
    let (head, body) = ask(&server, "GET /").await;
    assert!(head.starts_with("http/1.1 200"));
    for line in ["content-type: text/html; charset=utf-8", "etag: \"1\"", "cache-control: no-cache", "x-content-type-options: nosniff"] {
        assert!(head.contains(line), "{line} is missing in {head}");
    }
    assert!(!head.contains("content-encoding"));
    assert_eq!(body, b"<p>deck");

    let (head, body) = ask(&server, "GET /app/deck.wasm?v=1").await;
    assert!(head.contains("content-type: application/wasm") && head.contains("content-encoding: gzip"));
    assert_eq!(body, PAGE[1].body);

    let (head, body) = ask(&server, "GET /app/deck.wasm\nif-none-match: W/\"2\"\r\n").await;
    assert!(head.starts_with("http/1.1 304") && head.contains("etag: \"2\"") && !head.contains("content-type:"));
    assert!(body.is_empty());
    assert!(ask(&server, "GET /app/deck.wasm\nif-none-match: \"1\"\r\n").await.0.starts_with("http/1.1 200"));

    for missing in ["GET /nothing", "GET /../Cargo.toml", "GET /app"] {
        let (head, _) = ask(&server, missing).await;
        assert!(head.starts_with("http/1.1 404") && head.contains("nosniff"), "{missing}: {head}");
    }
}

#[tokio::test]
async fn a_video_is_served_in_pieces() {
    let (_hub, server) = serve(None, nobody()).await;
    let (head, body) = ask(&server, "GET /awake.mp4").await;
    assert!(head.starts_with("http/1.1 200") && head.contains("accept-ranges: bytes") && head.contains("content-type: video/mp4"));
    assert_eq!(body, b"0123456789");

    let (head, body) = ask(&server, "GET /awake.mp4\nrange: bytes=0-1\r\n").await;
    for line in ["http/1.1 206", "content-range: bytes 0-1/10", "content-length: 2", "content-type: video/mp4", "etag: \"3\""] {
        assert!(head.contains(line), "{line} is missing in {head}");
    }
    assert_eq!(body, b"01");
    assert_eq!(ask(&server, "GET /awake.mp4\nrange: bytes=7-\r\nif-range: \"3\"\r\n").await.1, b"789");
    assert_eq!(ask(&server, "GET /awake.mp4\nrange: bytes=7-\r\nif-range: \"old\"\r\n").await.1, b"0123456789");
    let (head, _) = ask(&server, "GET /awake.mp4\nrange: bytes=10-\r\n").await;
    assert!(head.starts_with("http/1.1 416") && head.contains("content-range: bytes */10"));
    // A packed file always goes out whole.
    assert_eq!(ask(&server, "GET /app/deck.wasm\nrange: bytes=0-1\r\n").await.1, PAGE[1].body);
}

#[test]
fn ranges_stay_inside_the_file() {
    for (text, expected) in [
        ("bytes=0-0", Some(Ok(0..1))),
        ("bytes=4-99999999999999999999", None),
        ("bytes=4-18446744073709551615", Some(Ok(4..10))),
        ("bytes=-3", Some(Ok(7..10))),
        ("bytes=-30", Some(Ok(0..10))),
        ("bytes=-0", Some(Err(OutOfFile))),
        ("bytes=10-12", Some(Err(OutOfFile))),
        ("bytes=5-2", None),
        ("bytes=0-1,3-4", None),
        ("bytes=-", None),
        ("lines=1-2", None),
    ] {
        assert_eq!(range(text, 10), expected, "{text}");
    }
    assert_eq!(range("bytes=0-", 0), Some(Err(OutOfFile)));
}

#[test]
fn files_get_the_types_browsers_insist_on() {
    for (path, expected) in [
        ("a/b.js", "text/javascript; charset=utf-8"),
        ("deck.wasm", "application/wasm"),
        ("fonts/exo2.ttf", "font/ttf"),
        ("icon.png", "image/png"),
        ("manifest.webmanifest", "application/manifest+json"),
        ("strings.cvr", "application/octet-stream"),
    ] {
        assert_eq!(mime(path), expected);
    }
}

#[test]
fn without_a_web_deck_the_page_says_so() {
    assert_eq!(file(&[], "index.html", &HeaderMap::new()).status(), StatusCode::OK);
    assert_eq!(file(&[], "deck.js", &HeaderMap::new()).status(), StatusCode::NOT_FOUND);
}
