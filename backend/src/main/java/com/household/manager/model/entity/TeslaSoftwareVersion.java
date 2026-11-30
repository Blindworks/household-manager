package com.household.manager.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * One software version of a Tesla, recorded when a poll first reported it. The real install time
 * lies between the previous poll and {@link #seenAt}.
 */
@Entity
@Table(name = "tesla_software_version")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TeslaSoftwareVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "vin", nullable = false, length = 17)
    private String vin;

    @Column(name = "version", nullable = false, length = 40)
    private String version;

    /** Version reported before this one, {@code null} for the first recorded version. */
    @Column(name = "previous_version", length = 40)
    private String previousVersion;

    @Column(name = "seen_at", nullable = false)
    private LocalDateTime seenAt;

    /**
     * {@code true} for the first version ever recorded for this car: it was already installed when
     * recording started, so {@link #seenAt} is not its install date.
     */
    @Column(name = "initial_version", nullable = false)
    private boolean initial;
}
