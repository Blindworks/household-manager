package com.household.manager.repository;

import com.household.manager.model.entity.TeslaDrive;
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
public interface TeslaDriveRepository extends JpaRepository<TeslaDrive, Long> {

    List<TeslaDrive> findByVinAndStartedAtGreaterThanEqualOrderByStartedAtDesc(String vin, LocalDateTime from);

    List<TeslaDrive> findByStartedAtGreaterThanEqualOrderByStartedAtDesc(LocalDateTime from);

    /** All drives, oldest first (real-world range). */
    List<TeslaDrive> findByVinOrderByStartedAtAsc(String vin);

    List<TeslaDrive> findAllByOrderByStartedAtAsc();

    /** Rows overlapping the window {@code from … to}, oldest first (activity timeline). */
    List<TeslaDrive> findByVinAndStartedAtLessThanAndEndedAtGreaterThanOrderByStartedAtAsc(String vin, LocalDateTime to,
                                                                                     LocalDateTime from);

    List<TeslaDrive> findByStartedAtLessThanAndEndedAtGreaterThanOrderByStartedAtAsc(LocalDateTime to, LocalDateTime from);

    /** Retention as bulk DML with its own transaction (derived deletes bring none). */
    @Transactional
    @Modifying
    @Query("delete from TeslaDrive d where d.startedAt < :cutoff")
    int deleteByStartedAtBefore(@Param("cutoff") LocalDateTime cutoff);

    /** Oldest recorded row of a car, for how far back the cost forecast has data. */
    Optional<TeslaDrive> findFirstByVinOrderByStartedAtAsc(String vin);

    Optional<TeslaDrive> findFirstByOrderByStartedAtAsc();
}
