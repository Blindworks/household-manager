package com.household.manager.zigbee.dto;

import com.household.manager.entitystate.EntityDomain;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** Eine Entitaet des Geraets aus dem Entity-State-Layer, mit lastUpdated (nicht nur lastChanged). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ZigbeeDeviceEntityResponse {
    private String entityId;
    private String displayName;
    private EntityDomain domain;
    private String state;

    private LocalDateTime lastChanged;

    private LocalDateTime lastUpdated;
}
