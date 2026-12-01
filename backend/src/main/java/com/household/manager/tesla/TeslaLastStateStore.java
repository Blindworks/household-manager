package com.household.manager.tesla;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.household.manager.service.ApplicationSettingsService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

/**
 * Keeps the last successful vehicle read in {@code application_settings} (category
 * {@value #CATEGORY}), so a restart while the car sleeps still shows the last known state and
 * the action buttons instead of an empty tile. Never throws.
 */
@Component
@Slf4j
public class TeslaLastStateStore {

    static final String CATEGORY = "TESLA_LAST_STATE";
    static final String KEY = "snapshot";

    /** What is stored: the snapshot, when it was read and whether the car was at home. */
    public record StoredState(TeslaVehicleSnapshot vehicle, Instant polledAt, Boolean atHome) {
    }

    private final ApplicationSettingsService applicationSettings;
    private final ObjectMapper mapper;

    public TeslaLastStateStore(ApplicationSettingsService applicationSettings, ObjectMapper objectMapper) {
        this.applicationSettings = applicationSettings;
        this.mapper = objectMapper.copy().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    }

    public void save(TeslaVehicleSnapshot vehicle, Instant polledAt, Boolean atHome) {
        try {
            applicationSettings.saveSetting(CATEGORY, KEY,
                    mapper.writeValueAsString(new StoredState(vehicle, polledAt, atHome)));
        } catch (Exception ex) {
            log.warn("Letzter Tesla-Stand nicht gespeichert: {}", ex.getMessage());
        }
    }

    public Optional<StoredState> load() {
        try {
            Map<String, String> stored = applicationSettings.getSettingsByCategory(CATEGORY);
            String json = stored.get(KEY);
            if (json == null || json.isBlank()) {
                return Optional.empty();
            }
            StoredState state = mapper.readValue(json, StoredState.class);
            return state.vehicle() == null || state.vehicle().vin() == null ? Optional.empty() : Optional.of(state);
        } catch (Exception ex) {
            log.warn("Letzter Tesla-Stand nicht lesbar: {}", ex.getMessage());
            return Optional.empty();
        }
    }
}
