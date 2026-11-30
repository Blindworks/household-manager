package com.household.manager.repository;

import com.household.manager.model.entity.TeslaCommandLogEntry;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface TeslaCommandLogRepository extends JpaRepository<TeslaCommandLogEntry, Long> {

    List<TeslaCommandLogEntry> findByExecutedAtGreaterThanEqualOrderByExecutedAtDescIdDesc(
            LocalDateTime from, Pageable page);

    List<TeslaCommandLogEntry> findBySuccessFalseAndExecutedAtGreaterThanEqualOrderByExecutedAtDescIdDesc(
            LocalDateTime from, Pageable page);

    long countByExecutedAtGreaterThanEqual(LocalDateTime from);

    long countBySuccessFalseAndExecutedAtGreaterThanEqual(LocalDateTime from);

    /** Retention as bulk DML with its own transaction (derived deletes bring none). */
    @Transactional
    @Modifying
    @Query("delete from TeslaCommandLogEntry e where e.executedAt < :cutoff")
    int deleteByExecutedAtBefore(@Param("cutoff") LocalDateTime cutoff);
}
