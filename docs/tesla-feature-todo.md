# Tesla feature backlog (Tessie parity)

Goal: rebuild Tessie's functionality inside Household Manager's own Tesla view
(`/tablet/tesla`, `components/tesla-card/`, backend module `tesla/`) on top of the
direct Tesla Fleet API (live since PR #38, source "Tesla direkt", virtual key
paired). We rebuild **functionality**, not Tessie's branding or design.

**Data source: polling only.** Fleet Telemetry is not used: the home connection
is DS-Lite without public IPv4, so the car cannot stream to us. All state comes
from REST `vehicle_data` polling. Consequences for every item below:

- Polling a sleeping car must not wake it: check `vehicles/{id}` `state` first
  and only call `vehicle_data` when it is `online`. A car that sleeps has no
  fresh data; that is expected, not an error.
- Polling an awake car keeps it from falling asleep (phantom drain). Poll fast
  while driving/charging, slow while parked, and back off so the car can sleep.
- Interval(s) are an admin setting (Admin → Tesla), not a property.
- Drives, charges and idle periods are reconstructed from polled snapshots, so
  their resolution equals the poll interval (route paths and charge curves are
  coarse; short events can be missed).
- Field names marked `API` below are reference names; map each one to the
  actual `vehicle_data` key (e.g. `charge_state.battery_level`) when building it.

Status: inventory as of 2026-11-29. Sources:

- Tessie API reference (`developer.tessie.com/reference`, full endpoint list)
- Tessie help center, categories *Features* and *Integrations*
- Tessie pricing page (feature matrix Tessie / Tessie Pro / Fleet)
- Walkthrough of the logged-in web dashboard (`dash.tessie.com`, version 16.2,
  one Model 3): every page in the side menu was opened. What the dashboard shows
  is listed per item under "Tessie dashboard:"; a full page map is at the end.

Fleet API names below are the names we expect to use; every one must
be checked against Tesla's current documentation when the item is implemented
(fields and commands change with firmware).

## Legend

- **HHM today**: ✅ already in the Tesla view · 🟡 partly · ❌ missing
- **Effort**: S (≤ ½ day) · M (1–2 days) · L (several days) · XL (own project)
- **Needs**: `API` = Fleet API REST (vehicle_data / endpoints), `CMD` = signed
  vehicle command (virtual key, Vehicle Command Protocol), `HHM` = our own storage/logic (DB, flows, push)
- Priorities: **P1** foundation and daily use, **P2** history/analytics,
  **P3** comfort and settings, **P4** niche

## Already in HHM (baseline, keep working after the switch)

| Feature | Before (Tessie) | Fleet API replacement (polling) |
|---|---|---|
| Battery %, range (km) | `/state` | API `BatteryLevel`/`Soc`, `EstBatteryRange`/`RatedRange` |
| Charge limit (display) | `/state` | API `ChargeLimitSoc` |
| Charging state, kW, time to full, plugged in | `/state` | API `DetailedChargeState`, `ACChargingPower`/`DCChargingPower`, `TimeToFullCharge`, `ChargePortLatch`/`ChargingCableType` |
| Scheduled charging (display) | `/state` | API `ScheduledChargingPending`, `ScheduledChargingStartTime` |
| Lock / unlock (unlock confirmed in UI) | `command/lock`/`unlock` | CMD `door_lock` / `door_unlock`; API `Locked` |
| Charge port open / close | `command/open_charge_port` … | CMD `charge_port_door_open` / `_close`; API `ChargePortDoorOpen` |
| Climate on / off | `command/start_climate` … | CMD `auto_conditioning_start` / `_stop`; API `HvacPower` |
| Max defrost on / off | `command/start_max_defrost` … | CMD `set_preconditioning_max`; API `DefrostMode` |
| Inside / outside temp | `/state` | API `InsideTemp`, `OutsideTemp` |
| At home / driving | `/state` + Tractive home | API `Location`, `Gear`, `LocatedAtHome` |
| Vehicle image | Tesla compositor / own URL | unchanged (option codes from API `vehicle_data` / `options`) |
| Entities `sensor.tesla_<vin>_*`, `lock.tesla_<vin>` | polling | still polling (`vehicle_data`), interval from the admin page |

## P1 — foundation and daily use

- [ ] **Live state without waking the car** — HHM: 🟡 (5-min polling) · Needs: API · Effort: M
  Adaptive `vehicle_data` polling: check `vehicles/{id}` `state` first, never
  wake by polling; short interval while driving/charging, long while parked,
  pause after N minutes parked so the car can sleep. Intervals on Admin → Tesla.
  Show "asleep / online / offline" and the age of the last snapshot.
  Tessie dashboard: status line "asleep" with a wake button, battery %, range
  with the real-world range in brackets, "last seen" time.
- [ ] **Wake up** — HHM: ❌ · Needs: API `wake_up` · Effort: S
  Button + automatic wake before commands when the car sleeps.
- [ ] **Configurable quick actions** — HHM: 🟡 (four fixed buttons) · Needs: HHM · Effort: M
  Tessie dashboard: a grid of command buttons the user picks and orders
  (lock, climate, charge port, frunk, trunk, vent windows, sentry, flash, honk,
  defrost, valet …). Store the selection per view on an admin page.
- [x] **Full climate control** — HHM: ✅ (Fleet source only, `/tablet/tesla`) · Needs: CMD · Effort: M
  Tessie dashboard: climate page with target temperature (±), car outline with
  five seat heater buttons (front L/R, rear L/M/R), steering wheel heater,
  defrost, climate keeper (Keep/Dog/Camp), cabin overheat protection.
  - [x] Target temperature driver/passenger (`set_temps`; API `HvacLeftTemperatureRequest`/`Right…`)
  - [x] Seat heating per seat, levels 0–3 (`remote_seat_heater_request`; API `SeatHeaterLeft` …), incl. three rear seats
  - [x] Seat cooling (ventilated seats, `remote_seat_cooler_request`)
  - [x] Steering wheel heater (`remote_steering_wheel_heater_request`; API `HvacSteeringWheelHeatLevel`)
  - [x] Climate keeper: Keep / Dog / Camp (`set_climate_keeper_mode`; API `ClimateKeeperMode`)
  - [x] Cabin overheat protection on/off/fan-only + temperature (`set_cabin_overheat_protection`, `set_cop_temp`)
  - [x] Bioweapon defense mode (`set_bioweapon_mode`, only if equipped)
- [x] **Full charging control** — HHM: ✅ (charging panel in `/tablet/tesla`) · Needs: CMD · Effort: M
  - [x] Start / stop charging (`charge_start` / `charge_stop`)
  - [x] Set charge limit (slider, `set_charge_limit`)
  - [x] Set charging amps (`set_charging_amps`; `charge_state.charge_current_request`)
  - [x] Voltage / current / phases while charging (`charger_voltage`, `charger_actual_current`, `charger_phases`)
  - [x] Scheduled charging start time on/off (`set_scheduled_charging`, legacy command — newer firmware may want `add_charge_schedule`; not verified against the car)
- [x] **Openings** — HHM: ✅ (2026-11-29, panel "Türen und Fenster" in `/tablet/tesla`) · Needs: CMD + API · Effort: M
  - [x] Frunk / trunk (`actuate_trunk` front/rear; API `DoorState`)
  - [x] Vent / close windows (`window_control` vent/close, needs location for close; API `FdWindow`, `FpWindow`, `RdWindow`, `RpWindow`)
  - [ ] Sunroof vent/close (`sun_roof_control`, only if equipped)
  - [ ] Tonneau open/close (Cybertruck only — skip unless needed)
  - [x] Door/window/trunk state shown on a top view of the car (not on the photo)
- [x] **Sentry mode** — HHM: ✅ · Needs: CMD `set_sentry_mode` + API `SentryMode` · Effort: S
  Button „Wächter“ in the Tesla view (off asks first), `vehicle_state.sentry_mode` from the
  regular poll (no extra requests), entity `binary_sensor.tesla_<vin>_sentry`.
- [ ] **Flash lights / honk** — HHM: ❌ · Needs: CMD `flash_lights`, `honk_horn` · Effort: S
- [x] **Map with live location** — HHM: ✅ (map in `/tablet/tesla`, from the regular poll) · Needs: API `Location`, `GpsHeading` · Effort: M
  Reuse Leaflet (`shared/leaflet-icons.util.ts`), heading arrow, "parked since".
- [ ] **Tire pressure (TPMS)** — HHM: ❌ · Needs: API `TpmsPressureFl/Fr/Rl/Rr` + HHM history · Effort: M
  Tessie dashboard: four values on a car outline, 30-day history chart per
  tire with the recommended pressure and a tolerance band, CSV export.
  Warning threshold on an admin page.
- [ ] **Odometer, software version, gear, speed** — HHM: ❌ · Needs: API `Odometer`, `Version`, `Gear`, `VehicleSpeed` · Effort: S
- [x] **Alerts / notifications** (via our Web Push + Telegram, configurable per alert on an admin page) — HHM: 🟡 (built 2026-11-29, Admin → Tesla → Warnungen; open items below) · Needs: API + HHM · Effort: L
  Tessie dashboard: one settings page with switches, split into General,
  Driving, Charging, Maintenance. Rebuild each as a built-in alert with its own
  switch and parameter:
  - General
    - [x] Software update available
    - [x] Software update installed (version change from the regular poll, 2026-11-30)
    - [x] Weather warning: rain while a window, door or trunk is open (combine with our rain radar `binary_sensor.rain_radar_raining`)
    - [x] Left unlocked (option "except at home")
    - [x] Climate safety: dog/climate mode on and cabin temp above a set value (option "climate only")
    - [ ] Sentry motion detected (needs telemetry, not possible with polling)
    - [ ] Sentry alarm triggered (needs telemetry, not possible with polling)
    - [ ] Firmware (hardware/service) alerts (needs extra billed `recent_alerts` calls)
  - Driving
    - [x] Drive start / drive end
    - [x] Speed above a set value
    - [x] Odometer above a set value
    - [x] Arrive at / leave a place (home only until saved places exist)
  - Charging
    - [x] Charging started / finished
    - [x] Charging power reduced (AC current below the requested amps by a set %, 2026-11-30) / [x] charger delivers no power
    - [x] Battery below (or above) a set %
    - [x] Not plugged in at a place (home only, from a set time)
  - Maintenance (date/mileage based, HHM only, each with "last done" date)
    - [x] Low tire pressure (threshold in bar)
    - [x] Tire rotation (every 10 000 km)
    - [x] Brake fluid check (every 4 years)
    - [x] Brake caliper cleaning (yearly, winter regions)
    - [x] Cabin air filter (every 2 years)
    - [x] A/C desiccant bag (every 6 years)
- [ ] **Command result feedback and command log** — HHM: 🟡 · Needs: CMD responses + HHM · Effort: M
  Map Vehicle Command Protocol errors (asleep, key missing, not allowed) to clear
  UI text; never 401 (auth interceptor). Tessie dashboard ("Activity → Commands"):
  table of every command with time, command, source (app, automation, schedule,
  integration) and result. Our audit log already records the actor; add a
  Tesla-filtered view with result.

## P2 — history and analytics

- [ ] **Drive tracking** — HHM: 🟡 (basic, from polls) · Needs: API + HHM tables · Effort: XL
  Detect drives from `Gear`/`VehicleSpeed`/`Location`; store start/end time,
  place (reverse geocoding), distance, duration, energy used, efficiency
  (Wh/km), average/max speed, temperature; route path per drive.
  - [x] Drive detection and storage (odometer-based, from the existing polls;
    no extra Tesla API calls, table `tesla_drive`, 5 years retention)
  - [x] Basic drive list with route map in `/tablet/tesla` (7/30/90 days,
    distance, battery/range used, top speed)
  - [ ] Drive list: date range picker, filters, multi-select, paging, sort
  - [ ] Drive detail: map with route and a replay slider, electricity cost vs.
    fuel cost of a comparable combustion car, energy and Wh/km, charts over the
    drive for battery, speed (avg/max), elevation, range efficiency, odometer,
    inside/outside temperature
  - [ ] Drive map: all routes of the selected period on one map
  - [ ] Tag drives (business/private) — Tessie `set_drive_tag`
  - [ ] CSV export (and import)
  - [ ] Drive analytics per day/week/month: distance, FSD distance, energy,
    electricity cost and cost per km (price from our utility prices), fuel cost
    (configurable fuel price and consumption, admin page), duration, speed,
    number of drives, efficiency, efficiency by speed and by outside temperature
- [ ] **Charge tracking** — HHM: 🟡 (basic, from polls) · Needs: API + HHM · Effort: L
  Each session: place, start/end, energy added (kWh), SOC from/to, max power,
  AC/DC (`FastChargerPresent`/`FastChargerType`), cost.
  - [x] Session detection and storage (charging state from the existing polls;
    no extra Tesla API calls, table `tesla_charge` with the charge curve,
    5 years retention)
  - [x] Basic charge list with place map in `/tablet/tesla` (7/30/90 days,
    kWh, SOC from → to, duration, range added, peak power, AC/DC, km since
    the last charge)
  - [ ] Charge list: date range, filters, select, sort; card with place, cost, SOC from → to with times, kWh, duration, small map
  - [ ] Charge detail: map, SOC from/to, electricity cost and saved fuel cost,
    odometer, km since last charge, duration; energy used from the grid vs.
    added to the battery and charging efficiency (%); charts over the session for
    battery %, range added, power (avg/peak kW), current (avg/peak A), voltage
    (avg/peak V), inside and outside temperature
  - [ ] Charge map: all charging places of the period
  - [ ] Charge analytics per day/week/month: range added, energy added, energy
    used, electricity cost (total and per kWh), saved fuel cost, charging
    efficiency, duration, number of charges
  - [ ] Cost per session from the price of the saved place (see "Saved places"); home price from our utility prices (`MeterCostCalculator`); manual cost entry for public chargers (Tessie `set_charge_cost`); "recalculate history" after a price change
  - [ ] Supercharger invoices (Fleet API charging history/invoices endpoints — verify availability)
  - [ ] CSV export
- [ ] **Idle tracking / phantom drain** — HHM: 🟡 (basic, from polls) · Needs: API + HHM · Effort: M
  Periods neither driving nor charging ("Parkvorgänge"). Tessie dashboard:
  list like drives (place, SOC from/to, duration, kWh lost); detail with map,
  duration, cost of the lost energy, share of time asleep (%), battery kWh lost,
  charger kWh, charts for battery, range, power; idle map and idle analytics.
  - [x] Period detection and storage (gear/charging state, odometer and battery
    from the existing polls plus the "asleep" answers; no extra Tesla API
    calls, table `tesla_idle`, 5 years retention)
  - [x] Basic idle list with place map in `/tablet/tesla` (running period
    first; 7/30/90 days, SOC from → to, % and km lost, %/day, share asleep,
    sentry/climate/plugged in)
  - [ ] kWh lost and cost of the lost energy (needs the battery capacity)
  - [ ] Idle detail with charts, idle map and idle analytics
- [x] **Activity timeline** — HHM: 🟡 (2026-11-30, card "Aktivität" on `/tesla`) · Needs: HHM time series · Effort: M
  Tessie dashboard ("Aktivität"): range picker (last 24 h …), a coloured
  timeline bar with time totals for driving, charging, parked, offline; charts
  for battery, range, energy, odometer, inside/outside temperature and power;
  CSV export. Same data as "Historical states" below.
  - [x] Timeline bar 24 h / 3 / 7 / 30 days from the recorded drives, charges
    and idles, time per kind ("Keine Daten" for gaps), km driven, kWh added,
    battery level at the recorded points (`GET /v1/tesla/activity`)
  - [x] Charts for range, odometer, temperatures and power: card
    "Zustandsverlauf" (see "Historical states")
  - [ ] CSV export
- [x] **Sentry tracking** — HHM: 🟡 (2026-11-30, card "Wächter-Verlauf" on `/tesla`) · Needs: API `SentryMode` + alerts · Effort: M
  Tessie dashboard ("Activity → Sentry", paid tier): map and timeline of all
  security events detected by the car.
  - [x] Sentry periods from the regular poll (start/end, place home/away on a
    map, battery and range used, %/h), 7/30/90 days with totals
  - [ ] Security events (motion, alarm) with map and clips (need Fleet
    Telemetry, not possible with polling)
- [x] **Battery health** — HHM: 🟡 (2026-11-30, card "Batteriezustand" on `/tesla`) · Needs: API `EnergyRemaining`, `PackVoltage`, `RatedRange`… + HHM · Effort: L
  Tessie dashboard: health % and degradation % with a bar against the fleet,
  capacity original vs. current (kWh) with a chart over odometer and the fleet
  average, max range (after each charge > 5 kWh), charge cycles, lifetime energy
  used and lifetime energy charged (kWh) as charts; hint "charge to 100 % once
  for better values"; "set battery date" (replaced on), CSV export. Settings on
  an admin page.
  - [x] Health and degradation %, current usable capacity and max range at 100 %
    vs. the original values (Admin → Tesla), equivalent cycles and energy charged,
    chart per charge (`GET /v1/tesla/battery`), all from the recorded charges
    (`tesla_charge`), no extra Tesla API calls, no own table
  - [ ] Fleet comparison, chart over odometer against the fleet average,
    "battery replaced on" date, lifetime energy used, CSV export
  - [ ] Use the estimated capacity for kWh/cost of idle drain and drives
- [x] **Real-world range** — HHM: ✅ (2026-11-30, card "Reale Reichweite" on `/tesla`) · Needs: drive history · Effort: M
  Range from own observed consumption (basis selectable: all time / last N km).
  Efficiency = distance / rated range used over the recorded drives; real range now and at 100 %,
  Wh/km from the battery-health capacity. No extra Tesla request, no new table.
- [x] **Consumption** — HHM: ✅ (2026-11-30, card "Verbrauch" on `/tesla`) · Needs: drive history · Effort: M
  Wh/km over time and against outside temperature. Wh/km and km per day (30 days), week (90 days)
  or month (12 months) plus 5 °C bands by outside temperature, energy from the rated range used and
  the battery-health capacity (`GET /v1/tesla/consumption`). No extra Tesla request, no new table.
- [x] **Software history and release notes** — HHM: 🟡 (2026-11-30, card "Software" on `/tesla`) · Needs: API `Version`, API `release_notes` · Effort: S
  Tessie dashboard: installed versions with dates; release notes; separate
  "software tracker" with the rollout of versions across the fleet.
  - [x] Installed version, pending update and every recorded version change with date and days
    installed (`GET /v1/tesla/software`, table `tesla_software_version`), from `vehicle_state.car_version`
    / `software_update` of the regular poll, no extra Tesla API calls
  - [ ] Release notes (needs the billed `release_notes` endpoint), fleet software tracker (out of scope)
- [x] **Firmware alerts** — HHM: 🟡 (2026-11-30, Admin → Tesla → Warnungen) · Needs: API `recent_alerts` · Effort: M
  List of hardware/service alerts with time; raw-data viewer (JSON) for one alert.
  - [x] Push/Telegram when a software update is available and when it is installed (from `vehicle_state` of
    the regular poll, Tessie and Fleet alike, no extra Tesla API calls)
  - [ ] Hardware/service alert list (needs the billed `recent_alerts` endpoint, left out on purpose)
- [ ] **Self-driving (FSD) statistics** — HHM: ❌ · Needs: Fleet Telemetry · Effort: L
  Share of km driven by FSD per drive and over time; colored route segments.
  **Not feasible with polling (checked 2026-11-30):** `vehicle_data` has no
  autopilot/FSD engagement state and no FSD odometer. Tessie gets this from
  Fleet Telemetry (`AutopilotState`, `SelfDrivingMilesSinceReset`), which needs
  a publicly reachable mTLS endpoint — impossible on the DS-Lite line without a
  VPS relay. Parked until telemetry runs.
- [x] **Historical states** — HHM: 🟡 (2026-11-30, card "Zustandsverlauf" on `/tesla`) · Needs: HHM time series · Effort: M
  Generic history of key values (battery, range, temps) for charts in the view.
  - [x] Every regular read and every "asleep" answer stored in `tesla_state_point`
    (state driving/charging/awake/asleep/offline plus battery, range, inside and
    outside temperature, odometer, charging power, speed; no extra Tesla API
    calls, 1 year retention), state bar with time per state, chart per value
    (`GET /v1/tesla/states`)
  - [ ] "Offline" separate from "asleep" with the Fleet source (both answer
    HTTP 408; telling them apart needs an extra `vehicles/{id}` call), CSV export
- [ ] **Cost forecast and savings tips** — HHM: 🟡 (2026-11-30, card "Kostenprognose" on `/tesla`) · Needs: charge + idle history · Effort: M
  Tessie dashboard ("Kostenprognosen"): expected charging cost per month, year
  and 5 years, split into home / Supercharger / other, from the last 30 days.
  Plus recommendations with a yearly saving: idle efficiency, charging schedule
  (off-peak), energy tariff, sentry usage, tire pressure, wheel size.
  - [x] Forecast per month / year / 5 years from the recorded charges of the last 30 or 90 days, split into home / Supercharger / on the road, cost per 100 km; prices and AC loss on Admin → Tesla (home falls back to the utility electricity price)
  - [ ] Savings tips with a yearly saving

## P3 — comfort, schedules and settings

- [ ] **Automations** — HHM: ❌ as Tesla-specific · Needs: flow nodes · Effort: M
  Do **not** build a second automation engine: add a flow node `tesla-command`
  and Tesla entities/events as triggers. Tessie's trigger types map to existing
  flow triggers:
  - [ ] Repeating at time/days, optionally only at a location (`schedule-trigger` + location condition)
  - [ ] One-off at date/time
  - [ ] On arrival / on departure at a place (location entity change)
  - [ ] On plugged in
  - [ ] On sentry motion / sentry alarm
  - [ ] Option "show notification when it ran" (flow: add a `push-send` branch)
  - [ ] Automation history (Tessie "Verlauf") — covered by our system log
  Actions offered by Tessie's automations (the `tesla-command` node needs all of
  them): start/stop climate, set temperature, all seat heaters on/off, single
  seat heater on/off, steering wheel heater on/off, defrost on/off, start/stop
  charging, set charge limit, set charging amps, lock, unlock, open frunk,
  open/close trunk, open/unlatch and close charge port, vent and close windows,
  sentry on/off, valet on/off, camp/keep/dog mode on/off, keep accessory power
  on/off, low power mode on/off, cabin overheat protection and its temperature,
  flash lights, honk, fart, navigate to place, trigger HomeLink, remote start.
  Flow examples: climate on weekday mornings when home, sentry off on arrival
  home, close windows when plugged in.
- [ ] **Vehicle schedules (car-side)** — HHM: 🟡 (display only) · Needs: CMD · Effort: M
  Tessie dashboard: two lists (preconditioning, charging), each entry with time,
  days or one-off, location, on/off toggle.
  - [ ] Scheduled charging (`set_scheduled_charging`)
  - [ ] Scheduled departure / preconditioning (`set_scheduled_departure`)
  - [ ] Newer schedule lists: add/remove charge schedule, add/remove precondition schedule (`add_charge_schedule`, `remove_charge_schedule`, `add_precondition_schedule`, `remove_precondition_schedule`)
- [ ] **Low power mode** — HHM: ❌ · Needs: CMD (verify Fleet API name) · Effort: S
- [ ] **Keep accessory power** — HHM: ❌ · Needs: CMD (verify name) · Effort: S
  Tessie dashboard: both as buttons on the battery panel, next to drain rate
  (%/h) and energy remaining (kWh).
- [ ] **Software update** schedule / cancel — HHM: ❌ · Needs: CMD `schedule_software_update`, `cancel_software_update`; API `SoftwareUpdateVersion`, `SoftwareUpdateDownloadPercentComplete` · Effort: S
- [ ] **Saved places** — HHM: 🟡 (one home for the dog tracker, own one for charging) · Needs: HHM · Effort: M
  Tessie dashboard: list with filter, "add place"; per place: name, map with a
  radius slider, "set as home", "send to car" (navigation), charging price per
  kWh, per minute and per session, time-of-use price plans, "recalculate charge
  history". Places feed arrive/leave alerts, automations and charge costs.
- [ ] **Navigation: send destination** — HHM: ❌ · Needs: CMD `share` / `navigation_request` · Effort: S
  E.g. from a saved place, a calendar entry or a favorite charging station.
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
- [ ] **Settings** (admin page "Tesla") — HHM: 🟡 (token, VIN, interval) · Effort: S
  Tessie settings worth copying: units and display, electricity cost (default
  price per kWh), fuel cost (price and consumption of a comparable car for the
  savings figures), Tesla account connection status, data export (raw data
  CSV/JSON).

## P4 — niche / later

- [ ] **Range map** (reachable area on a map, topography/traffic aware) — Effort: XL
- [ ] **Profiler** (live data dashboards streamed at high frequency) — **not feasible** (needs Fleet Telemetry, which we don't use) · Effort: –
  Tessie dashboard: pick one profile — performance and handling, charging
  (charger, battery, energy flow), climate (HVAC), body and lighting (doors,
  windows, lights), safety and protection, navigation and infotainment, vehicle
  info (model, software, settings), "turbo" (all signals). Tessie warns it
  reconfigures the car's telemetry and is resource-intensive.
- [ ] **Firmware inspector** (raw latest `vehicle_data` JSON as a debug view) — Needs: API · Effort: S
- [ ] **Boombox / fart** (`remote_boombox`) — Effort: S
- [ ] **Multiple vehicles** (Tessie: up to 5) — today HHM handles one VIN · Effort: M
- [ ] **Voice control** — partly covered by Communicator (reads the REST API automatically) and Telegram tools; add Telegram tool `tesla_*` later · Effort: S each
- [ ] **Phone/watch key** (Bluetooth unlock, walk-away lock) — not feasible in a web app, **out of scope**
- [ ] **Live activities / smartwatch apps / widgets** — out of scope (native apps); PWA push covers notifications
- [ ] **Third-party integrations** — out of scope; HHM itself is the integration hub. Tessie lists Alexa, Apple Watch, ChatGPT, Claude, Flic, Gemini, Google Assistant, Grok, Home Assistant, Homey, HomeKit, IFTTT, Nikola (data import), Raycast and more. Possibly: import of historical drives/charges from the Tessie CSV export before cancelling Tessie (Effort: M, do this early to keep history)
- [ ] **News, fleet software tracker, system status** (Tessie "Mehr") — out of scope
- [ ] **Fleet features** (fleet dashboard, T4B, invoices management) — out of scope

## Cross-cutting rules for the implementation

- Each user-facing threshold/setting (alert thresholds, places, maintenance
  intervals, battery capacity, fuel price) lives on an admin page in the DB
  (`application_settings` or own table), never in `application.properties`.
- Commands keep the UI guard pattern: re-read state right before sending,
  confirm dangerous ones (unlock, open trunk, keyless drive, valet/speed PIN).
  Security: read KIOSK via generic GET rule, commands MEMBER, drivers/invites ADMIN.
- Entities: extend `TeslaEntityMapper` (single id definition), no `deviceClass`
  except where a consumer exists (e.g. `door` only if it should count in the
  window check — probably not).
- Polling: one poller owns all `vehicle_data` calls (no second caller); it
  decides the interval from the car state and never wakes a sleeping car.
  Count Fleet API calls per day (Tesla bills per request) and show it on
  Admin → Tesla.
- History tables: changeset per DDL (MariaDB autocommit), retention job per table.
- List pages (drives, charges, idles) share one pattern: date range picker,
  filters, paging, card with small map, detail page with charts, map page,
  analytics page per day/week/month, CSV export. Build it once.

## Tessie dashboard page map (reference)

| Menu | Content |
|---|---|
| Dashboard | Status, battery/range, wake, quick actions, climate, tires, schedules, software, firmware |
| Fahrten (drives) | List · Karte (map) · Analysen (analytics) |
| Ladevorgänge (charges) | List · Karte · Analysen |
| Parkvorgänge (idles) | List · Karte · Analysen |
| Aktivität | Timeline + charts · Befehle (command log) · Wächter (sentry events) |
| Batteriezustand | Battery health |
| Automatisierung | One-off, repeating, on arrival, on departure, plugged in, sentry motion, sentry alarm; time zone; history |
| Benachrichtigungen | General · Fahrt · Aufladen · Wartung |
| Profiler | Live telemetry profiles |
| Gespeicherte Orte | Places with radius and charging prices |
| Kostenprognosen | Cost forecast + savings tips |
| Integrationen | Third-party integrations |
| Mehr | News, recommendations, software tracker, system status |
| Einstellungen | Account, billing, security, display, electricity cost, fuel cost, connectivity, developer, import, export |

## Open questions

1. Import Tessie history (drives/charges CSV) before the subscription ends?
2. Which alerts should be on by default?
3. One vehicle or several?
4. Order of implementation after P1: drives first, or charges/costs first?
