package com.household.manager.tesla;

import com.household.manager.entitystate.EntityStateUpdate;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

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

    @Test
    void reportsFlowEntitiesFromThePoll() {
        TeslaVehicleSnapshot vehicle = TeslaVehicleSnapshot.builder().vin("VIN1").vehicleState("online")
                .chargerPowerKw(7.4).chargeLimit(80).pluggedIn(true).climateOn(false)
                .insideTemp(21.0).outsideTemp(4.55).latitude(50.1).longitude(8.7).build();

        Map<String, EntityStateUpdate> byId = mapper.map(vehicle, true).stream()
                .collect(Collectors.toMap(EntityStateUpdate::entityId, u -> u));

        assertThat(byId.get("sensor.tesla_vin1_charging_power").state()).isEqualTo("7.4");
        assertThat(byId.get("sensor.tesla_vin1_charging_power").attributes()).containsEntry("unit", "kW");
        assertThat(byId.get("sensor.tesla_vin1_charge_limit").state()).isEqualTo("80");
        assertThat(byId.get("binary_sensor.tesla_vin1_plugged_in").state()).isEqualTo("on");
        assertThat(byId.get("binary_sensor.tesla_vin1_home").state()).isEqualTo("on");
        assertThat(byId.get("binary_sensor.tesla_vin1_home").attributes()).containsEntry("latitude", 50.1);
        assertThat(byId.get("binary_sensor.tesla_vin1_driving").state()).isEqualTo("off");
        assertThat(byId.get("binary_sensor.tesla_vin1_climate").state()).isEqualTo("off");
        assertThat(byId.get("sensor.tesla_vin1_inside_temperature").state()).isEqualTo("21");
        assertThat(byId.get("sensor.tesla_vin1_outside_temperature").state()).isEqualTo("4.6");
    }

    @Test
    void drivingFollowsTheGear() {
        TeslaVehicleSnapshot vehicle = TeslaVehicleSnapshot.builder().vin("VIN1").shiftState("D").build();

        assertThat(mapper.map(vehicle, false)).filteredOn(u -> u.entityId().equals("binary_sensor.tesla_vin1_driving"))
                .singleElement().satisfies(u -> assertThat(u.state()).isEqualTo("on"));
        assertThat(mapper.map(vehicle, false)).filteredOn(u -> u.entityId().equals("binary_sensor.tesla_vin1_home"))
                .singleElement().satisfies(u -> assertThat(u.state()).isEqualTo("off"));
    }

    @Test
    void reportsSavedPlaceAsSensor() {
        TeslaVehicleSnapshot vehicle = TeslaVehicleSnapshot.builder().vin("VIN1").sentryMode(false)
                .latitude(50.1).longitude(8.7).build();

        Map<String, EntityStateUpdate> byId = mapper.map(vehicle, false, "Arbeit").stream()
                .collect(Collectors.toMap(EntityStateUpdate::entityId, u -> u));

        assertThat(byId.get("sensor.tesla_vin1_place").state()).isEqualTo("Arbeit");
        assertThat(byId.get("sensor.tesla_vin1_place").attributes()).containsEntry("latitude", 50.1);
        assertThat(byId.get("binary_sensor.tesla_vin1_sentry").attributes()).containsEntry("place", "Arbeit");
    }

    @Test
    void placeOutsideAllPlacesIsAwayAndUnknownIsNotReported() {
        TeslaVehicleSnapshot vehicle = TeslaVehicleSnapshot.builder().vin("VIN1").sentryMode(false).build();

        assertThat(mapper.map(vehicle, null, TeslaEntityMapper.AWAY))
                .filteredOn(u -> u.entityId().equals("sensor.tesla_vin1_place"))
                .singleElement().satisfies(u -> assertThat(u.state()).isEqualTo("away"));
        assertThat(mapper.map(vehicle, null, TeslaEntityMapper.AWAY))
                .filteredOn(u -> u.entityId().equals("binary_sensor.tesla_vin1_sentry"))
                .singleElement().satisfies(u -> assertThat(u.attributes()).doesNotContainKey("place"));
        assertThat(mapper.map(vehicle, null, null)).noneMatch(u -> u.entityId().equals("sensor.tesla_vin1_place"));
    }
}
