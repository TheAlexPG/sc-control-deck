//! A tour for recordings: the pilot boards one ship after another, jumps, and ends in two fights.
use sc_telemetry_proto::v1::{self as p, vehicle_annunciator::AnnunciatorState as Lamp, TelemetryStreamResponse};

const RATE: f32 = 20.0;
const WALK: f32 = 2.4;
const FLY: f32 = 3.6;
const ALIGN: f32 = 1.2;
const JUMP: f32 = 7.0;
const SETTLE: f32 = 2.4;
const TOUR: f32 = WALK + FLY + ALIGN + JUMP + SETTLE;
const FIGHT: f32 = 10.0;

/// Display name, class, manufacturer, shield faces.
const SHIPS: [(&str, &str, &str, usize); 6] = [
    ("Drake Cutlass Black", "DRAK_Cutlass_Black", "Drake Interplanetary", 2),
    ("Mirai Fury", "MRAI_Fury", "Mirai", 1),
    ("Origin 600i Explorer", "ORIG_600i", "Origin Jumpworks", 4),
    ("Esperia Prowler", "ESPR_Prowler", "Esperia", 2),
    ("Banu Defender", "BANU_Defender", "Banu", 2),
    ("RSI Constellation Andromeda", "RSI_Constellation_Andromeda", "Roberts Space Industries", 4),
];
const FIGHTERS: [(&str, &str, &str, usize); 2] = [
    ("Aegis Hammerhead", "AEGS_Hammerhead", "Aegis Dynamics", 4),
    ("Drake Cutlass Black", "DRAK_Cutlass_Black", "Drake Interplanetary", 2),
];

pub fn length() -> u64 {
    ((TOUR * SHIPS.len() as f32 + (WALK + FIGHT) * FIGHTERS.len() as f32) * RATE) as u64
}

pub fn frame(i: u64) -> TelemetryStreamResponse {
    // Whole frames: float division would put one frame at each seam into the wrong ship.
    let (tour_frames, fight_frames) = ((TOUR * RATE).round() as u64, ((WALK + FIGHT) * RATE).round() as u64);
    let tours = tour_frames * SHIPS.len() as u64;
    if i < tours {
        tour(i, (i % tour_frames) as f32 / RATE, SHIPS[(i / tour_frames) as usize])
    } else {
        let j = i - tours;
        let ship = FIGHTERS[((j / fight_frames) as usize).min(FIGHTERS.len() - 1)];
        fight(i, (j % fight_frames) as f32 / RATE, ship)
    }
}

fn tour(i: u64, t: f32, ship: (&str, &str, &str, usize)) -> TelemetryStreamResponse {
    if t < WALK {
        return response(i, None);
    }
    let t = t - WALK;
    let (align, jump, settle) = (t - FLY, t - FLY - ALIGN, t - FLY - ALIGN - JUMP);
    let place = |name: &str| Some(p::LocationName { id: name.into(), display_name: name.into() });
    use p::QuantumTravelState as Q;
    let quantum = if align < 0.0 {
        p::VehicleQuantumTravel { state: Q::Idle as i32, spool_ratio: t / FLY, ..Default::default() }
    } else if jump < 0.0 {
        p::VehicleQuantumTravel {
            state: Q::Aligning as i32, spool_ratio: 1.0, calibration_ratio: (align / ALIGN * 1.2).min(1.0), destination: place("Crusader"), ..Default::default()
        }
    } else if settle < 0.0 {
        let left = 1.0 - jump / JUMP;
        p::VehicleQuantumTravel {
            state: Q::Traveling as i32,
            spool_ratio: 1.0,
            calibration_ratio: 1.0,
            destination: place("Crusader"),
            // The last stretch runs in real seconds, so that the arrival looks as it does in the game.
            eta_seconds: Some(left * JUMP),
            remaining_distance_m: Some(left as f64 * 2.4e9),
        }
    } else {
        p::VehicleQuantumTravel { state: Q::Cooldown as i32, ..Default::default() }
    };
    let state = p::VehicleState {
        shields: Some(p::VehicleShields { level: 0.0, faces: vec![0.0; ship.3] }),
        annunciators: Some(lamps(Lamp::Off, Lamp::Nominal, Lamp::Nominal)),
        master_mode: Some(p::VehicleMasterModeState { mode: p::VehicleMasterMode::Navigation as i32, spooled: true }),
        quantum_travel: Some(quantum),
        ..vehicle(ship, 210.0 + 12.0 * (t * 1.3).sin(), 40.0 + t * 1.5)
    };
    response(i, Some(state))
}

fn fight(i: u64, t: f32, ship: (&str, &str, &str, usize)) -> TelemetryStreamResponse {
    if t < WALK {
        return response(i, None);
    }
    let t = t - WALK;
    // Three hits, then a missile that takes the front shield.
    let hit = |at: f32| (0.0..0.25).contains(&(t - at));
    let lost = |at: f32, share: f32| if t > at { share } else { 0.0 };
    let mut faces = vec![1.0 - lost(2.6, 0.3) - lost(4.0, 0.35) - lost(8.2, 0.35), 1.0 - lost(3.3, 0.45), 0.95 - lost(5.0, 0.4), 0.9];
    faces.truncate(ship.3);
    let faces: Vec<f32> = faces.into_iter().map(|f| f.max(0.0)).collect();
    let missile = (5.6..8.2).contains(&t);
    let struck = hit(2.6) || hit(3.3) || hit(4.0) || hit(5.0) || hit(8.2);
    let state = p::VehicleState {
        health: Some(1.0 - lost(8.2, 0.14)),
        shields: Some(p::VehicleShields { level: faces.iter().sum::<f32>() / faces.len() as f32, faces }),
        annunciators: Some(lamps(
            Lamp::Nominal,
            if struck { Lamp::MajorFlashing } else { Lamp::Nominal },
            if missile { Lamp::MajorFlashing } else { Lamp::Nominal },
        )),
        master_mode: Some(p::VehicleMasterModeState { mode: p::VehicleMasterMode::Scm as i32, spooled: true }),
        quantum_travel: Some(p::VehicleQuantumTravel { state: p::QuantumTravelState::Off as i32, ..Default::default() }),
        ..vehicle(ship, 185.0 + 45.0 * (t * 1.7).sin(), 120.0 + 30.0 * (t * 0.9).sin())
    };
    response(i, Some(state))
}

fn lamps(shields: Lamp, hit: Lamp, missile: Lamp) -> p::VehicleAnnunciator {
    let ok = Lamp::Nominal as i32;
    p::VehicleAnnunciator {
        pwr: ok, wpn: ok, thr: ok, cool: ok, qdrv: ok, radr: ok, prox: ok,
        shld: shields as i32, hit: hit as i32, misl: missile as i32,
    }
}

fn vehicle(ship: (&str, &str, &str, usize), speed: f32, heading: f32) -> p::VehicleState {
    p::VehicleState {
        name: ship.0.into(),
        class_name: ship.1.into(),
        manufacturer: ship.2.into(),
        r#type: p::VehicleType::Spaceship as i32,
        health: Some(1.0),
        flight: Some(p::VehicleFlight {
            state: Some(p::VehicleFlightState {
                gear: Some(p::VehicleComponentDeploymentState::Retracted as i32),
                ..Default::default()
            }),
            instruments: Some(p::VehicleFlightInstruments {
                speed,
                heading,
                hydrogen_fuel: 0.91,
                quantum_fuel: Some(0.78),
                g_meter: Some(p::Gauge { current: 1.0, max: 4.2 }),
                boost: Some(p::VehicleThrusterBoost { reserves: 1.0, ..Default::default() }),
                radar_altitude: f32::MAX,
                ..Default::default()
            }),
            ..Default::default()
        }),
        ..Default::default()
    }
}

fn response(i: u64, vehicle: Option<p::VehicleState>) -> TelemetryStreamResponse {
    let gauge = |current: f32| Some(p::Gauge { current, max: 100.0 });
    let place = |name: &str| p::LocationName { id: name.into(), display_name: name.into() };
    let aboard = vehicle.is_some();
    TelemetryStreamResponse {
        header: Some(p::FrameHeader { sequence: i + 1, game_time_unix_ms: i as i64 * 50 }),
        game: Some(p::GameFrame { state: p::GameState::InGame as i32, ..Default::default() }),
        actor: Some(p::ActorFrame {
            vitals: Some(p::ActorVitals {
                health: gauge(100.0), oxygen: gauge(98.0), hunger: gauge(71.0), thirst: gauge(64.0),
                body_temperature: Some(p::Gauge { current: 36.6, max: 42.0 }),
                heart_rate: 68.0, gravity: 1.0, pressure: 1.0, ..Default::default()
            }),
            state: Some(p::ActorState {
                player_name: "Demo pilot".into(),
                locomotion: if aboard { p::ActorLocomotionState::Seated } else { p::ActorLocomotionState::OnFoot } as i32,
                crew_role: if aboard { p::ActorCrewRole::Pilot } else { p::ActorCrewRole::Unspecified } as i32,
                uec_balance: 1_284_500,
                location: Some(p::ActorLocation { hierarchy: vec![place("Stanton System"), place("Hurston")], ..Default::default() }),
                ..Default::default()
            }),
            environment: Some(p::ActorEnvironment { external_temperature: 21.0, breathable_atmosphere: true, ..Default::default() }),
        }),
        vehicle: vehicle.map(|state| p::VehicleFrame { state: Some(state) }),
        ..Default::default()
    }
}
