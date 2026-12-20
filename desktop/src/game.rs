//! Calls the game's telemetry service and leaves its messages as the bytes they are.

use axum::http::uri::PathAndQuery;
use bytes::{Buf, BufMut, Bytes};
use std::{
    net::{Ipv4Addr, SocketAddr},
    time::Duration,
};
use tonic::{
    client::Grpc,
    codec::{Codec, DecodeBuf, Decoder, EncodeBuf, Encoder, Streaming},
    metadata::{Ascii, MetadataValue},
    transport::{Channel, Endpoint},
    Code, Request, Status,
};

/// The port where the game serves telemetry, on this PC and, through the cable, on the tablet.
pub const PORT: u16 = 2942;
pub const LIST: &str = "ListTriggerableActions";
pub const TRIGGER: &str = "TriggerGameAction";
const STREAM: &str = "TelemetryStream";
const DEADLINE: Duration = Duration::from_secs(3);

/// `CONTROL_DECK_GAME` points the program at a stand-in for the game.
pub fn address() -> SocketAddr {
    std::env::var("CONTROL_DECK_GAME").ok().and_then(|a| a.parse().ok()).unwrap_or((Ipv4Addr::LOCALHOST, PORT).into())
}

#[derive(Clone, Copy)]
pub struct Raw;

impl Codec for Raw {
    type Encode = Bytes;
    type Decode = Bytes;
    type Encoder = Raw;
    type Decoder = Raw;
    fn encoder(&mut self) -> Raw {
        Raw
    }
    fn decoder(&mut self) -> Raw {
        Raw
    }
}

impl Encoder for Raw {
    type Item = Bytes;
    type Error = Status;
    fn encode(&mut self, item: Bytes, out: &mut EncodeBuf<'_>) -> Result<(), Status> {
        out.put(item);
        Ok(())
    }
}

impl Decoder for Raw {
    type Item = Bytes;
    type Error = Status;
    fn decode(&mut self, from: &mut DecodeBuf<'_>) -> Result<Option<Bytes>, Status> {
        Ok(Some(from.copy_to_bytes(from.remaining())))
    }
}

/// One connection for all browsers. It opens on the first call and again after the game restarts.
pub struct Game(Channel);

impl Game {
    pub fn at(address: SocketAddr) -> Game {
        let endpoint = Endpoint::from_shared(format!("http://{address}")).expect("an address is a valid URL");
        Game(endpoint.connect_timeout(Duration::from_millis(500)).connect_lazy())
    }

    pub async fn stream(&self, passphrase: &str) -> Result<Streaming<Bytes>, Status> {
        let (mut client, request, path) = self.prepare(passphrase, STREAM, Bytes::new()).await?;
        Ok(client.server_streaming(request, path, Raw).await?.into_inner())
    }

    /// One call, one answer. It never tries again: an action must not happen later than the press.
    pub async fn ask(&self, passphrase: &str, method: &str, message: Bytes) -> Result<Bytes, Code> {
        let call = async {
            let (mut client, request, path) = self.prepare(passphrase, method, message).await?;
            Ok(client.unary(request, path, Raw).await?.into_inner())
        };
        match tokio::time::timeout(DEADLINE, call).await {
            Ok(answer) => answer.map_err(|status: Status| status.code()),
            Err(_) => Err(Code::DeadlineExceeded),
        }
    }

    async fn prepare(&self, passphrase: &str, method: &str, message: Bytes) -> Result<(Grpc<Channel>, Request<Bytes>, PathAndQuery), Status> {
        let mut secret: MetadataValue<Ascii> =
            format!("Bearer {passphrase}").parse().map_err(|_| Status::unauthenticated("passphrase"))?;
        secret.set_sensitive(true);
        let mut request = Request::new(message);
        request.metadata_mut().insert("authorization", secret);
        let path = format!("/sc.game.telemetry.v1.GameTelemetryService/{method}").parse().expect("a valid path");
        let mut client = Grpc::new(self.0.clone());
        client.ready().await.map_err(|_| Status::unavailable("game"))?;
        Ok((client, request, path))
    }
}
