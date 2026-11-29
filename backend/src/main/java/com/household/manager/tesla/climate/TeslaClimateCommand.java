package com.household.manager.tesla.climate;

import jakarta.validation.constraints.NotNull;

import java.util.Locale;

/**
 * One climate setting to change ({@code POST /v1/tesla/vehicle/climate}). Which fields matter
 * depends on {@link #action}; {@link #validate()} is the only check of ranges and combinations.
 *
 * @param seat          seat for {@code SEAT_HEATER} / {@code SEAT_COOLER}
 * @param level         0 (off) to 3 for seat heater / cooler
 * @param driverTemp    target temperature in °C for {@code SET_TEMPERATURE}
 * @param passengerTemp passenger target in °C; missing = same as the driver
 * @param on            switch for {@code STEERING_WHEEL_HEATER} / {@code BIOWEAPON_MODE}
 * @param mode          value of {@link TeslaClimateMode} for keeper, overheat protection and COP temperature
 */
public record TeslaClimateCommand(
        @NotNull TeslaClimateAction action,
        TeslaSeat seat,
        Integer level,
        Double driverTemp,
        Double passengerTemp,
        Boolean on,
        String mode
) {

    /** Range Tesla accepts for the cabin target temperature. */
    public static final double MIN_TEMP = 15.0;
    public static final double MAX_TEMP = 28.0;
    public static final int MAX_LEVEL = 3;

    /**
     * Checks the fields needed by the action and returns a normalised copy
     * (temperatures on 0.5 steps, passenger defaulting to the driver, mode upper case).
     *
     * @throws IllegalArgumentException when a field is missing or out of range (400)
     */
    public TeslaClimateCommand validate() {
        if (action == null) {
            throw new IllegalArgumentException("Klima-Aktion fehlt.");
        }
        return switch (action) {
            case SET_TEMPERATURE -> {
                double driver = temperature(driverTemp, "Fahrertemperatur");
                double passenger = passengerTemp == null ? driver : temperature(passengerTemp, "Beifahrertemperatur");
                yield new TeslaClimateCommand(action, null, null, driver, passenger, null, null);
            }
            case SEAT_HEATER -> {
                requireSeat(false);
                yield new TeslaClimateCommand(action, seat, validLevel(), null, null, null, null);
            }
            case SEAT_COOLER -> {
                requireSeat(true);
                yield new TeslaClimateCommand(action, seat, validLevel(), null, null, null, null);
            }
            case STEERING_WHEEL_HEATER, BIOWEAPON_MODE -> {
                if (on == null) {
                    throw new IllegalArgumentException("An oder aus fehlt.");
                }
                yield new TeslaClimateCommand(action, null, null, null, null, on, null);
            }
            case CLIMATE_KEEPER -> withMode(TeslaClimateMode.Keeper.class);
            case CABIN_OVERHEAT_PROTECTION -> withMode(TeslaClimateMode.OverheatProtection.class);
            case COP_TEMPERATURE -> withMode(TeslaClimateMode.CopTemperature.class);
        };
    }

    /** Short text for the audit log, e.g. {@code seat_heater FRONT_LEFT=2}. */
    public String auditDetail() {
        String name = action.name().toLowerCase(Locale.ROOT);
        return switch (action) {
            case SET_TEMPERATURE -> name + " " + driverTemp + "/" + passengerTemp;
            case SEAT_HEATER, SEAT_COOLER -> name + " " + seat + "=" + level;
            case STEERING_WHEEL_HEATER, BIOWEAPON_MODE -> name + " " + (Boolean.TRUE.equals(on) ? "on" : "off");
            case CLIMATE_KEEPER, CABIN_OVERHEAT_PROTECTION, COP_TEMPERATURE -> name + " " + mode;
        };
    }

    private static double temperature(Double value, String name) {
        if (value == null || !Double.isFinite(value)) {
            throw new IllegalArgumentException(name + " fehlt.");
        }
        double rounded = Math.round(value * 2.0) / 2.0;
        if (rounded < MIN_TEMP || rounded > MAX_TEMP) {
            throw new IllegalArgumentException(name + " muss zwischen 15 und 28 °C liegen.");
        }
        return rounded;
    }

    private void requireSeat(boolean frontOnly) {
        if (seat == null) {
            throw new IllegalArgumentException("Sitz fehlt.");
        }
        if (frontOnly && !seat.isFront()) {
            throw new IllegalArgumentException("Sitzbelüftung gibt es nur vorne.");
        }
    }

    private int validLevel() {
        if (level == null || level < 0 || level > MAX_LEVEL) {
            throw new IllegalArgumentException("Stufe muss zwischen 0 und 3 liegen.");
        }
        return level;
    }

    private <E extends Enum<E>> TeslaClimateCommand withMode(Class<E> type) {
        if (mode == null || mode.isBlank()) {
            throw new IllegalArgumentException("Modus fehlt.");
        }
        try {
            E value = Enum.valueOf(type, mode.trim().toUpperCase(Locale.ROOT));
            return new TeslaClimateCommand(action, null, null, null, null, null, value.name());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unbekannter Modus: " + mode);
        }
    }
}
