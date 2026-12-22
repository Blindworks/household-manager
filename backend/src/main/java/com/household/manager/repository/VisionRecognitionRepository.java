package com.household.manager.repository;

import com.household.manager.model.entity.VisionRecognition;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface VisionRecognitionRepository extends JpaRepository<VisionRecognition, Long> {
    List<VisionRecognition> findAllByOrderByRecognizedAtDesc(Pageable pageable);

    /** The door camera makes one clip at a time, so the recording time identifies it. */
    Optional<VisionRecognition> findFirstByRecognizedAt(LocalDateTime recognizedAt);
}
