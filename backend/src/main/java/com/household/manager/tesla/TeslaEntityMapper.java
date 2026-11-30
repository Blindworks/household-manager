package com.household.manager.tesla;

import com.household.manager.entitystate.EntityDomain;
import com.household.manager.entitystate.EntityIds;
import com.household.manager.entitystate.EntitySource;
import com.household.manager.entitystate.EntityStateUpdate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Bildet ein Fahrzeug auf Entitäten ab (Id hängt an der VIN, Umbenennen in der
 * Tesla-App ist für Flows gefahrlos):
 * {@code sensor.tesla_<vin>_battery} (%), {@code sensor.tesla_<vin>_range} (km),
 * {@code sensor.tesla_<vin>_charging} (Ladezustand klein geschrieben, z. B. {@code charging},
 * {@code complete}, {@code disconnected}), {@code lock.tesla_<vin>} ({@code locked}/{@code unlocked}) und
 * {@code binary_sensor.tesla_<vin>_sentry} (sentry mode, {@code on}/{@code off}).
 *
 * <p>For flows (triggers and conditions) additionally:
 * {@code sensor.tesla_<vin>_charging_power} (kW), {@code sensor.tesla_<vin>_charge_limit} (%),
 * {@code binary_sensor.tesla_<vin>_plugged_in}, {@code binary_sensor.tesla_<vin>_home} ("at home" rule of
 * {@code TeslaVehicleService}, with position attributes), {@code binary_sensor.tesla_<vin>_driving}
 * (gear D/R/N), {@code binary_sensor.tesla_<vin>_climate},
 * {@code sensor.tesla_<vin>_inside_temperature}/{@code _outside_temperature} (°C) and
 * {@code sensor.tesla_<vin>_place} (name of the saved place the car is at, {@code away} outside all places).
 * All come from the regular poll, none costs an extra Tesla request.
 *
 * <p>Bewusst kein {@code deviceClass} (siehe Blink). Ohne bekannten Wert wird die Entität nicht gemeldet.
 */
@Component
public class TeslaEntityMapper {

    /** State of {@code sensor.tesla_<vin>_place} while the car is at none of the saved places. */
    public static final String AWAY = "away";

    public List<EntityStateUpdate> map(TeslaVehicleSnapshot vehicle, Boolean atHome) {
        return map(vehicle, atHome, null);
    }

    /**
     * @param place state of the place entity: the place name, {@link #AWAY} outside all saved places,
     *              {@code null} = not reported (position unknown)
     */
    public List<EntityStateUpdate> map(TeslaVehicleSnapshot vehicle, Boolean atHome, String place) {
        String ref = vehicle.vin();
        String name = vehicle.displayName() != null ? vehicle.displayName() : "Tesla";
        Map<String, Object> attributes = attributes(vehicle, atHome);
        if (place != null && !AWAY.equals(place)) {
            attributes.put("place", place);
        }
        List<EntityStateUpdate> updates = new ArrayList<>();

        if (vehicle.batteryLevel() != null) {
            updates.add(update(EntityDomain.SENSOR, ref, "battery", name + " Akku",
                    String.valueOf(vehicle.batteryLevel()), withUnit(attributes, "%")));
        }
        if (vehicle.rangeKm() != null) {
            updates.add(update(EntityDomain.SENSOR, ref, "range", name + " Reichweite",
                    String.valueOf(Math.round(vehicle.rangeKm())), withUnit(attributes, "km")));
        }
        if (vehicle.chargingState() != null) {
            updates.add(update(EntityDomain.SENSOR, ref, "charging", name + " Laden",
                    vehicle.chargingState().toLowerCase(Locale.ROOT), attributes));
        }
        if (vehicle.locked() != null) {
            updates.add(update(EntityDomain.LOCK, ref, null, name,
                    vehicle.locked() ? "locked" : "unlocked", attributes));
        }
        if (vehicle.sentryMode() != null) {
            updates.add(update(EntityDomain.BINARY_SENSOR, ref, "sentry", name + " Wächtermodus",
                    vehicle.sentryMode() ? "on" : "off", attributes));
        }
        addFlowEntities(updates, vehicle, atHome, ref, name, attributes);
        if (place != null) {
            updates.add(update(EntityDomain.SENSOR, ref, "place", name + " Ort", place,
                    withPosition(attributes, vehicle)));
        }
        return updates;
    }

    private static void addFlowEntities(List<EntityStateUpdate> updates, TeslaVehicleSnapshot vehicle,
                                        Boolean atHome, String ref, String name, Map<String, Object> attributes) {
        if (vehicle.chargerPowerKw() != null) {
            updates.add(update(EntityDomain.SENSOR, ref, "charging_power", name + " Ladeleistung",
                    number(vehicle.chargerPowerKw()), withUnit(attributes, "kW")));
        }
        if (vehicle.chargeLimit() != null) {
            updates.add(update(EntityDomain.SENSOR, ref, "charge_limit", name + " Ladelimit",
                    String.valueOf(vehicle.chargeLimit()), withUnit(attributes, "%")));
        }
        if (vehicle.pluggedIn() != null) {
            updates.add(update(EntityDomain.BINARY_SENSOR, ref, "plugged_in", name + " Ladekabel",
                    onOff(vehicle.pluggedIn()), attributes));
        }
        if (atHome != null) {
            updates.add(update(EntityDomain.BINARY_SENSOR, ref, "home", name + " Zuhause",
                    onOff(atHome), withPosition(attributes, vehicle)));
        }
        // Tesla sends no gear while parked, so a known vehicle state with no gear counts as parked.
        if (vehicle.shiftState() != null || vehicle.vehicleState() != null) {
            updates.add(update(EntityDomain.BINARY_SENSOR, ref, "driving", name + " Fährt",
                    onOff(vehicle.isDriving()), withPosition(attributes, vehicle)));
        }
        if (vehicle.climateOn() != null) {
            updates.add(update(EntityDomain.BINARY_SENSOR, ref, "climate", name + " Klima",
                    onOff(vehicle.climateOn()), attributes));
        }
        if (vehicle.insideTemp() != null) {
            updates.add(update(EntityDomain.SENSOR, ref, "inside_temperature", name + " Innentemperatur",
                    number(vehicle.insideTemp()), withUnit(attributes, "°C")));
        }
        if (vehicle.outsideTemp() != null) {
            updates.add(update(EntityDomain.SENSOR, ref, "outside_temperature", name + " Außentemperatur",
                    number(vehicle.outsideTemp()), withUnit(attributes, "°C")));
        }
    }

    private static String onOff(boolean value) {
        return value ? "on" : "off";
    }

    /** One decimal, without a trailing ".0" ("7.4", "11"). */
    private static String number(double value) {
        return java.math.BigDecimal.valueOf(value).setScale(1, java.math.RoundingMode.HALF_UP)
                .stripTrailingZeros().toPlainString();
    }

    private static Map<String, Object> withPosition(Map<String, Object> attributes, TeslaVehicleSnapshot vehicle) {
        Map<String, Object> copy = new HashMap<>(attributes);
        putIfPresent(copy, "latitude", vehicle.latitude());
        putIfPresent(copy, "longitude", vehicle.longitude());
        putIfPresent(copy, "heading", vehicle.heading());
        putIfPresent(copy, "positionTime", vehicle.positionAt() == null ? null : vehicle.positionAt().toString());
        putIfPresent(copy, "shiftState", vehicle.shiftState());
        return copy;
    }

    public static String entityId(EntityDomain domain, String vin, String suffix) {
        return EntityIds.build(domain, EntitySource.TESLA, vin, suffix);
    }

    private static EntityStateUpdate update(EntityDomain domain, String ref, String suffix, String name,
                                            String state, Map<String, Object> attributes) {
        return EntityStateUpdate.builder()
                .entityId(entityId(domain, ref, suffix))
                .domain(domain)
                .source(EntitySource.TESLA)
                .sourceRef(ref)
                .friendlyName(name)
                .state(state)
                .attributes(attributes)
                .build();
    }

    private static Map<String, Object> attributes(TeslaVehicleSnapshot vehicle, Boolean atHome) {
        Map<String, Object> attributes = new HashMap<>();
        putIfPresent(attributes, "batteryLevel", vehicle.batteryLevel());
        putIfPresent(attributes, "rangeKm", vehicle.rangeKm());
        putIfPresent(attributes, "chargeLimit", vehicle.chargeLimit());
        putIfPresent(attributes, "pluggedIn", vehicle.pluggedIn());
        putIfPresent(attributes, "chargePortOpen", vehicle.chargePortOpen());
        putIfPresent(attributes, "climateOn", vehicle.climateOn());
        putIfPresent(attributes, "sentryMode", vehicle.sentryMode());
        putIfPresent(attributes, "insideTemp", vehicle.insideTemp());
        putIfPresent(attributes, "outsideTemp", vehicle.outsideTemp());
        putIfPresent(attributes, "chargerPowerKw", vehicle.chargerPowerKw());
        putIfPresent(attributes, "atHome", atHome);
        putIfPresent(attributes, "vehicleState", vehicle.vehicleState());
        TeslaOpenings openings = vehicle.openings();
        if (openings != null) {
            putIfPresent(attributes, "doorsOpen", openings.anyDoorOpen());
            putIfPresent(attributes, "windowsOpen", openings.anyWindowOpen());
            putIfPresent(attributes, "frunkOpen", openings.frunk());
            putIfPresent(attributes, "trunkOpen", openings.trunk());
        }
        return attributes;
    }

    private static Map<String, Object> withUnit(Map<String, Object> attributes, String unit) {
        Map<String, Object> copy = new HashMap<>(attributes);
        copy.put("unit", unit);
        return copy;
    }

    private static void putIfPresent(Map<String, Object> map, String key, Object value) {
        if (value != null) {
            map.put(key, value);
        }
    }
}
