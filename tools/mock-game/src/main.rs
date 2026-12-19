//! Pretends to be the game and prints every action it receives. The pilot walks for 6 seconds, flies a
//! Drake for 12, walks again and flies an Origin, over and over. With `--show` it plays a tour of six
//! ships with boarding, quantum jumps and two fights instead, which is what the README animations show.
mod show;

use sc_telemetry_mock::MockServer;
use sc_telemetry_proto::v1::{self as p, TelemetryStreamResponse};
use std::time::Duration;

fn frame(i: u64) -> TelemetryStreamResponse {
    let t = i as f32 / 20.0;
    let lap = i % 720;
    let drake = lap < 360;
    let walking = lap % 360 < 120;
    let (name, class, maker) = if drake {
        ("Drake Cutlass Black", "DRAK_Cutlass_Black", "Drake Interplanetary")
    } else {
        ("Origin 600i Explorer", "ORIG_600i", "Origin Jumpworks")
    };
    let wave = (t * 0.8).sin() * 0.5 + 0.5;
    let faces = if drake { vec![wave, 0.9] } else { vec![0.9, 0.15, wave, 0.6] };
    TelemetryStreamResponse {
        header: Some(p::FrameHeader { sequence: i + 1, ..Default::default() }),
        game: Some(p::GameFrame { state: p::GameState::InGame as i32, ..Default::default() }),
        actor: Some(p::ActorFrame {
            state: Some(p::ActorState {
                player_name: "Test pilot".into(),
                locomotion: if walking { p::ActorLocomotionState::OnFoot } else { p::ActorLocomotionState::Seated } as i32,
                crew_role: if walking { p::ActorCrewRole::Unspecified } else { p::ActorCrewRole::Pilot } as i32,
                ..Default::default()
            }),
            ..Default::default()
        }),
        vehicle: (!walking).then(|| p::VehicleFrame {
            state: Some(p::VehicleState {
                name: name.into(),
                class_name: class.into(),
                manufacturer: maker.into(),
                r#type: p::VehicleType::Spaceship as i32,
                lights_enabled: true,
                health: Some(0.83),
                shields: Some(p::VehicleShields { level: wave, faces }),
                flight: Some(p::VehicleFlight {
                    instruments: Some(p::VehicleFlightInstruments {
                        speed: 180.0 + 40.0 * wave,
                        hydrogen_fuel: 0.64,
                        quantum_fuel: Some(0.22),
                        heading: (t * 9.0) % 360.0,
                        radar_altitude: 1240.0,
                        ..Default::default()
                    }),
                    ..Default::default()
                }),
                ..Default::default()
            }),
        }),
        ..Default::default()
    }
}

#[tokio::main]
async fn main() {
    let frames: Vec<_> = if std::env::args().any(|a| a == "--show") {
        (0..show::length()).map(show::frame).collect()
    } else {
        (0..6000).map(frame).collect()
    };
    let mock = MockServer::builder()
        .frames(frames)
        .interval(Duration::from_millis(50))
        .passphrase(std::env::var("MOCK_PASSPHRASE").unwrap_or_else(|_| "test-passphrase".into()))
        .actions([
            ("v_toggle_landing_system", "spaceship_general"),
            ("v_lights", "lights"),
            ("v_toggle_qdrive_engagement", "spaceship_quantum"),
            ("v_master_mode_cycle", "spaceship_movement"),
            ("v_atc_request", "spaceship_movement"),
            ("v_flightready", "spaceship_general"),
            ("v_invoke_ping", "spaceship_radar"),
            ("v_some_future_action", "new_category"),
        ])
        .start()
        .await;
    println!("PORT {}", mock.addr().port());
    let mut seen = 0;
    loop {
        tokio::time::sleep(Duration::from_millis(200)).await;
        let calls = mock.counters().trigger_calls;
        for c in &calls[seen..] {
            println!("ACTION {c}");
        }
        seen = calls.len();
    }
}
