package com.household.manager.tesla.dto;

import com.household.manager.tesla.TeslaSource;

/**
 * @param apiToken {@code null} = unverändert, leer = entfernen
 * @param vin      leer = das erste Fahrzeug des Kontos
 * @param imageUrl leer = Fahrzeugbild aus Teslas Konfigurator
 * @param source   {@code TESSIE} oder {@code FLEET}; {@code null} = unverändert
 */
public record TeslaSettingsRequest(String apiToken, String vin, Integer pollIntervalMinutes, String imageUrl,
                                   TeslaSource source) {
}
