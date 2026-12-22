package com.household.manager.repository;

import com.household.manager.model.entity.DoorKey;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface DoorKeyRepository extends JpaRepository<DoorKey, Long> {

    Optional<DoorKey> findByKeyHash(String keyHash);

    boolean existsByName(String name);

    List<DoorKey> findAllByOrderByName();

    /** Targeted update: a save() would bring back a key deleted in the meantime. */
    @Transactional
    @Modifying
    @Query("UPDATE DoorKey k SET k.lastUsedAt = :usedAt WHERE k.id = :id")
    int markUsed(Long id, LocalDateTime usedAt);
}
