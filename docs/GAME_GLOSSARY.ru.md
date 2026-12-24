# Сверка терминов с русской локализацией Star Citizen

При переводе Control Deck (Android / web / desktop Link) термины сверялись с
русским `global.ini` сообщества VERSiKit, формат которого совпадает с
`data/Localization/<язык>/global.ini` игры (UTF-8, `key=value`).

В установленной игре `D:\StarCitizen\LIVE\data\Localization` на момент сборки
были только `english`, `german_(germany)` и `korean_(south_korea)`; русского
файла от CIG там нет. Поэтому использованы:

- английский оригинал: `D:\StarCitizen\LIVE\data\Localization\english\global.ini`;
- русский перевод сообщества: `versekit-ru/ru-updates/local-ru-dev.4-20261219-145039/data-before/global.ini`
  (резервная копия VERSiKit). Файл не распространяется вместе с Control Deck и
  не читается приложением во время работы — это глоссарий для переводчика.

| English key / value | Русский из game-локализации | Где применено в Control Deck |
|---|---|---|
| `rn_hull,p = Hull` | КОРПУС | `hull = "Корпус"` |
| `dxsm_sscv_aegs_oem_ui_systems_shieldgen,p = Shield` | Щит | `shield = "Щит"` |
| `dfm_ui_shields_title = Shields` | ЩИТЫ | `shields = "Щиты"` |
| `hints_quantum_drive_title = Quantum Drive` | КВАНТОВЫЙ ДВИГАТЕЛЬ | `quantumDrive`, лампа `QuantumDrive`, действие `spaceship_quantum` |
| `rn_resource_quantumfuel,p = Quantum Fuel` | КВАНТОВОЕ ТОПЛИВО | `quantumFuel` |
| `rn_resource_hydrogenfuel,p = Hydrogen Fuel` | ВОДОРОДНОЕ ТОПЛИВО | `hydrogen` |
| `hud_label_thrusters = Thrusters` | МАНЕВРОВЫЕ ДВИГАТЕЛИ | лампа `Thrusters` — «Маневровые» (короткая подпись) |
| `dfm_ui_afterburner_title = Boost` | УСКОРЕНИЕ | `boost = "Ускорение"`, `boostOn = "Ускорение включено"` |
| `ui_label_doors = Doors` | ДВЕРИ | `doorsOpen/Closed/Locked`, действия дверей |
| `dxsm_sscv_argo_oem_ui_weapons_system,p = Weapons` | Оружие | `weapons`, лампа `Weapons` |
| `item_subtypemissile = Missile` | РАКЕТА | `threat(Missile)`, лампа `Missile` |
| `hud_label_radar = Radar` | Радар | `LampId.Radar` |
| `hints_quantum_travel_title = Quantum Travel` | КВАНТОВОЕ ПЕРЕМЕЩЕНИЕ | пояснение к квантовому переходу |
| `ui_ship = Ship` | Корабль | `noShipTitle` и экран корабля |
| `rn_filters_systems,p = Systems` | СИСТЕМЫ | `navSystems` |
| `hud_label_flight = FLIGHT` | ПОЛЁТ | `navFlight` |
| `ea_ui_frontend_pilot = Pilot` | ПИЛОТ | `navPilot` |
| `rn_resource_fuel,p = Fuel` | ТОПЛИВО | `fuel` |
| `rn_filters_power,p = Power` | МОЩНОСТЬ | `LampId.Power = "Питание"` (в HUD игры также «Питание») |

Сокращения `SCM`, `NAV`, `VTOL`, `G-Safe`, `ESP` и торговые названия оставлены
как в игре. Остальные строки интерфейса (подсказки, ошибки, инструкции мастера
подключения) — авторский перевод Control Deck, не текст игры.

Проверка терминов выполнялась сопоставлением ключей английского и русского
`global.ini`; в Android-ресурсы игры мы не пишем и оригинальные файлы не изменяем.
Эта таблица — справочник для перевода интерфейса приложения. Дополнительно с 24.12.2026
Control Deck умеет **необязательно импортировать** пользовательские `english/global.ini`
и локализованный `global.ini` на устройстве и подставлять игровые названия в живые
данные (см. `docs/LOCALIZATION.md`, раздел «Optional game glossary»). Импортированные
файлы не входят в репозиторий и сборки; в установленной игре русского файла от CIG нет,
поэтому использованный нами VERSiKit-срез — только источник таблицы, а не автоматически
загружаемый файл.
