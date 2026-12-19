package com.household.manager.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * One charging session of a Tesla, reconstructed from polled states. Start and end are poll
 * times. Values the car did not send are {@code null}, never 0.
 */
@Entity
@Table(name = "tesla_charge")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TeslaCharge {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "vin", nullable = false, length = 17)
    private String vin;

    @Column(name = "started_at", nullable = false)
    private LocalDateTime startedAt;

    @Column(name = "ended_at", nullable = false)
    private LocalDateTime endedAt;

    @Column(name = "latitude")
    private Double latitude;

    @Column(name = "longitude")
    private Double longitude;

    @Column(name = "at_home")
    private Boolean atHome;

    @Column(name = "odometer_km")
    private Double odometerKm;

    @Column(name = "start_battery")
    private Integer startBattery;

    @Column(name = "end_battery")
    private Integer endBattery;

    @Column(name = "start_range_km")
    private Double startRangeKm;

    @Column(name = "end_range_km")
    private Double endRangeKm;

    @Column(name = "charge_limit")
    private Integer chargeLimit;

    @Column(name = "energy_added_kwh")
    private Double energyAddedKwh;

    @Column(name = "range_added_km")
    private Double rangeAddedKm;

    @Column(name = "max_power_kw")
    private Double maxPowerKw;

    /** DC fast charger seen in the session; {@code null} when the car never reported it. */
    @Column(name = "fast_charger")
    private Boolean fastCharger;

    @Column(name = "outside_temp")
    private Double outsideTemp;

    /** Number of polls that saw the car charging. */
    @Column(name = "polls", nullable = false)
    private int polls;

    /** Charge curve as JSON array of {@code [epochSecond, battery, powerKw]}, shown in the charge details. */
    @Column(name = "curve", columnDefinition = "TEXT")
    private String curve;
}
