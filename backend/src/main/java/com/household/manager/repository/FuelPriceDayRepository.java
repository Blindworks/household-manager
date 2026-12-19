package com.household.manager.repository;

import com.household.manager.model.entity.FuelPriceDay;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface FuelPriceDayRepository extends JpaRepository<FuelPriceDay, LocalDate> {

    List<FuelPriceDay> findByPriceDateBetweenOrderByPriceDateAsc(LocalDate from, LocalDate to);

    Optional<FuelPriceDay> findTopByOrderByPriceDateDesc();
}
