package com.household.manager.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * E10 price near home on one day (€/l): the average of the day's polls of the median over the open stations,
 * and the cheapest price seen that day.
 */
@Entity
@Table(name = "fuel_price_day")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FuelPriceDay {

    @Id
    @Column(name = "price_date", nullable = false)
    private LocalDate priceDate;

    @Column(name = "avg_price", nullable = false)
    private Double avgPrice;

    @Column(name = "min_price", nullable = false)
    private Double minPrice;

    @Column(name = "samples", nullable = false)
    private Integer samples;

    /** Open stations with an E10 price in the last poll of the day. */
    @Column(name = "stations", nullable = false)
    private Integer stations;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
