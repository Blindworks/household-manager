package com.household.manager.tesla.alert;

import lombok.Data;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * What the alerts remember between reads (stored as JSON so a restart neither repeats nor
 * misses an alert). Mutated by {@link TeslaAlertEvaluator} only.
 */
@Data
public class TeslaAlertMemory {

    /** Condition alerts that already fired and stay quiet until their condition clears. */
    private Set<TeslaAlertType> active = new HashSet<>();
    private Boolean lastDriving;
    private String lastChargingState;
    private Boolean lastAtHome;
    private Instant unlockedSince;
    private String notifiedUpdateVersion;
    /** Installed software at the last read; the first read only sets it (no alert). */
    private String lastSoftwareVersion;
    private LocalDate notPluggedNotifiedOn;
    /** Maintenance type → marker of the due date it was notified for. */
    private Map<TeslaAlertType, String> maintenanceNotified = new HashMap<>();
    private Double lastOdometerKm;
    private String lastName;
}
