package com.household.manager.model.entity;

import jakarta.persistence.*;
import lombok.*;

/** Full-size picture of a recognition. Own table, so the list never loads the large pictures. */
@Entity
@Table(name = "vision_recognition_image")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class VisionRecognitionImage {

    @Id
    @Column(name = "recognition_id")
    private Long recognitionId;

    @Lob
    @Column(name = "image", nullable = false, columnDefinition = "MEDIUMBLOB")
    private byte[] image;
}
