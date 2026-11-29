package com.household.manager.tesla;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Befehle, die die Dashboard-Kachel anbietet. {@link #path} ist der Tessie-Pfad
 * unter {@code /{vin}/command/}; weitere Befehle gibt es bewusst nicht.
 *
 * <p>Commands with a value (charge limit, amps, schedule time) carry its allowed range;
 * {@link #validate} is the only check of that value.
 *
 * <p> * {@link #TOGGLE_TRUNK} opens or closes the rear trunk (closing needs a power liftgate);
 * the frunk can only be opened remotely.
 */
@Getter
@RequiredArgsConstructor
public enum TeslaCommand {
    LOCK("lock", "verriegeln"),
    UNLOCK("unlock", "entriegeln"),
    OPEN_CHARGE_PORT("open_charge_port", "Ladeklappe öffnen"),
    CLOSE_CHARGE_PORT("close_charge_port", "Ladeklappe schließen"),
    START_CLIMATE("start_climate", "Klima an"),
    STOP_CLIMATE("stop_climate", "Klima aus"),
    START_DEFROST("start_max_defrost", "Enteisen an"),
    STOP_DEFROST("stop_max_defrost", "Enteisen aus"),
    START_CHARGING("start_charging", "Laden starten"),
    STOP_CHARGING("stop_charging", "Laden stoppen"),
    /** Value: charge limit in % (50–100, narrowed by the car's own bounds). */
    SET_CHARGE_LIMIT("set_charge_limit", "Ladelimit setzen", 50, 100),
    /** Value: charging current in A (1–48, narrowed by the car's maximum at this charger). */
    SET_CHARGING_AMPS("set_charging_amps", "Ladestrom setzen", 1, 48),
    /** Value: start of scheduled charging, minutes after midnight. */
    SET_SCHEDULED_CHARGING("set_scheduled_charging", "Geplantes Laden setzen", 0, 1439),
    CANCEL_SCHEDULED_CHARGING("set_scheduled_charging", "Geplantes Laden aus"),
    ENABLE_SENTRY("enable_sentry", "Wächtermodus an"),
    DISABLE_SENTRY("disable_sentry", "Wächtermodus aus"),
    OPEN_FRUNK("activate_front_trunk", "Frunk öffnen"),
    TOGGLE_TRUNK("activate_rear_trunk", "Kofferraum öffnen/schließen"),
    VENT_WINDOWS("vent_windows", "Fenster lüften"),
    CLOSE_WINDOWS("close_windows", "Fenster schließen");

    private final String path;
    private final String label;
    private final Integer minValue;
    private final Integer maxValue;

    TeslaCommand(String path, String label) {
        this(path, label, null, null);
    }

    public boolean takesValue() {
        return minValue != null;
    }

    /**
     * Checks the value of the command against its range and, if known, the car's bounds.
     *
     * @throws IllegalArgumentException when a value is missing, not allowed or out of range
     */
    public void validate(Integer value, TeslaChargeDetails charge) {
        if (!takesValue()) {
            if (value != null) {
                throw new IllegalArgumentException("„" + label + "“ hat keinen Wert.");
            }
            return;
        }
        if (value == null) {
            throw new IllegalArgumentException("„" + label + "“ braucht einen Wert.");
        }
        int min = minValue;
        int max = maxValue;
        if (charge != null && this == SET_CHARGE_LIMIT) {
            min = Math.max(min, orDefault(charge.chargeLimitMin(), min));
            max = Math.min(max, orDefault(charge.chargeLimitMax(), max));
        }
        if (charge != null && this == SET_CHARGING_AMPS && charge.chargeCurrentRequestMax() != null
                && charge.chargeCurrentRequestMax() > 0) {
            max = Math.min(max, charge.chargeCurrentRequestMax());
        }
        if (value < min || value > max) {
            throw new IllegalArgumentException("„" + label + "“: erlaubt ist " + min + " bis " + max + ".");
        }
    }

    private static int orDefault(Integer value, int fallback) {
        return value == null ? fallback : value;
    }
}
