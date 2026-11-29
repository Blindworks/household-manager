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

/** One history point of the tire pressures of a Tesla (bar, two decimals). */
@Entity
@Table(name = "tesla_tire_pressure_reading")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TeslaTirePressureReading {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "vin", nullable = false, length = 17)
    private String vin;

    /** Time of the car's TPMS reading, the poll time when the car did not send one. */
    @Column(name = "recorded_at", nullable = false)
    private LocalDateTime recordedAt;

    @Column(name = "front_left")
    private Double frontLeft;

    @Column(name = "front_right")
    private Double frontRight;

    @Column(name = "rear_left")
    private Double rearLeft;

    @Column(name = "rear_right")
    private Double rearRight;
}
