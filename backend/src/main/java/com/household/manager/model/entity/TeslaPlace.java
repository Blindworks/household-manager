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

/**
 * A saved place of the Tesla (Admin → Tesla → Orte): a circle around a center. The car is "at" the place
 * while its last position lies inside the radius.
 */
@Entity
@Table(name = "tesla_place")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TeslaPlace {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", nullable = false, length = 60)
    private String name;

    @Column(name = "latitude", nullable = false)
    private double latitude;

    @Column(name = "longitude", nullable = false)
    private double longitude;

    @Column(name = "radius_meters", nullable = false)
    private int radiusMeters;

    /** Charging price at this place in €/kWh, {@code null} = the price of the session kind applies. */
    @Column(name = "price_per_kwh")
    private Double pricePerKwh;

    /** Power of the charger at this place in kW, maintained by hand; {@code null} = unknown. */
    @Column(name = "charger_power_kw")
    private Double chargerPowerKw;
}
