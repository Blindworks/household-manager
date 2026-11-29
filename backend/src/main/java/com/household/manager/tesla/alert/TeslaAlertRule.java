package com.household.manager.tesla.alert;

import java.time.LocalDate;

/**
 * Settings of one alert. Fields a type does not use are {@code null}.
 *
 * @param lastDoneDate maintenance only: when it was last done
 * @param lastDoneKm   maintenance by km only: odometer when it was last done
 */
public record TeslaAlertRule(boolean enabled, Double threshold, Boolean option, String time,
                             LocalDate lastDoneDate, Double lastDoneKm) {
}
