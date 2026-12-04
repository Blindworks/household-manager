package com.household.manager.meterschedule;

import java.time.DayOfWeek;

/**
 * Weekly meter reading routine, maintained on the admin page.
 *
 * @param dayOfWeek             weekday of the routine reading
 * @param time                  time of day of the routine reading, {@code HH:mm}
 * @param autoElectricity       record the electricity reading from {@code electricityEntityId} by itself
 * @param electricityEntityId   energy sensor (kWh) of the electricity meter
 * @param remindGas             remind to enter the gas reading
 * @param remindWater           remind to enter the water reading
 */
public record MeterReadingScheduleSettings(
        DayOfWeek dayOfWeek,
        String time,
        boolean autoElectricity,
        String electricityEntityId,
        boolean remindGas,
        boolean remindWater
) {

    /** Tasmota reading head on the household's electricity meter. */
    public static final String DEFAULT_ELECTRICITY_ENTITY_ID = "sensor.tasmota_main_energy";

    public static MeterReadingScheduleSettings defaults() {
        return new MeterReadingScheduleSettings(DayOfWeek.FRIDAY, "09:00", true,
                DEFAULT_ELECTRICITY_ENTITY_ID, true, true);
    }
}
