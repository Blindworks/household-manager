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
 * One parking period ("idle") of a Tesla, reconstructed from polled states. Start and end are
 * poll times. Values the car did not send are {@code null}, never 0.
 */
@Entity
@Table(name = "tesla_idle")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TeslaIdle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "vin", nullable = false, length = 17)
    private String vin;

    @Column(name = "started_at", nullable = false)
    private LocalDateTime startedAt;

    @Column(name = "ended_at", nullable = false)
    private LocalDateTime endedAt;

    /** Time of the last awake parked poll; the loss is measured up to here. */
    @Column(name = "measured_until", nullable = false)
    private LocalDateTime measuredUntil;

    @Column(name = "latitude")
    private Double latitude;

    @Column(name = "longitude")
    private Double longitude;

    @Column(name = "at_home")
    private Boolean atHome;

    @Column(name = "start_battery")
    private Integer startBattery;

    @Column(name = "end_battery")
    private Integer endBattery;

    @Column(name = "start_range_km")
    private Double startRangeKm;

    @Column(name = "end_range_km")
    private Double endRangeKm;

    @Column(name = "asleep_minutes", nullable = false)
    private long asleepMinutes;

    @Column(name = "plugged_in", nullable = false)
    private boolean pluggedIn;

    @Column(name = "sentry_used", nullable = false)
    private boolean sentryUsed;

    @Column(name = "climate_used", nullable = false)
    private boolean climateUsed;

    @Column(name = "outside_temp")
    private Double outsideTemp;

    /** Number of awake parked polls. */
    @Column(name = "polls", nullable = false)
    private int polls;
}
