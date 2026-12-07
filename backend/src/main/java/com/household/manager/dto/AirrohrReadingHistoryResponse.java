package com.household.manager.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * DTO for persisted Airrohr reading responses.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AirrohrReadingHistoryResponse {

    private Long id;

    private LocalDateTime readingTime;

    private String softwareVersion;

    private Long ageSeconds;

    private BigDecimal sdsP1;

    private BigDecimal sdsP2;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
