package com.household.manager.tesla.alert;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * The only definition of when a Tesla alert fires (pure, no I/O). Two kinds:
 * <ul>
 *   <li>transitions (drive start, charging finished, home …) compare with the previous read;
 *       without a previous read nothing fires,</li>
 *   <li>conditions (battery below, left unlocked …) fire once when they become true and stay
 *       quiet until they are false again.</li>
 * </ul>
 * Data come from polling, so an alert is at most one poll interval late and short events
 * between two reads (a 5-minute drive) can be missed.
 */
public final class TeslaAlertEvaluator {

    /** Software update states that mean "ready to install / installing soon". */
    static final Set<String> UPDATE_READY = Set.of("available", "scheduled", "downloading", "downloading_wifi_wait");
    /** Below the charge limit minus this many points the car must not taper the AC current yet. */
    static final int TAPER_MARGIN_PERCENT = 3;
    static final Set<String> KEEPER_ON = Set.of("on", "dog", "camp");

    private TeslaAlertEvaluator() {
    }

    public static List<TeslaAlert> evaluate(TeslaAlertSettings settings, TeslaAlertInputs in,
                                            TeslaAlertMemory memory, Instant now, ZoneId zone) {
        List<TeslaAlert> alerts = new ArrayList<>();
        transitions(settings, in, memory, alerts);
        general(settings, in, memory, now, alerts);
        driving(settings, in, memory, alerts);
        charging(settings, in, memory, now, zone, alerts);
        tirePressure(settings, in, memory, alerts);
        if (in.odometerKm() != null) {
            memory.setLastOdometerKm(in.odometerKm());
        }
        if (in.name() != null) {
            memory.setLastName(in.name());
        }
        alerts.addAll(maintenance(settings, memory, now.atZone(zone).toLocalDate()));
        return alerts;
    }

    /** Date and mileage based maintenance; also run once a day without a fresh read. */
    public static List<TeslaAlert> maintenance(TeslaAlertSettings settings, TeslaAlertMemory memory, LocalDate today) {
        List<TeslaAlert> alerts = new ArrayList<>();
        for (TeslaAlertType type : TeslaAlertType.values()) {
            if (!type.isMaintenance()) {
                continue;
            }
            TeslaAlertRule rule = settings.rule(type);
            String marker = rule.enabled() ? dueMarker(type, settings.threshold(type), rule, memory.getLastOdometerKm(), today)
                    : null;
            if (marker == null) {
                if (!rule.enabled()) {
                    memory.getMaintenanceNotified().remove(type);
                }
                continue;
            }
            if (!marker.equals(memory.getMaintenanceNotified().get(type))) {
                memory.getMaintenanceNotified().put(type, marker);
                alerts.add(new TeslaAlert(type, "Wartung fällig: " + maintenanceName(type) + "."));
            }
        }
        return alerts;
    }

    /** Marker of the current due date, {@code null} when not due or "last done" is unknown. */
    static String dueMarker(TeslaAlertType type, double interval, TeslaAlertRule rule, Double odometerKm,
                            LocalDate today) {
        if (type.maintenanceByKm()) {
            if (rule.lastDoneKm() == null || odometerKm == null || odometerKm < rule.lastDoneKm() + interval) {
                return null;
            }
            return "km:" + rule.lastDoneKm() + "+" + interval;
        }
        if (rule.lastDoneDate() == null) {
            return null;
        }
        LocalDate due = rule.lastDoneDate().plusMonths(Math.round(interval));
        return today.isBefore(due) ? null : "date:" + due;
    }

    private static void transitions(TeslaAlertSettings s, TeslaAlertInputs in, TeslaAlertMemory memory,
                                    List<TeslaAlert> alerts) {
        boolean driving = in.driving();
        if (memory.getLastDriving() != null && memory.getLastDriving() != driving) {
            TeslaAlertType type = driving ? TeslaAlertType.DRIVE_START : TeslaAlertType.DRIVE_END;
            if (s.enabled(type)) {
                String battery = in.batteryLevel() == null ? "" : " Akku " + in.batteryLevel() + " %.";
                alerts.add(new TeslaAlert(type, (driving ? "Fahrt begonnen." : "Fahrt beendet.") + battery));
            }
        }
        memory.setLastDriving(driving);

        Boolean home = in.atHome();
        if (home != null) {
            if (memory.getLastAtHome() != null && !memory.getLastAtHome().equals(home)) {
                TeslaAlertType type = home ? TeslaAlertType.ARRIVE_HOME : TeslaAlertType.LEAVE_HOME;
                if (s.enabled(type)) {
                    alerts.add(new TeslaAlert(type, home ? "Zuhause angekommen." : "Zuhause verlassen."));
                }
            }
            memory.setLastAtHome(home);
        }

        String charging = in.chargingState();
        if (charging != null) {
            String previous = memory.getLastChargingState();
            if (previous != null && !previous.equalsIgnoreCase(charging)) {
                if (s.enabled(TeslaAlertType.CHARGING_STARTED) && isCharging(charging) && !isCharging(previous)) {
                    alerts.add(new TeslaAlert(TeslaAlertType.CHARGING_STARTED, "Laden gestartet"
                            + (in.batteryLevel() == null ? "." : " bei " + in.batteryLevel() + " %.")));
                }
                if (s.enabled(TeslaAlertType.CHARGING_FINISHED) && "Complete".equalsIgnoreCase(charging)) {
                    alerts.add(new TeslaAlert(TeslaAlertType.CHARGING_FINISHED, "Laden beendet"
                            + (in.batteryLevel() == null ? "." : ", Akku " + in.batteryLevel() + " %.")));
                }
            }
            memory.setLastChargingState(charging);
        }
    }

    private static void general(TeslaAlertSettings s, TeslaAlertInputs in, TeslaAlertMemory memory, Instant now,
                                List<TeslaAlert> alerts) {
        if (s.enabled(TeslaAlertType.SOFTWARE_UPDATE) && in.softwareUpdateStatus() != null
                && UPDATE_READY.contains(in.softwareUpdateStatus().toLowerCase(Locale.ROOT))) {
            String version = in.softwareUpdateVersion() == null ? "" : in.softwareUpdateVersion();
            if (!version.equals(memory.getNotifiedUpdateVersion())) {
                memory.setNotifiedUpdateVersion(version);
                alerts.add(new TeslaAlert(TeslaAlertType.SOFTWARE_UPDATE,
                        "Software-Update" + (version.isBlank() ? "" : " " + version) + " verfügbar."));
            }
        }

        softwareInstalled(s, in, memory, alerts);

        Boolean rainOpen = in.raining() == null || in.openings() == null || in.atHome() == null ? null
                : in.raining() && in.atHome() && !in.openings().isEmpty();
        condition(s, memory, TeslaAlertType.RAIN_WHILE_OPEN, rainOpen,
                () -> "Es regnet und am Auto ist offen: " + String.join(", ", in.openings()) + ".", alerts);

        leftUnlocked(s, in, memory, now, alerts);

        Boolean climateHot = null;
        if (in.insideTemp() != null) {
            boolean keeperOn = in.climateKeeperMode() != null
                    && KEEPER_ON.contains(in.climateKeeperMode().toLowerCase(Locale.ROOT));
            boolean dogOnly = s.option(TeslaAlertType.CLIMATE_SAFETY);
            boolean watched = dogOnly ? "dog".equalsIgnoreCase(in.climateKeeperMode())
                    : keeperOn || Boolean.TRUE.equals(in.climateOn());
            climateHot = watched && in.insideTemp() > s.threshold(TeslaAlertType.CLIMATE_SAFETY);
        }
        condition(s, memory, TeslaAlertType.CLIMATE_SAFETY, climateHot,
                () -> "Klima läuft, aber im Innenraum sind " + format(in.insideTemp()) + " °C.", alerts);
    }

    /** Fires when the installed version differs from the last read; a first read only remembers it. */
    private static void softwareInstalled(TeslaAlertSettings s, TeslaAlertInputs in, TeslaAlertMemory memory,
                                          List<TeslaAlert> alerts) {
        String version = in.softwareVersion();
        if (version == null) {
            return;
        }
        String previous = memory.getLastSoftwareVersion();
        memory.setLastSoftwareVersion(version);
        if (previous == null || previous.equals(version) || !s.enabled(TeslaAlertType.SOFTWARE_INSTALLED)) {
            return;
        }
        alerts.add(new TeslaAlert(TeslaAlertType.SOFTWARE_INSTALLED,
                "Software " + version + " installiert (vorher " + previous + ")."));
    }

    /**
     * AC charging with less current than the car asked for (requested amps capped by the charger).
     * DC fast charging, the ramp-up ("Starting") and the taper close to the charge limit never count.
     */
    static Boolean chargingPowerReduced(TeslaAlertInputs in, double thresholdPercent) {
        if (in.chargingState() == null) {
            return null;
        }
        if (!"Charging".equalsIgnoreCase(in.chargingState())) {
            return isCharging(in.chargingState()) ? null : Boolean.FALSE;
        }
        if (Boolean.TRUE.equals(in.fastChargerPresent())) {
            return false;
        }
        Integer actual = in.chargerActualCurrent();
        Integer target = in.chargeCurrentTarget();
        if (actual == null || target == null || target <= 0 || in.batteryLevel() == null || in.chargeLimit() == null) {
            return null;
        }
        if (in.batteryLevel() >= in.chargeLimit() - TAPER_MARGIN_PERCENT) {
            return false;
        }
        return actual < target * (1 - thresholdPercent / 100.0);
    }

    private static void leftUnlocked(TeslaAlertSettings s, TeslaAlertInputs in, TeslaAlertMemory memory,
                                     Instant now, List<TeslaAlert> alerts) {
        if (in.locked() == null) {
            return;
        }
        boolean exceptHome = s.option(TeslaAlertType.LEFT_UNLOCKED);
        boolean unlockedParked = !in.locked() && !in.driving() && !(exceptHome && Boolean.TRUE.equals(in.atHome()));
        if (!unlockedParked) {
            memory.setUnlockedSince(null);
            condition(s, memory, TeslaAlertType.LEFT_UNLOCKED, false, () -> "", alerts);
            return;
        }
        if (memory.getUnlockedSince() == null) {
            memory.setUnlockedSince(now);
        }
        Duration wait = Duration.ofMinutes(Math.round(s.threshold(TeslaAlertType.LEFT_UNLOCKED)));
        if (!now.isBefore(memory.getUnlockedSince().plus(wait))) {
            condition(s, memory, TeslaAlertType.LEFT_UNLOCKED, true, () -> "Das Auto ist nicht verriegelt.", alerts);
        }
    }

    private static void driving(TeslaAlertSettings s, TeslaAlertInputs in, TeslaAlertMemory memory,
                                List<TeslaAlert> alerts) {
        Boolean fast;
        if (in.speedKmh() != null) {
            fast = in.speedKmh() > s.threshold(TeslaAlertType.SPEED_ABOVE);
        } else {
            fast = in.driving() ? null : Boolean.FALSE;
        }
        condition(s, memory, TeslaAlertType.SPEED_ABOVE, fast,
                () -> "Das Auto fährt " + Math.round(in.speedKmh()) + " km/h.", alerts);

        Boolean far = in.odometerKm() == null ? null : in.odometerKm() > s.threshold(TeslaAlertType.ODOMETER_ABOVE);
        condition(s, memory, TeslaAlertType.ODOMETER_ABOVE, far,
                () -> "Kilometerstand " + Math.round(in.odometerKm()) + " km erreicht.", alerts);
    }

    private static void charging(TeslaAlertSettings s, TeslaAlertInputs in, TeslaAlertMemory memory, Instant now,
                                 ZoneId zone, List<TeslaAlert> alerts) {
        Boolean noPower = in.chargingState() == null ? null : "NoPower".equalsIgnoreCase(in.chargingState());
        condition(s, memory, TeslaAlertType.CHARGER_NO_POWER, noPower,
                () -> "Eingesteckt, aber die Ladesäule liefert keinen Strom.", alerts);

        condition(s, memory, TeslaAlertType.CHARGING_POWER_REDUCED,
                chargingPowerReduced(in, s.threshold(TeslaAlertType.CHARGING_POWER_REDUCED)),
                () -> "Ladestrom reduziert: " + in.chargerActualCurrent() + " A statt " + in.chargeCurrentTarget()
                        + " A.", alerts);

        Integer battery = in.batteryLevel();
        condition(s, memory, TeslaAlertType.BATTERY_BELOW,
                battery == null ? null : battery < s.threshold(TeslaAlertType.BATTERY_BELOW),
                () -> "Akku nur noch " + battery + " %.", alerts);
        condition(s, memory, TeslaAlertType.BATTERY_ABOVE,
                battery == null ? null : battery > s.threshold(TeslaAlertType.BATTERY_ABOVE),
                () -> "Akku bei " + battery + " %.", alerts);

        if (!s.enabled(TeslaAlertType.NOT_PLUGGED_IN_HOME) || battery == null || in.pluggedIn() == null) {
            return;
        }
        ZonedDateTime local = now.atZone(zone);
        LocalTime from = parseTime(s.rule(TeslaAlertType.NOT_PLUGGED_IN_HOME).time(),
                TeslaAlertType.NOT_PLUGGED_IN_HOME.getDefaultTime());
        boolean due = Boolean.TRUE.equals(in.atHome()) && !in.pluggedIn() && !in.driving()
                && battery < s.threshold(TeslaAlertType.NOT_PLUGGED_IN_HOME) && !local.toLocalTime().isBefore(from);
        if (due && !local.toLocalDate().equals(memory.getNotPluggedNotifiedOn())) {
            memory.setNotPluggedNotifiedOn(local.toLocalDate());
            alerts.add(new TeslaAlert(TeslaAlertType.NOT_PLUGGED_IN_HOME,
                    "Zu Hause nicht eingesteckt, Akku " + battery + " %."));
        }
    }

    private static void tirePressure(TeslaAlertSettings s, TeslaAlertInputs in, TeslaAlertMemory memory,
                                     List<TeslaAlert> alerts) {
        List<Double> pressures = in.tirePressureBar();
        if (pressures == null || pressures.stream().allMatch(Objects::isNull)) {
            return;
        }
        double limit = s.threshold(TeslaAlertType.TIRE_PRESSURE_LOW);
        String[] names = {"vorne links", "vorne rechts", "hinten links", "hinten rechts"};
        List<String> low = new ArrayList<>();
        for (int i = 0; i < pressures.size() && i < names.length; i++) {
            Double value = pressures.get(i);
            if (value != null && value < limit) {
                low.add(names[i] + " " + format(value) + " bar");
            }
        }
        condition(s, memory, TeslaAlertType.TIRE_PRESSURE_LOW, !low.isEmpty(),
                () -> "Reifendruck niedrig: " + String.join(", ", low) + ".", alerts);
    }

    /** Fires once when {@code value} becomes true; {@code null} keeps the current state. */
    private static void condition(TeslaAlertSettings s, TeslaAlertMemory memory, TeslaAlertType type, Boolean value,
                                  java.util.function.Supplier<String> message, List<TeslaAlert> alerts) {
        if (!s.enabled(type)) {
            memory.getActive().remove(type);
            return;
        }
        if (value == null) {
            return;
        }
        if (!value) {
            memory.getActive().remove(type);
        } else if (memory.getActive().add(type)) {
            alerts.add(new TeslaAlert(type, message.get()));
        }
    }

    static boolean isCharging(String state) {
        return "Charging".equalsIgnoreCase(state) || "Starting".equalsIgnoreCase(state);
    }

    static LocalTime parseTime(String value, String fallback) {
        try {
            return LocalTime.parse(value == null ? fallback : value);
        } catch (RuntimeException ex) {
            return LocalTime.parse(fallback);
        }
    }

    private static String maintenanceName(TeslaAlertType type) {
        return switch (type) {
            case TIRE_ROTATION -> "Reifen vorne/hinten tauschen";
            case BRAKE_FLUID -> "Bremsflüssigkeit prüfen";
            case CALIPER_CLEANING -> "Bremssättel reinigen";
            case CABIN_FILTER -> "Innenraumfilter tauschen";
            case AC_DESICCANT -> "Trockenmittelbeutel der Klimaanlage tauschen";
            default -> type.getLabel();
        };
    }

    private static String format(Double value) {
        return value == null ? "?" : String.format(Locale.GERMANY, "%.1f", value);
    }
}
