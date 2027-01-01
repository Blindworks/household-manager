package com.household.manager.thermostat;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.household.manager.model.entity.Thermostat;
import com.household.manager.tapo.hub.ThermostatMode;
import com.household.manager.tapo.hub.ThermostatReading;

import java.time.LocalDateTime;

/**
 * API-Darstellung eines Thermostats. {@code null} bei Temperaturen und {@code lastUpdated}
 * heisst "unbekannt" und wird bewusst mitgeliefert (Vertrag mit dem Frontend). {@code roomSensorId}
 * ist der zugeordnete Raumfuehler; seinen Wert holt das Frontend aus {@code /v1/temperatures/current}.
 * {@code roomTarget} ist die Raum-Solltemperatur der Raumregelung ({@code null} = keine Regelung).
 * {@code groupName} bundles thermostats into one tile ({@code null} = no group).
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record ThermostatDto(
        Long id,
        String name,
        boolean online,
        Double currentTemp,
        Double targetTemp,
        ThermostatMode mode,
        boolean heating,
        boolean batteryLow,
        LocalDateTime lastUpdated,
        String roomSensorId,
        Double roomTarget,
        String groupName) {

    /** Ohne Cache-Eintrag (noch nie gelesen): offline, keine Werte, nie ein geratener Zustand. */
    static ThermostatDto from(Thermostat thermostat, ThermostatStateCache.Entry entry) {
        if (entry == null) {
            return new ThermostatDto(thermostat.getId(), thermostat.getName(), false, null, null,
                    ThermostatMode.MANUAL, false, false, null, thermostat.getRoomSensorId(),
                    thermostat.getRoomTarget(), thermostat.getGroupName());
        }
        ThermostatReading reading = entry.reading();
        return new ThermostatDto(thermostat.getId(), thermostat.getName(), reading.online(),
                reading.currentTemp(), reading.targetTemp(), reading.mode(), reading.heating(),
                reading.batteryLow(), entry.lastUpdated(), thermostat.getRoomSensorId(),
                thermostat.getRoomTarget(), thermostat.getGroupName());
    }

    /**
     * The target a person chose: the room target while the room regulation is in effect, otherwise
     * the target at the radiator. Counterpart of {@code userTarget} in the frontend.
     */
    public Double userTarget() {
        boolean regulated = roomSensorId != null && roomTarget != null && mode == ThermostatMode.MANUAL
                && targetTemp != null && targetTemp > ThermostatService.OFF_TARGET_TEMP;
        return regulated ? roomTarget : targetTemp;
    }
}
