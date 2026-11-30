package com.household.manager.tesla.alert;

import lombok.Builder;

import java.util.List;

/**
 * Everything the alerts look at, taken from one successful read of the car. Unknown values
 * are {@code null}; a rule with an unknown input neither fires nor clears.
 *
 * @param openings   names of open doors, windows and trunks ({@code null} = unknown, empty = all closed)
 * @param tirePressureBar front left, front right, rear left, rear right ({@code null} entries = unknown)
 * @param softwareVersion installed software version (e.g. {@code 2026.38.4})
 * @param chargerActualCurrent current actually flowing while charging, in A
 * @param chargeCurrentTarget  current the car should draw: requested amps, capped by what the charger allows
 */
@Builder
public record TeslaAlertInputs(
        String vin,
        String name,
        Boolean atHome,
        Boolean raining,
        Boolean locked,
        String shiftState,
        Double speedKmh,
        Double odometerKm,
        Integer batteryLevel,
        String chargingState,
        Boolean pluggedIn,
        Double insideTemp,
        Boolean climateOn,
        String climateKeeperMode,
        List<String> openings,
        String softwareUpdateStatus,
        String softwareUpdateVersion,
        String softwareVersion,
        Integer chargeLimit,
        Integer chargerActualCurrent,
        Integer chargeCurrentTarget,
        Boolean fastChargerPresent,
        List<Double> tirePressureBar
) {

    /** Gear D, R or N; {@code null} gear (parked, sleeping) and P are not driving. */
    public boolean driving() {
        return shiftState != null && List.of("D", "R", "N").contains(shiftState.toUpperCase(java.util.Locale.ROOT));
    }

    public Boolean charging() {
        if (chargingState == null) {
            return null;
        }
        return "Charging".equalsIgnoreCase(chargingState) || "Starting".equalsIgnoreCase(chargingState);
    }
}
