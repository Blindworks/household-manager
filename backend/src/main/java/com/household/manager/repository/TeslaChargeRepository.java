package com.household.manager.repository;

import com.household.manager.model.entity.TeslaCharge;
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
public interface TeslaChargeRepository extends JpaRepository<TeslaCharge, Long> {

    List<TeslaCharge> findByVinAndStartedAtGreaterThanEqualOrderByStartedAtDesc(String vin, LocalDateTime from);

    List<TeslaCharge> findByStartedAtGreaterThanEqualOrderByStartedAtDesc(LocalDateTime from);

    /** The last session before the period, for "km since the last charge" of its oldest session. */
    Optional<TeslaCharge> findFirstByVinAndStartedAtBeforeOrderByStartedAtDesc(String vin, LocalDateTime before);

    /** Rows overlapping the window {@code from … to}, oldest first (activity timeline). */
    List<TeslaCharge> findByVinAndStartedAtLessThanAndEndedAtGreaterThanOrderByStartedAtAsc(String vin, LocalDateTime to,
                                                                                     LocalDateTime from);

    List<TeslaCharge> findByStartedAtLessThanAndEndedAtGreaterThanOrderByStartedAtAsc(LocalDateTime to, LocalDateTime from);

    /** All sessions of a car, oldest first (battery health over the whole history). */
    List<TeslaCharge> findByVinOrderByStartedAtAsc(String vin);

    List<TeslaCharge> findAllByOrderByStartedAtAsc();

    /** Retention as bulk DML with its own transaction (derived deletes bring none). */
    @Transactional
    @Modifying
    @Query("delete from TeslaCharge c where c.startedAt < :cutoff")
    int deleteByStartedAtBefore(@Param("cutoff") LocalDateTime cutoff);

    /** Oldest recorded row of a car, for how far back the cost forecast has data. */
    Optional<TeslaCharge> findFirstByVinOrderByStartedAtAsc(String vin);

    Optional<TeslaCharge> findFirstByOrderByStartedAtAsc();
}
