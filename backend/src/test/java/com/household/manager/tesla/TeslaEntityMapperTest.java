package com.household.manager.tesla;

import com.household.manager.entitystate.EntityStateUpdate;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TeslaEntityMapperTest {

    private final TeslaEntityMapper mapper = new TeslaEntityMapper();

    @Test
    void reportsSentryModeAsBinarySensor() {
        TeslaVehicleSnapshot vehicle = TeslaVehicleSnapshot.builder().vin("VIN1").sentryMode(true).build();

        List<EntityStateUpdate> updates = mapper.map(vehicle, null);

        assertThat(updates).singleElement().satisfies(update -> {
            assertThat(update.entityId()).isEqualTo("binary_sensor.tesla_vin1_sentry");
            assertThat(update.state()).isEqualTo("on");
            assertThat(update.attributes()).containsEntry("sentryMode", true);
        });
    }

    @Test
    void unknownSentryModeIsNotReported() {
        TeslaVehicleSnapshot vehicle = TeslaVehicleSnapshot.builder().vin("VIN1").build();

        assertThat(mapper.map(vehicle, null)).isEmpty();
    }
}
