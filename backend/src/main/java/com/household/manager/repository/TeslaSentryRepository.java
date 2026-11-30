package com.household.manager.repository;

import com.household.manager.model.entity.TeslaSentry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface TeslaSentryRepository extends JpaRepository<TeslaSentry, Long> {

    List<TeslaSentry> findByVinAndStartedAtGreaterThanEqualOrderByStartedAtDesc(String vin, LocalDateTime from);

    List<TeslaSentry> findByStartedAtGreaterThanEqualOrderByStartedAtDesc(LocalDateTime from);

    /** Retention as bulk DML with its own transaction (derived deletes bring none). */
    @Transactional
    @Modifying
    @Query("delete from TeslaSentry s where s.startedAt < :cutoff")
    int deleteByStartedAtBefore(@Param("cutoff") LocalDateTime cutoff);
}
