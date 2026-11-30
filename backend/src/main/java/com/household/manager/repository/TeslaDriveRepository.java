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

@Repository
public interface TeslaDriveRepository extends JpaRepository<TeslaDrive, Long> {

    List<TeslaDrive> findByVinAndStartedAtGreaterThanEqualOrderByStartedAtDesc(String vin, LocalDateTime from);

    List<TeslaDrive> findByStartedAtGreaterThanEqualOrderByStartedAtDesc(LocalDateTime from);

    /** Retention as bulk DML with its own transaction (derived deletes bring none). */
    @Transactional
    @Modifying
    @Query("delete from TeslaDrive d where d.startedAt < :cutoff")
    int deleteByStartedAtBefore(@Param("cutoff") LocalDateTime cutoff);
}
