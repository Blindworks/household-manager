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
 * One drive of a Tesla, reconstructed from polled states. Start and end are poll times: the real
 * drive lies inside that window. Values the car did not send are {@code null}, never 0.
 */
@Entity
@Table(name = "tesla_drive")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TeslaDrive {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "vin", nullable = false, length = 17)
    private String vin;

    @Column(name = "started_at", nullable = false)
    private LocalDateTime startedAt;

    @Column(name = "ended_at", nullable = false)
    private LocalDateTime endedAt;

    @Column(name = "start_latitude")
    private Double startLatitude;

    @Column(name = "start_longitude")
    private Double startLongitude;

    @Column(name = "end_latitude")
    private Double endLatitude;

    @Column(name = "end_longitude")
    private Double endLongitude;

    @Column(name = "start_at_home")
    private Boolean startAtHome;

    @Column(name = "end_at_home")
    private Boolean endAtHome;

    @Column(name = "start_odometer_km", nullable = false)
    private Double startOdometerKm;

    @Column(name = "end_odometer_km", nullable = false)
    private Double endOdometerKm;

    @Column(name = "distance_km", nullable = false)
    private Double distanceKm;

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

    @Column(name = "max_speed_kmh")
    private Double maxSpeedKmh;

    /** At least one poll saw the car driving; {@code false} = the whole drive lay between two polls. */
    @Column(name = "observed", nullable = false)
    private boolean observed;

    /** Route as JSON array of {@code [lat, lon]} pairs, start and end included. */
    @Column(name = "route", columnDefinition = "TEXT")
    private String route;
}
