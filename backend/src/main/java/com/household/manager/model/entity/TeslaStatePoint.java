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
 * One regular read of the Tesla: the state at that moment and the key values. Values are
 * {@code null} when the car did not report them (asleep answers carry no values at all).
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
}
