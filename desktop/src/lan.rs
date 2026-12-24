//! Serves the web deck to browsers at home and passes the game's messages through to them.

use crate::{
    game::{Game, LIST, TRIGGER},
    net::at_home,
};
use axum::{
    extract::{
        ws::{CloseFrame, Message, WebSocket, WebSocketUpgrade},
        Path, State,
    },
    http::{header, HeaderMap, HeaderValue, StatusCode},
    middleware::map_response,
    response::{Html, IntoResponse, Response},
    routing::get,
    Extension, Router,
};
use bytes::{BufMut, Bytes, BytesMut};
use futures_util::{stream::FuturesUnordered, SinkExt, StreamExt};
use hyper::server::conn::http1;
use hyper_util::{
    rt::{TokioIo, TokioTimer},
    service::TowerToHyperService,
};
use std::{
    collections::{HashMap, VecDeque},
    future::{pending, Future},
    hint::black_box,
    io,
    net::{IpAddr, SocketAddr},
    ops::{Range, RangeInclusive},
    pin::pin,
    sync::{Arc, Mutex},
    time::{Duration, Instant},
};
use tokio::{
    net::TcpListener,
    sync::{watch, Notify, OwnedSemaphorePermit, Semaphore},
    task::{JoinHandle, JoinSet},
    time::{sleep, timeout},
};
use tonic::{Code, Status};

pub const PORTS: RangeInclusive<u16> = 2944..=2953;
pub const BROWSERS: usize = 6;
/// Sockets that have not shown the key yet.
const WAITING: usize = 32;
const FRAMES: usize = 20;
/// Calls one browser may have open at once.
const CALLS: usize = 16;
const LARGEST_MESSAGE: usize = 4096;
const KEY_LIMIT: Duration = Duration::from_secs(5);
const PING: Duration = Duration::from_secs(4);
const SILENCE: Duration = Duration::from_secs(12);
const RETRY: Duration = Duration::from_millis(1500);

// The first byte of a binary message. The browser side is written against these.
const ASK_LIST: u8 = 0x01;
const ASK_TRIGGER: u8 = 0x02;
const FRAME: u8 = 0x10;
const ANSWER: u8 = 0x11;

/// A file of the web deck, put into the program by build.rs.
pub struct File {
    pub path: &'static str,
    pub etag: &'static str,
    pub gzip: bool,
    pub body: &'static [u8],
}

pub static DECK: &[File] = include!(concat!(env!("OUT_DIR"), "/deck.rs"));

const NO_DECK: &str = "<!doctype html><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width\"><title>Control Deck</title>\
    <p>This copy of Control Deck Link was built without the web deck.</p>\
    <p lang=\"uk\">Цю копію Control Deck Link зібрано без вебверсії панелі.</p>\
    <p lang=\"ru\">Эта версия Control Deck Link собрана без веб-панели.</p>";

/// What all browsers share.
pub struct Hub {
    /// A new key disconnects every browser.
    pub key: watch::Sender<String>,
    pub passphrase: watch::Sender<Option<String>>,
    game: Game,
    gate: Mutex<Gate>,
    waiting: Arc<Semaphore>,
    seats: Arc<Semaphore>,
    heard: Mutex<Option<&'static str>>,
    /// Called when a browser comes or goes and when the state of the game changes.
    changed: Box<dyn Fn() + Send + Sync>,
}

impl Hub {
    pub fn new(key: String, passphrase: Option<String>, game: SocketAddr, changed: impl Fn() + Send + Sync + 'static) -> Arc<Hub> {
        Arc::new(Hub {
            key: watch::Sender::new(key),
            passphrase: watch::Sender::new(passphrase),
            game: Game::at(game),
            gate: Mutex::default(),
            waiting: Arc::new(Semaphore::new(WAITING)),
            seats: Arc::new(Semaphore::new(BROWSERS)),
            heard: Mutex::default(),
            changed: Box::new(changed),
        })
    }

    pub fn browsers(&self) -> usize {
        BROWSERS - self.seats.available_permits()
    }

    /// The state of the game as the browsers see it, or None while there are none.
    pub fn heard(&self) -> Option<&'static str> {
        if self.browsers() > 0 { *self.heard.lock().unwrap() } else { None }
    }
}

/// A running server. Dropping it disconnects everyone.
pub struct Server {
    pub port: u16,
    stop: watch::Sender<()>,
    task: JoinHandle<()>,
}

impl Server {
    /// Takes the first free port.
    pub async fn start(hub: Arc<Hub>, files: &'static [File], ip: IpAddr, ports: RangeInclusive<u16>) -> io::Result<Server> {
        let mut result = Err(io::ErrorKind::AddrInUse.into());
        for port in ports {
            result = TcpListener::bind((ip, port)).await;
            if result.is_ok() {
                break;
            }
        }
        let listener = result?;
        let port = listener.local_addr()?.port();
        let (stop, stopped) = watch::channel(());
        let site = Site { hub, files, stopped: stopped.clone() };
        let app = Router::new()
            .route("/", get(|State(site): State<Site>, headers: HeaderMap| async move { file(site.files, "index.html", &headers) }))
            .route("/link", get(link))
            .route("/{*path}", get(|State(site): State<Site>, Path(path): Path<String>, headers: HeaderMap| async move {
                file(site.files, &path, &headers)
            }))
            .layer(map_response(|mut response: Response| async {
                response.headers_mut().insert(header::X_CONTENT_TYPE_OPTIONS, HeaderValue::from_static("nosniff"));
                response
            }))
            .with_state(site);
        Ok(Server { port, stop, task: tokio::spawn(accept(listener, app, stopped)) })
    }

    /// Waits until the port is free again, so that the next start gets the same one.
    pub async fn stop(self) {
        drop(self.stop);
        let _ = self.task.await;
    }
}

/// Ends when the Server is gone.
async fn ended(mut stopped: watch::Receiver<()>) {
    while stopped.changed().await.is_ok() {}
}

/// Accepts connections until the Server is gone, then cuts those that are left.
async fn accept(listener: TcpListener, app: Router, stopped: watch::Receiver<()>) {
    let mut connections = JoinSet::new();
    let mut ended = pin!(ended(stopped));
    loop {
        let (tcp, peer) = tokio::select! {
            accepted = listener.accept() => match accepted {
                Ok(connection) => connection,
                Err(_) => {
                    sleep(Duration::from_millis(50)).await;
                    continue;
                }
            },
            Some(_) = connections.join_next() => continue,
            () = &mut ended => break,
        };
        // Hang up on everyone outside the home network before reading a byte.
        if !at_home(peer.ip()) {
            continue;
        }
        let _ = tcp.set_nodelay(true);
        let service = TowerToHyperService::new(app.clone().layer(Extension(Peer(peer.ip()))));
        connections.spawn(http1::Builder::new().timer(TokioTimer::new()).serve_connection(TokioIo::new(tcp), service).with_upgrades());
    }
    drop(listener);
    connections.shutdown().await;
}

#[derive(Clone)]
struct Peer(IpAddr);

#[derive(Clone)]
struct Site {
    hub: Arc<Hub>,
    files: &'static [File],
    stopped: watch::Receiver<()>,
}

fn file(files: &'static [File], path: &str, headers: &HeaderMap) -> Response {
    let Some(file) = files.iter().find(|f| f.path == path) else {
        return if files.is_empty() && path == "index.html" { Html(NO_DECK).into_response() } else { StatusCode::NOT_FOUND.into_response() };
    };
    let fresh = headers.get(header::IF_NONE_MATCH).and_then(|v| v.to_str().ok()).is_some_and(|known| known.contains(file.etag));
    let mut response = if fresh { StatusCode::NOT_MODIFIED.into_response() } else { whole_or_part(file, headers) };
    let out = response.headers_mut();
    out.insert(header::ETAG, HeaderValue::from_static(file.etag));
    out.insert(header::CACHE_CONTROL, HeaderValue::from_static("no-cache"));
    if fresh {
        out.remove(header::CONTENT_TYPE);
    } else {
        out.insert(header::CONTENT_TYPE, HeaderValue::from_static(mime(file.path)));
    }
    response
}

/// Safari plays a video only from a server that can send a part of it.
fn whole_or_part(file: &File, headers: &HeaderMap) -> Response {
    if file.gzip {
        return ([(header::CONTENT_ENCODING, "gzip")], file.body).into_response();
    }
    let size = file.body.len();
    let current = headers.get(header::IF_RANGE).is_none_or(|known| known == file.etag);
    let asked = headers.get(header::RANGE).filter(|_| current).and_then(|v| v.to_str().ok()).and_then(|v| range(v, size));
    let ranges = (header::ACCEPT_RANGES, "bytes".to_owned());
    match asked {
        None => ([ranges], file.body).into_response(),
        Some(Err(OutOfFile)) => {
            (StatusCode::RANGE_NOT_SATISFIABLE, [ranges, (header::CONTENT_RANGE, format!("bytes */{size}"))]).into_response()
        }
        Some(Ok(part)) => {
            let place = format!("bytes {}-{}/{size}", part.start, part.end - 1);
            (StatusCode::PARTIAL_CONTENT, [ranges, (header::CONTENT_RANGE, place)], &file.body[part]).into_response()
        }
    }
}

#[derive(Debug, PartialEq)]
struct OutOfFile;

/// Reads `bytes=2-5`, `bytes=2-` and `bytes=-5`. Anything else gives None, and the whole file is sent.
fn range(text: &str, size: usize) -> Option<Result<Range<usize>, OutOfFile>> {
    let (from, to) = text.strip_prefix("bytes=")?.split_once('-')?;
    let part = match (from.parse::<usize>(), to.parse::<usize>()) {
        (Ok(from), Ok(to)) if from <= to => from..size.min(to.saturating_add(1)),
        (Ok(from), Err(_)) if to.is_empty() => from..size,
        (Err(_), Ok(last)) if from.is_empty() => size.saturating_sub(last)..size,
        _ => return None,
    };
    Some(if part.start < part.end { Ok(part) } else { Err(OutOfFile) })
}

fn mime(path: &str) -> &'static str {
    match path.rsplit('.').next().unwrap_or_default() {
        "html" => "text/html; charset=utf-8",
        "js" | "mjs" => "text/javascript; charset=utf-8",
        "css" => "text/css; charset=utf-8",
        "txt" => "text/plain; charset=utf-8",
        "json" | "map" => "application/json",
        "webmanifest" => "application/manifest+json",
        "wasm" => "application/wasm",
        "ttf" => "font/ttf",
        "otf" => "font/otf",
        "woff" => "font/woff",
        "woff2" => "font/woff2",
        "png" => "image/png",
        "jpg" | "jpeg" => "image/jpeg",
        "webp" => "image/webp",
        "gif" => "image/gif",
        "svg" => "image/svg+xml",
        "ico" => "image/x-icon",
        "mp4" => "video/mp4",
        "webm" => "video/webm",
        _ => "application/octet-stream",
    }
}

async fn link(State(site): State<Site>, Extension(Peer(peer)): Extension<Peer>, socket: WebSocketUpgrade) -> Response {
    let Ok(waiting) = site.hub.waiting.clone().try_acquire_owned() else {
        return StatusCode::SERVICE_UNAVAILABLE.into_response();
    };
    socket.max_message_size(LARGEST_MESSAGE).max_frame_size(LARGEST_MESSAGE).on_upgrade(move |socket| async move {
        tokio::select! {
            () = welcome(socket, peer, &site.hub, waiting) => {}
            () = ended(site.stopped) => {}
        }
    })
}

/// Lets the browser in when its first message holds the key.
async fn welcome(mut socket: WebSocket, peer: IpAddr, hub: &Hub, waiting: OwnedSemaphorePermit) {
    let Ok(Some(Ok(Message::Text(first)))) = timeout(KEY_LIMIT, socket.recv()).await else { return };
    let Some(given) = first.strip_prefix("key ") else { return };
    let turn = hub.gate.lock().unwrap().turn(peer, Instant::now());
    let Some(wait) = turn else { return };
    sleep(wait).await;

    let mut key = hub.key.subscribe();
    if !same(given, &key.borrow_and_update()) {
        return part(socket, Some("refused"), 1000).await;
    }
    hub.gate.lock().unwrap().passed(peer);
    let Ok(seat) = hub.seats.clone().try_acquire_owned() else {
        return part(socket, None, 1013).await;
    };
    drop(waiting);
    if socket.send("ok".into()).await.is_ok() {
        tokio::select! {
            () = talk(socket, hub) => {}
            _ = key.changed() => {}
        }
    }
    drop(seat);
    (hub.changed)();
}

/// Says the last word, then leaves the browser a moment to read it.
async fn part(mut socket: WebSocket, word: Option<&'static str>, code: u16) {
    if let Some(word) = word {
        let _ = socket.send(word.into()).await;
    }
    let _ = socket.send(Message::Close(Some(CloseFrame { code, reason: "".into() }))).await;
    let _ = timeout(Duration::from_secs(1), async { while let Some(Ok(_)) = socket.recv().await {} }).await;
}

/// Compares every byte, so the time taken says nothing about where the first difference is.
fn same(given: &str, key: &str) -> bool {
    given.len() == key.len() && given.bytes().zip(key.bytes()).fold(0, |all, (a, b)| black_box(all | (a ^ b))) == 0
}

/// Makes guessing slow. The first keys are checked at once, further ones wait for their turn, both
/// for each address and for all together. A right key clears the address.
#[derive(Default)]
struct Gate {
    all: Tries,
    by_address: HashMap<IpAddr, Tries>,
}

#[derive(Default)]
struct Tries {
    count: u32,
    /// When the next key may be checked.
    free: Option<Instant>,
}

impl Gate {
    const LONGEST: Duration = Duration::from_secs(10);
    const MEMORY: Duration = Duration::from_secs(600);

    /// How long this key has to wait, or None when too many are waiting already.
    fn turn(&mut self, peer: IpAddr, now: Instant) -> Option<Duration> {
        let recent = |t: &Tries| t.free.is_some_and(|free| now < free + Self::MEMORY);
        self.by_address.retain(|_, t| recent(t));
        if !recent(&self.all) {
            self.all = Tries::default();
        }
        let one = self.by_address.entry(peer).or_default();
        let together = self.all.free.map_or(now, |free| free.max(now));
        let start = one.free.map_or(together, |free| free.max(together));
        if start - now > Self::LONGEST {
            return None;
        }
        one.count += 1;
        self.all.count += 1;
        // 5 free tries, then 0.5, 1, 2, 4 and at most 5 seconds between two keys.
        let pause = Duration::from_millis(250 << one.count.saturating_sub(5).min(5)).min(Duration::from_secs(5));
        one.free = Some(if one.count > 5 { start + pause } else { start });
        self.all.free = Some(if self.all.count > 20 { together + Duration::from_millis(500) } else { together });
        Some(start - now)
    }

    fn passed(&mut self, peer: IpAddr) {
        let tries = self.by_address.remove(&peer).unwrap_or_default();
        self.all.count = self.all.count.saturating_sub(tries.count);
    }
}

/// Messages on their way to one browser. When it reads slowly, the oldest frames are dropped.
#[derive(Default)]
struct Outbox {
    queue: Mutex<VecDeque<Message>>,
    filled: Notify,
}

impl Outbox {
    fn push(&self, message: Message) {
        let is_frame = |m: &Message| matches!(m, Message::Binary(b) if b.first() == Some(&FRAME));
        let mut queue = self.queue.lock().unwrap();
        if is_frame(&message) && queue.iter().filter(|m| is_frame(m)).count() >= FRAMES {
            let oldest = queue.iter().position(is_frame).expect("there are frames");
            queue.remove(oldest);
        }
        queue.push_back(message);
        self.filled.notify_one();
    }

    async fn next(&self) -> Message {
        loop {
            if let Some(message) = self.queue.lock().unwrap().pop_front() {
                return message;
            }
            self.filled.notified().await;
        }
    }
}

/// Runs until the browser leaves or stops answering.
async fn talk(socket: WebSocket, hub: &Hub) {
    let (mut sink, mut stream) = socket.split();
    let outbox = Outbox::default();
    let write = async { while sink.send(outbox.next().await).await.is_ok() {} };
    let ping = async {
        loop {
            sleep(PING).await;
            outbox.push(Message::Ping(Bytes::new()));
        }
    };
    let read = async {
        let mut calls = FuturesUnordered::new();
        loop {
            tokio::select! {
                message = timeout(SILENCE, stream.next()) => match message {
                    Ok(Some(Ok(Message::Binary(message)))) => match Call::read(message) {
                        Some(call) if calls.len() < CALLS => calls.push(call.run(hub)),
                        Some(call) => outbox.push(call.answer(Err(Code::ResourceExhausted))),
                        None => {}
                    },
                    Ok(Some(Ok(_))) => {}
                    _ => break,
                },
                Some(answer) = calls.next() => outbox.push(answer),
            }
        }
    };
    tokio::select! {
        () = write => {}
        () = ping => {}
        () = read => {}
        () = follow(hub, &outbox) => {}
    }
}

/// Something a browser asked for. An action reaches the game only through here, once per message.
struct Call {
    id: u32,
    method: &'static str,
    message: Bytes,
}

impl Call {
    fn read(mut message: Bytes) -> Option<Call> {
        let id = u32::from_be_bytes(message.get(1..5)?.try_into().ok()?);
        let method = match message[0] {
            ASK_LIST => LIST,
            ASK_TRIGGER => TRIGGER,
            _ => return None,
        };
        Some(Call { id, method, message: message.split_off(5) })
    }

    async fn run(self, hub: &Hub) -> Message {
        let passphrase = hub.passphrase.borrow().clone();
        let result = match passphrase {
            Some(passphrase) => hub.game.ask(&passphrase, self.method, self.message.clone()).await,
            None => Err(Code::Unauthenticated),
        };
        self.answer(result)
    }

    fn answer(&self, result: Result<Bytes, Code>) -> Message {
        let (code, body) = match result {
            Ok(body) => (Code::Ok, body),
            Err(code) => (code, Bytes::new()),
        };
        let mut out = BytesMut::with_capacity(6 + body.len());
        out.put_u8(ANSWER);
        out.put_u32(self.id);
        out.put_u8(code as u8);
        out.put(body);
        Message::Binary(out.freeze())
    }
}

/// Keeps a telemetry stream open for one browser and tells it how the game is doing.
async fn follow(hub: &Hub, outbox: &Outbox) {
    let mut passphrase = hub.passphrase.subscribe();
    let told = Mutex::new("");
    let tell = |state: &'static str| {
        if std::mem::replace(&mut *told.lock().unwrap(), state) != state {
            outbox.push(Message::Text(format!("game {state}").into()));
            *hub.heard.lock().unwrap() = Some(state);
            (hub.changed)();
        }
    };
    loop {
        let current = passphrase.borrow_and_update().clone();
        let attempts = async {
            let Some(current) = current else {
                tell("no-passphrase");
                return pending().await;
            };
            tell("connecting");
            loop {
                let end = frames(hub.game.stream(&current), outbox, || tell("live")).await;
                if end.code() == Code::Unauthenticated {
                    // The game slows everyone down after wrong guesses, so wait for another passphrase.
                    tell("wrong-passphrase");
                    return pending().await;
                }
                tell("unreachable");
                sleep(RETRY).await;
            }
        };
        tokio::select! {
            () = attempts => {}
            _ = passphrase.changed() => {}
        }
    }
}

/// Passes frames on until the stream ends, and returns why it ended.
async fn frames(stream: impl Future<Output = Result<tonic::Streaming<Bytes>, Status>>, outbox: &Outbox, live: impl Fn()) -> Status {
    let mut stream = match stream.await {
        Ok(stream) => stream,
        Err(status) => return status,
    };
    loop {
        match stream.message().await {
            Ok(Some(frame)) => {
                live();
                let mut out = BytesMut::with_capacity(1 + frame.len());
                out.put_u8(FRAME);
                out.put(frame);
                outbox.push(Message::Binary(out.freeze()));
            }
            Ok(None) => return Status::unavailable("the stream ended"),
            Err(status) => return status,
        }
    }
}

#[cfg(test)]
mod tests;
