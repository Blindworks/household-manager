package com.household.manager.repository;

import com.household.manager.model.entity.TeslaStatePoint;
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
public interface TeslaStatePointRepository extends JpaRepository<TeslaStatePoint, Long> {

    List<TeslaStatePoint> findByVinAndRecordedAtGreaterThanEqualAndRecordedAtLessThanEqualOrderByRecordedAtAscIdAsc(
            String vin, LocalDateTime from, LocalDateTime to);

    List<TeslaStatePoint> findByRecordedAtGreaterThanEqualAndRecordedAtLessThanEqualOrderByRecordedAtAscIdAsc(
            LocalDateTime from, LocalDateTime to);

    /** Last point before the window: its state reaches into the window. */
    Optional<TeslaStatePoint> findTopByVinAndRecordedAtLessThanOrderByRecordedAtDescIdDesc(String vin,
                                                                                         LocalDateTime before);

    Optional<TeslaStatePoint> findTopByRecordedAtLessThanOrderByRecordedAtDescIdDesc(LocalDateTime before);

    /** Retention as bulk DML with its own transaction (derived deletes bring none). */
    @Transactional
    @Modifying
    @Query("delete from TeslaStatePoint p where p.recordedAt < :cutoff")
    int deleteByRecordedAtBefore(@Param("cutoff") LocalDateTime cutoff);
}
