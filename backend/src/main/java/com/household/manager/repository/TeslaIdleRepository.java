package com.household.manager.repository;

import com.household.manager.model.entity.TeslaIdle;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface TeslaIdleRepository extends JpaRepository<TeslaIdle, Long> {

    List<TeslaIdle> findByVinAndStartedAtGreaterThanEqualOrderByStartedAtDesc(String vin, LocalDateTime from);

    List<TeslaIdle> findByStartedAtGreaterThanEqualOrderByStartedAtDesc(LocalDateTime from);

    /** Rows overlapping the window {@code from … to}, oldest first (activity timeline). */
    List<TeslaIdle> findByVinAndStartedAtLessThanAndEndedAtGreaterThanOrderByStartedAtAsc(String vin, LocalDateTime to,
                                                                                     LocalDateTime from);

    List<TeslaIdle> findByStartedAtLessThanAndEndedAtGreaterThanOrderByStartedAtAsc(LocalDateTime to, LocalDateTime from);

    /** Retention as bulk DML with its own transaction (derived deletes bring none). */
    @Transactional
    @Modifying
    @Query("delete from TeslaIdle i where i.startedAt < :cutoff")
    int deleteByStartedAtBefore(@Param("cutoff") LocalDateTime cutoff);
}
