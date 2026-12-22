package com.household.manager.repository;

import com.household.manager.model.entity.VisionRecognitionImage;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VisionRecognitionImageRepository extends JpaRepository<VisionRecognitionImage, Long> {
}
