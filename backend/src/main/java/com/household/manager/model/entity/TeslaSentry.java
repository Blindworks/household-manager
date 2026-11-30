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
 * One sentry mode period of a Tesla, reconstructed from polled states. Start and end are poll
 * times. Values the car did not send are {@code null}, never 0.
 */
@Entity
@Table(name = "tesla_sentry")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TeslaSentry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "vin", nullable = false, length = 17)
    private String vin;

    @Column(name = "started_at", nullable = false)
    private LocalDateTime startedAt;

    /** First observation without sentry mode; the real end lies between {@link #lastOnAt} and here. */
    @Column(name = "ended_at", nullable = false)
    private LocalDateTime endedAt;

    /** Last poll with sentry mode on; the battery use is measured up to here. */
    @Column(name = "last_on_at", nullable = false)
    private LocalDateTime lastOnAt;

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

    @Column(name = "outside_temp")
    private Double outsideTemp;

    /** Number of polls with sentry mode on. */
    @Column(name = "polls", nullable = false)
    private int polls;
}
