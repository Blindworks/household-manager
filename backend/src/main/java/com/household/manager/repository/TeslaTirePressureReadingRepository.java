package com.household.manager.repository;

import com.household.manager.model.entity.TeslaTirePressureReading;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface TeslaTirePressureReadingRepository extends JpaRepository<TeslaTirePressureReading, Long> {

    List<TeslaTirePressureReading> findByVinAndRecordedAtGreaterThanEqualOrderByRecordedAtAsc(
            String vin, LocalDateTime from);

    Optional<TeslaTirePressureReading> findTopByVinOrderByRecordedAtDesc(String vin);

    Optional<TeslaTirePressureReading> findTopByOrderByRecordedAtDesc();

    /** Retention as bulk DML with its own transaction (derived deletes bring none). */
    @Transactional
    @Modifying
    @Query("delete from TeslaTirePressureReading r where r.recordedAt < :cutoff")
    int deleteByRecordedAtBefore(@Param("cutoff") LocalDateTime cutoff);
}
