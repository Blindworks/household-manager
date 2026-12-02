package com.household.manager.model.entity;

import com.household.manager.tesla.state.TeslaVehicleStateKind;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
 * One regular read of the Tesla: the state at that moment, the key values as columns and the
 * complete parsed read as JSON ({@code snapshot}). Values are {@code null} when the car did not
 * report them (asleep answers carry no values at all; rows from before 2026-12-02 only have the
 * first columns).
 */
@Entity
@Table(name = "tesla_state_point")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TeslaStatePoint {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "vin", nullable = false, length = 17)
    private String vin;

    /** Poll time in household time, whole seconds. */
    @Column(name = "recorded_at", nullable = false)
    private LocalDateTime recordedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "state", nullable = false, length = 16)
    private TeslaVehicleStateKind state;

    @Column(name = "battery_level")
    private Integer batteryLevel;

    @Column(name = "range_km")
    private Double rangeKm;

    @Column(name = "inside_temp")
    private Double insideTemp;

    @Column(name = "outside_temp")
    private Double outsideTemp;

    @Column(name = "odometer_km")
    private Double odometerKm;

    @Column(name = "charger_power_kw")
    private Double chargerPowerKw;

    @Column(name = "speed_kmh")
    private Double speedKmh;

    /** Tesla charging state as reported, e.g. {@code Charging}, {@code Complete}, {@code Disconnected}. */
    @Column(name = "charging_state", length = 32)
    private String chargingState;

    @Column(name = "charge_limit")
    private Integer chargeLimit;

    @Column(name = "plugged_in")
    private Boolean pluggedIn;

    @Column(name = "locked")
    private Boolean locked;

    @Column(name = "sentry_mode")
    private Boolean sentryMode;

    @Column(name = "climate_on")
    private Boolean climateOn;

    /** Gear D/R/N/P, {@code null} while parked on most firmware. */
    @Column(name = "shift_state", length = 8)
    private String shiftState;

    @Column(name = "latitude")
    private Double latitude;

    @Column(name = "longitude")
    private Double longitude;

    @Column(name = "heading")
    private Integer heading;

    /** Same "at home" rule as the entities; {@code null} when position or home is unknown. */
    @Column(name = "at_home")
    private Boolean atHome;

    @Column(name = "software_version", length = 32)
    private String softwareVersion;

    /** Measuring time reported by the car, household time; can be older than {@code recordedAt}. */
    @Column(name = "measured_at")
    private LocalDateTime measuredAt;

    /** Complete parsed read ({@code TeslaVehicleSnapshot}) as JSON without null fields. */
    @Column(name = "snapshot", columnDefinition = "LONGTEXT")
    private String snapshot;
}
