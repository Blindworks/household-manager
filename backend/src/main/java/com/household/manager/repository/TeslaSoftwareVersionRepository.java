package com.household.manager.repository;

import com.household.manager.model.entity.TeslaSoftwareVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TeslaSoftwareVersionRepository extends JpaRepository<TeslaSoftwareVersion, Long> {

    Optional<TeslaSoftwareVersion> findTopByVinOrderBySeenAtDescIdDesc(String vin);

    List<TeslaSoftwareVersion> findByVinOrderBySeenAtDescIdDesc(String vin);

    List<TeslaSoftwareVersion> findAllByOrderBySeenAtDescIdDesc();
}
