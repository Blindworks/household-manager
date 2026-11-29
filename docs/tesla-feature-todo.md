# Tesla feature backlog (Tessie parity)

Goal: rebuild Tessie's functionality inside Household Manager's own Tesla view
(`/tablet/tesla`, `components/tesla-card/`, backend module `tesla/`) once the
direct Tesla Fleet API + Fleet Telemetry integration replaces Tessie. We rebuild
**functionality**, not Tessie's branding or design.

Status: inventory as of 2026-11-29. Sources:

- Tessie API reference (`developer.tessie.com/reference`, full endpoint list)
- Tessie help center, categories *Features* and *Integrations*
- Tessie pricing page (feature matrix Tessie / Tessie Pro / Fleet)
- The logged-in web dashboard (`dash.tessie.com`) was **not** walked through yet
  (not signed in during the inventory). Items only visible there should be added
  in a follow-up pass — see "Open questions" at the end.

Fleet API / Telemetry names below are the names we expect to use; every one must
be checked against Tesla's current documentation when the item is implemented
(fields and commands change with firmware).

## Legend

- **HHM today**: ✅ already in the Tesla view · 🟡 partly · ❌ missing
- **Effort**: S (≤ ½ day) · M (1–2 days) · L (several days) · XL (own project)
- **Needs**: `API` = Fleet API REST (vehicle_data / endpoints), `CMD` = signed
  vehicle command (virtual key, Vehicle Command Protocol), `TEL` = Fleet
  Telemetry stream, `HHM` = our own storage/logic (DB, flows, push)
- Priorities: **P1** foundation and daily use, **P2** history/analytics,
  **P3** comfort and settings, **P4** niche

## Already in HHM (baseline, keep working after the switch)

| Feature | Today (Tessie) | Fleet API / Telemetry replacement |
|---|---|---|
| Battery %, range (km) | `/state` | TEL `BatteryLevel`/`Soc`, `EstBatteryRange`/`RatedRange` |
| Charge limit (display) | `/state` | TEL `ChargeLimitSoc` |
| Charging state, kW, time to full, plugged in | `/state` | TEL `DetailedChargeState`, `ACChargingPower`/`DCChargingPower`, `TimeToFullCharge`, `ChargePortLatch`/`ChargingCableType` |
| Scheduled charging (display) | `/state` | TEL `ScheduledChargingPending`, `ScheduledChargingStartTime` |
| Lock / unlock (unlock confirmed in UI) | `command/lock`/`unlock` | CMD `door_lock` / `door_unlock`; TEL `Locked` |
| Charge port open / close | `command/open_charge_port` … | CMD `charge_port_door_open` / `_close`; TEL `ChargePortDoorOpen` |
| Climate on / off | `command/start_climate` … | CMD `auto_conditioning_start` / `_stop`; TEL `HvacPower` |
| Max defrost on / off | `command/start_max_defrost` … | CMD `set_preconditioning_max`; TEL `DefrostMode` |
| Inside / outside temp | `/state` | TEL `InsideTemp`, `OutsideTemp` |
| At home / driving | `/state` + Tractive home | TEL `Location`, `Gear`, `LocatedAtHome` |
| Vehicle image | Tesla compositor / own URL | unchanged (option codes from API `vehicle_data` / `options`) |
| Entities `sensor.tesla_<vin>_*`, `lock.tesla_<vin>` | polling | push-driven from telemetry (state changes in seconds, no polling) |

## P1 — foundation and daily use

- [ ] **Live state without waking the car** — HHM: 🟡 (5-min polling) · Needs: TEL · Effort: L
  Telemetry stream as the primary source for the view and entities; REST
  `vehicle_data` only as fallback/initial load. Depends on the Fleet Telemetry
  thread. Show "asleep / online / offline" (API `vehicles/{id}` `state`).
- [ ] **Wake up** — HHM: ❌ · Needs: API `wake_up` · Effort: S
  Button + automatic wake before commands when the car sleeps.
- [ ] **Full climate control** — HHM: 🟡 (on/off only) · Needs: CMD · Effort: M
  - [ ] Target temperature driver/passenger (`set_temps`; TEL `HvacLeftTemperatureRequest`/`Right…`)
  - [ ] Seat heating per seat, levels 0–3 (`remote_seat_heater_request`; TEL `SeatHeaterLeft` …)
  - [ ] Seat cooling (ventilated seats, `remote_seat_cooler_request`)
  - [ ] Steering wheel heater (`remote_steering_wheel_heater_request`; TEL `HvacSteeringWheelHeatLevel`)
  - [ ] Climate keeper: Keep / Dog / Camp (`set_climate_keeper_mode`; TEL `ClimateKeeperMode`)
  - [ ] Cabin overheat protection on/off/fan-only + temperature (`set_cabin_overheat_protection`, `set_cop_temp`)
  - [ ] Bioweapon defense mode (`set_bioweapon_mode`, only if equipped)
- [ ] **Full charging control** — HHM: 🟡 (display only) · Needs: CMD · Effort: M
  - [ ] Start / stop charging (`charge_start` / `charge_stop`)
  - [ ] Set charge limit (slider, `set_charge_limit`)
  - [ ] Set charging amps (`set_charging_amps`; TEL `ChargeCurrentRequest`)
  - [ ] Voltage / current / phases while charging (TEL `ChargerVoltage`, `ChargeAmps`, `ChargerPhases`)
- [ ] **Openings** — HHM: ❌ · Needs: CMD + TEL · Effort: M
  - [ ] Frunk / trunk (`actuate_trunk` front/rear; TEL `DoorState`)
  - [ ] Vent / close windows (`window_control` vent/close, needs location for close; TEL `FdWindow`, `FpWindow`, `RdWindow`, `RpWindow`)
  - [ ] Sunroof vent/close (`sun_roof_control`, only if equipped)
  - [ ] Tonneau open/close (Cybertruck only — skip unless needed)
  - [ ] Door/window/trunk state shown on the vehicle image
- [ ] **Sentry mode** — HHM: ❌ · Needs: CMD `set_sentry_mode` + TEL `SentryMode` · Effort: S
- [ ] **Flash lights / honk** — HHM: ❌ · Needs: CMD `flash_lights`, `honk_horn` · Effort: S
- [ ] **Map with live location** — HHM: ❌ (only home/away) · Needs: TEL `Location`, `GpsHeading` · Effort: M
  Reuse Leaflet (`shared/leaflet-icons.util.ts`), heading arrow, "parked since".
- [ ] **Tire pressure (TPMS)** — HHM: ❌ · Needs: TEL `TpmsPressureFl/Fr/Rl/Rr` · Effort: S
  Four values on a car outline, warning below a threshold (threshold on an admin page).
- [ ] **Odometer, software version, gear, speed** — HHM: ❌ · Needs: TEL `Odometer`, `Version`, `Gear`, `VehicleSpeed` · Effort: S
- [ ] **Alerts / notifications** (via our Web Push + Telegram, configurable per alert on an admin page) — HHM: ❌ · Needs: TEL + HHM · Effort: L
  Tessie's list, to rebuild as entity triggers / built-in alerts:
  - [ ] Left unlocked (after N minutes)
  - [ ] Window/door/trunk open while rain is detected (combine with our rain radar `binary_sensor.rain_radar_raining`)
  - [ ] Climate safety: dog/climate mode on and cabin temp above set value
  - [ ] Sentry motion / sentry alarm
  - [ ] Drive start / drive end, speed above X
  - [ ] Arrive at / leave a place (geofence)
  - [ ] Charging started / finished / power reduced / no power
  - [ ] Battery below X %
  - [ ] Not plugged in at home (e.g. evening check)
  - [ ] Low tire pressure
  - [ ] Software update available
  - [ ] Firmware (hardware/service) alerts
  - [ ] Maintenance reminders: tire rotation, brake fluid, cabin air filter, HEPA filter, A/C desiccant bag (date/mileage based, HHM only)
- [ ] **Command result feedback** — HHM: 🟡 · Needs: CMD responses · Effort: S
  Map Vehicle Command Protocol errors (asleep, key missing, not allowed) to clear UI text; never 401 (auth interceptor).

## P2 — history and analytics

- [ ] **Drive tracking** — HHM: ❌ · Needs: TEL + HHM tables · Effort: XL
  Detect drives from `Gear`/`VehicleSpeed`/`Location`; store start/end time,
  place (reverse geocoding), distance, duration, energy used, efficiency
  (Wh/km), average/max speed, temperature; route path per drive on the map.
  - [ ] Drive list with map and stats
  - [ ] Tag drives (business/private) — Tessie `set_drive_tag`
  - [ ] CSV export (and import)
  - [ ] Analytics: km and energy per week/month/year
- [ ] **Charge tracking** — HHM: ❌ · Needs: TEL + HHM · Effort: L
  Each session: place, start/end, energy added (kWh), SOC from/to, max power,
  AC/DC (`FastChargerPresent`/`FastChargerType`), cost.
  - [ ] Cost per session: home price from our utility prices (`MeterCostCalculator`), manual cost entry for public chargers (Tessie `set_charge_cost`)
  - [ ] Supercharger invoices (Fleet API charging history/invoices endpoints — verify availability)
  - [ ] Charging curve per session (power over SOC)
  - [ ] CSV export, monthly analytics (kWh, €, home vs. public)
- [ ] **Idle tracking / phantom drain** — HHM: ❌ · Needs: TEL + HHM · Effort: M
  Periods neither driving nor charging; % and km lost per hour, sentry share.
- [ ] **Sentry tracking** — HHM: ❌ · Needs: TEL `SentryMode` + alerts · Effort: M
  History of sentry events (when, where), ties into alerts above.
- [ ] **Battery health** — HHM: ❌ · Needs: TEL `EnergyRemaining`, `PackVoltage`, `RatedRange`… + HHM · Effort: L
  Degradation: current full range/capacity vs. new (after each charge > 5 kWh),
  charge cycle count, manual "original capacity" and "battery replaced on"
  settings (admin page), trend chart.
- [ ] **Real-world range** — HHM: ❌ · Needs: drive history · Effort: M
  Range from own observed consumption (basis selectable: all time / last N km).
- [ ] **Consumption** — HHM: ❌ · Needs: drive history · Effort: M
  Wh/km over time and against outside temperature.
- [ ] **Software history and release notes** — HHM: ❌ · Needs: TEL `Version`, API `release_notes` · Effort: S
  Installed versions with dates; release notes of the current version.
- [ ] **Firmware alerts** — HHM: ❌ · Needs: TEL alerts stream / API `recent_alerts` · Effort: M
  List of hardware/service alerts with time.
- [ ] **Self-driving (FSD) statistics** — HHM: ❌ · Needs: TEL autopilot/FSD fields (verify names) · Effort: L
  Share of km driven by FSD per drive and over time; colored route segments.
- [ ] **Historical states** — HHM: ❌ · Needs: HHM time series · Effort: M
  Generic history of key values (battery, range, temps) for charts in the view.

## P3 — comfort, schedules and settings

- [ ] **Automations** — HHM: ❌ as Tesla-specific · Needs: flow nodes · Effort: M
  Do **not** build a second automation engine: add a flow node `tesla-command`
  (all commands above) and Tesla entities/events as triggers. Tessie's trigger
  types map to existing flow triggers:
  - [ ] Repeating at time/days, optionally only at a location (`schedule-trigger` + location condition)
  - [ ] One-off at date/time
  - [ ] On arrival / on departure at a place (location entity change)
  - [ ] On plugged in
  - [ ] On sentry motion / sentry alarm
  - [ ] Flow examples: climate on weekday mornings when home, sentry off on arrival home, close windows when plugged in
- [ ] **Vehicle schedules (car-side)** — HHM: 🟡 (display only) · Needs: CMD · Effort: M
  - [ ] Scheduled charging (`set_scheduled_charging`)
  - [ ] Scheduled departure / preconditioning (`set_scheduled_departure`)
  - [ ] Newer schedule lists: add/remove charge schedule, add/remove precondition schedule (`add_charge_schedule`, `remove_charge_schedule`, `add_precondition_schedule`, `remove_precondition_schedule`)
- [ ] **Low power mode** — HHM: ❌ · Needs: CMD (verify Fleet API name) · Effort: S
- [ ] **Keep accessory power** — HHM: ❌ · Needs: CMD (verify name) · Effort: S
- [ ] **Software update** schedule / cancel — HHM: ❌ · Needs: CMD `schedule_software_update`, `cancel_software_update`; TEL `SoftwareUpdateVersion`, `SoftwareUpdateDownloadPercentComplete` · Effort: S
- [ ] **Navigation: send destination** — HHM: ❌ · Needs: CMD `share` / `navigation_request` · Effort: S
  E.g. from a calendar entry or a favorite charging station.
- [ ] **HomeLink** — HHM: ❌ · Needs: CMD `trigger_homelink` (requires location) · Effort: S
- [ ] **Keyless driving** (remote start) — HHM: ❌ · Needs: CMD `remote_start_drive` · Effort: S — confirm dialog, MEMBER only
- [ ] **Valet mode** on/off — HHM: ❌ · Needs: CMD `set_valet_mode` · Effort: S
- [ ] **Speed limit mode**: set limit, enable/disable, clear PIN — HHM: ❌ · Needs: CMD `speed_limit_*` · Effort: S
- [ ] **Guest mode** on/off — HHM: ❌ · Needs: CMD `guest_mode` · Effort: S
- [ ] **Drivers and invitations**: list/remove drivers, create/revoke invitations — HHM: ❌ · Needs: API `drivers`, `invitations` · Effort: M — ADMIN only
- [ ] **License plate** stored per vehicle (admin page) — HHM: ❌ · Needs: HHM · Effort: S
- [ ] **Nearby charging** — HHM: 🟡 (own charging module) · Needs: API `nearby_charging_sites` · Effort: S
  Show Supercharger availability from Tesla next to our EnBW/supercharge.info data.
- [ ] **Weather at the car** — HHM: 🟡 (home weather only) · Effort: S — reuse our DWD client for the car location.

## P4 — niche / later

- [ ] **Range map** (reachable area on a map, topography/traffic aware) — Effort: XL
- [ ] **Profiler** (live OBD-level data profiles: drivetrain, charging, climate, body, safety, navigation) — Needs: TEL high-frequency config · Effort: L
- [ ] **Firmware inspector** (raw latest firmware values) — Needs: TEL · Effort: M
- [ ] **Boombox** (`remote_boombox`) — Effort: S
- [ ] **Multiple vehicles** (Tessie: up to 5) — today HHM handles one VIN · Effort: M
- [ ] **Voice control** — partly covered by Communicator (reads the REST API automatically) and Telegram tools; add Telegram tool `tesla_*` later · Effort: S each
- [ ] **Phone/watch key** (Bluetooth unlock, walk-away lock) — not feasible in a web app, **out of scope**
- [ ] **Live activities / smartwatch apps / widgets** — out of scope (native apps); PWA push covers notifications
- [ ] **Third-party integrations** (IFTTT, Shortcuts, Alexa, Google, TeslaMate import …) — out of scope; HHM itself is the integration hub. Possibly: import of historical drives/charges from Tessie CSV export before cancelling Tessie (Effort: M, do this early to keep history)
- [ ] **Fleet features** (fleet dashboard, T4B, invoices management) — out of scope

## Cross-cutting rules for the implementation

- Each user-facing threshold/setting (alert thresholds, places, maintenance
  intervals, battery capacity) lives on an admin page in the DB
  (`application_settings` or own table), never in `application.properties`.
- Commands keep the UI guard pattern: re-read state right before sending,
  confirm dangerous ones (unlock, open trunk, keyless drive, valet/speed PIN).
  Security: read KIOSK via generic GET rule, commands MEMBER, drivers/invites ADMIN.
- Entities: extend `TeslaEntityMapper` (single id definition), no `deviceClass`
  except where a consumer exists (e.g. `door` only if it should count in the
  window check — probably not).
- Telemetry config: keep the subscribed field list in one place and document
  the interval per field (data cost vs. freshness).
- History tables: changeset per DDL (MariaDB autocommit), retention job per table.

## Open questions

1. Walk through the logged-in Tessie dashboard (`dash.tessie.com`) and add
   anything not covered by the docs (e.g. exact analytics views, settings pages).
2. Import Tessie history (drives/charges CSV) before the subscription ends?
3. Which alerts should be on by default?
4. One vehicle or several?
