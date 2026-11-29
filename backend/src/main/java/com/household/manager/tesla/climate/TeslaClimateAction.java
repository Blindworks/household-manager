package com.household.manager.tesla.climate;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Climate settings the Tesla view can change (each one is a single signed vehicle command). */
@Getter
@RequiredArgsConstructor
public enum TeslaClimateAction {
    SET_TEMPERATURE("Temperatur einstellen"),
    SEAT_HEATER("Sitzheizung"),
    SEAT_COOLER("Sitzbelüftung"),
    STEERING_WHEEL_HEATER("Lenkradheizung"),
    CLIMATE_KEEPER("Klima-Modus"),
    CABIN_OVERHEAT_PROTECTION("Überhitzungsschutz"),
    COP_TEMPERATURE("Temperatur Überhitzungsschutz"),
    BIOWEAPON_MODE("Bioweapon-Defense-Modus");

    private final String label;
}
