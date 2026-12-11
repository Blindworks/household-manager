package com.household.manager.tesla.fleet;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FleetApiClientAsleepTest {

    @Test
    void fleetTimeoutMeansAsleep() {
        assertThat(FleetApiClient.indicatesAsleep(408, "")).isTrue();
    }

    @Test
    void proxyErrorForSleepingCarMeansAsleep() {
        assertThat(FleetApiClient.indicatesAsleep(500,
                "vehicle unavailable: vehicle is offline or asleep")).isTrue();
    }

    @Test
    void otherServerErrorsAreNotAsleep() {
        assertThat(FleetApiClient.indicatesAsleep(500, "internal error")).isFalse();
        assertThat(FleetApiClient.indicatesAsleep(500, null)).isFalse();
    }
}
