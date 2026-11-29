package com.household.manager.tesla;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Last raw vehicle state per VIN as the source delivered it (Tessie {@code /state} or Fleet API
 * {@code vehicle_data}, same shape). Lets features read fields that {@link TeslaVehicleSnapshot}
 * does not carry (e.g. the alerts) without widening the snapshot. In memory only.
 */
@Component
public class TeslaRawStateStore {

    private final Map<String, JsonNode> latest = new ConcurrentHashMap<>();

    public void record(String vin, JsonNode state) {
        if (vin != null && state != null) {
            latest.put(vin.toUpperCase(Locale.ROOT), state);
        }
    }

    /** Last raw state of the car, {@code null} if none since startup. */
    public JsonNode latest(String vin) {
        return vin == null ? null : latest.get(vin.toUpperCase(Locale.ROOT));
    }
}
