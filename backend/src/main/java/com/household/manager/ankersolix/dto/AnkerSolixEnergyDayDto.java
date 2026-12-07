package com.household.manager.ankersolix.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * Daily energy summary for an Anker Solix power system.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AnkerSolixEnergyDayDto {

    private LocalDate date;

    /** Total solar energy produced during the day in kWh. */
    private double pvEnergyKwh;

    /** Total energy charged into the battery during the day in kWh. */
    private double batteryChargeKwh;

    /** Total energy discharged from the battery during the day in kWh. */
    private double batteryDischargeKwh;
}
