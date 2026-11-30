package com.household.manager.repository;

import com.household.manager.model.entity.TeslaPlace;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TeslaPlaceRepository extends JpaRepository<TeslaPlace, Long> {

    List<TeslaPlace> findAllByOrderByNameAsc();
}
