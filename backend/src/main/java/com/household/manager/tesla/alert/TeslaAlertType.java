package com.household.manager.tesla.alert;

import lombok.Getter;

import static com.household.manager.tesla.alert.TeslaAlertGroup.CHARGING;
import static com.household.manager.tesla.alert.TeslaAlertGroup.DRIVING;
import static com.household.manager.tesla.alert.TeslaAlertGroup.GENERAL;
import static com.household.manager.tesla.alert.TeslaAlertGroup.MAINTENANCE;

/**
 * Every built-in Tesla alert with the metadata the admin page needs. The only list of alerts:
 * a new one needs an entry here and a rule in {@link TeslaAlertEvaluator}.
 *
 * <p>{@code threshold*} describe the one numeric parameter (absent when {@code thresholdUnit}
 * is {@code null}), {@code optionLabel} the one switch, {@code defaultTime} the one time of day.
 * Maintenance items are due after {@code threshold} months, or km when {@code maintenanceByKm}.
 */
@Getter
public enum TeslaAlertType {

    SOFTWARE_UPDATE(GENERAL, "Software-Update verfügbar", null, null, null, null, null, null, false, null, false),
    SOFTWARE_INSTALLED(GENERAL, "Software-Update installiert", null, null, null, null, null, null, false, null, false),
    RAIN_WHILE_OPEN(GENERAL, "Regen bei offenem Fenster, Tür oder Kofferraum (nur zu Hause, Regenradar)",
            null, null, null, null, null, null, false, null, false),
    LEFT_UNLOCKED(GENERAL, "Nicht verriegelt", "min", 15.0, 0.0, 240.0, 1.0, "Außer zu Hause", true, null, false),
    CLIMATE_SAFETY(GENERAL, "Klima-Sicherheit: Innenraum über", "°C", 30.0, 10.0, 50.0, 1.0,
            "Nur im Hundemodus", false, null, false),

    DRIVE_START(DRIVING, "Fahrt beginnt", null, null, null, null, null, null, false, null, false),
    DRIVE_END(DRIVING, "Fahrt endet", null, null, null, null, null, null, false, null, false),
    SPEED_ABOVE(DRIVING, "Geschwindigkeit über", "km/h", 130.0, 30.0, 250.0, 5.0, null, false, null, false),
    ODOMETER_ABOVE(DRIVING, "Kilometerstand über", "km", 100000.0, 0.0, 2000000.0, 1000.0, null, false, null, false),
    ARRIVE_HOME(DRIVING, "Zuhause angekommen", null, null, null, null, null, null, false, null, false),
    LEAVE_HOME(DRIVING, "Zuhause verlassen", null, null, null, null, null, null, false, null, false),

    CHARGING_STARTED(CHARGING, "Laden gestartet", null, null, null, null, null, null, false, null, false),
    CHARGING_FINISHED(CHARGING, "Laden beendet (Ziel erreicht)", null, null, null, null, null, null, false, null, false),
    CHARGER_NO_POWER(CHARGING, "Ladesäule liefert keinen Strom", null, null, null, null, null, null, false, null, false),
    CHARGING_POWER_REDUCED(CHARGING, "Ladestrom reduziert (AC), weniger als Sollwert um", "%", 25.0, 5.0, 90.0, 5.0,
            null, false, null, false),
    BATTERY_BELOW(CHARGING, "Akku unter", "%", 20.0, 1.0, 99.0, 1.0, null, false, null, false),
    BATTERY_ABOVE(CHARGING, "Akku über", "%", 90.0, 1.0, 100.0, 1.0, null, false, null, false),
    NOT_PLUGGED_IN_HOME(CHARGING, "Zu Hause nicht eingesteckt, Akku unter", "%", 50.0, 1.0, 100.0, 1.0,
            null, false, "20:00", false),

    TIRE_PRESSURE_LOW(MAINTENANCE, "Reifendruck unter", "bar", 2.6, 1.0, 4.0, 0.1, null, false, null, false),
    TIRE_ROTATION(MAINTENANCE, "Reifen tauschen (vorne/hinten) alle", "km", 10000.0, 1000.0, 100000.0, 1000.0,
            null, false, null, true),
    BRAKE_FLUID(MAINTENANCE, "Bremsflüssigkeit prüfen alle", "Monate", 48.0, 1.0, 120.0, 1.0, null, false, null, true),
    CALIPER_CLEANING(MAINTENANCE, "Bremssättel reinigen alle", "Monate", 12.0, 1.0, 120.0, 1.0, null, false, null, true),
    CABIN_FILTER(MAINTENANCE, "Innenraumfilter tauschen alle", "Monate", 24.0, 1.0, 120.0, 1.0, null, false, null, true),
    AC_DESICCANT(MAINTENANCE, "Trockenmittelbeutel Klimaanlage alle", "Monate", 72.0, 1.0, 120.0, 1.0,
            null, false, null, true);

    private final TeslaAlertGroup group;
    private final String label;
    private final String thresholdUnit;
    private final Double defaultThreshold;
    private final Double thresholdMin;
    private final Double thresholdMax;
    private final Double thresholdStep;
    private final String optionLabel;
    private final boolean defaultOption;
    private final String defaultTime;
    private final boolean maintenance;

    TeslaAlertType(TeslaAlertGroup group, String label, String thresholdUnit, Double defaultThreshold,
                   Double thresholdMin, Double thresholdMax, Double thresholdStep, String optionLabel,
                   boolean defaultOption, String defaultTime, boolean maintenance) {
        this.group = group;
        this.label = label;
        this.thresholdUnit = thresholdUnit;
        this.defaultThreshold = defaultThreshold;
        this.thresholdMin = thresholdMin;
        this.thresholdMax = thresholdMax;
        this.thresholdStep = thresholdStep;
        this.optionLabel = optionLabel;
        this.defaultOption = defaultOption;
        this.defaultTime = defaultTime;
        this.maintenance = maintenance;
    }

    public boolean hasThreshold() {
        return thresholdUnit != null;
    }

    /** Maintenance item counted in km (otherwise in months). */
    public boolean maintenanceByKm() {
        return maintenance && "km".equals(thresholdUnit);
    }

    public TeslaAlertRule defaultRule() {
        return new TeslaAlertRule(false, defaultThreshold, optionLabel == null ? null : defaultOption,
                defaultTime, null, null);
    }
}
