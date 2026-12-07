package com.household.manager.zigbee.dto;

import com.household.manager.zigbee.model.MeasurementType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ZigbeeMeasurementResponse {
    private MeasurementType measurementType;
    private BigDecimal value;
    private String unit;

    private LocalDateTime measuredAt;
}
