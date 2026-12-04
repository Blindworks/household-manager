package com.household.manager.meterschedule;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Current value of the electricity meter sensor.
 *
 * @param entityId   configured sensor
 * @param value      reading in kWh, {@code null} when unknown or not a number
 * @param updatedAt  last update of the sensor, {@code null} when it does not exist
 * @param usable     fresh and numeric, i.e. good enough to be recorded
 * @param problem    why it is not usable, {@code null} when it is
 */
public record ElectricityMeterValue(
        String entityId,
        BigDecimal value,
        LocalDateTime updatedAt,
        boolean usable,
        String problem
) {
}
