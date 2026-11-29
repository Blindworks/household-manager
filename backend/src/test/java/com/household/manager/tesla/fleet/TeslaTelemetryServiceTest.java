package com.household.manager.tesla.fleet;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TeslaTelemetryServiceTest {

    @Test
    void jedesGestreamteFeldKenntDerMapper() {
        // fields the car streams but the mapper ignores would be billed for nothing
        assertThat(TeslaTelemetryService.FIELDS).containsOnlyKeys(
                "BatteryLevel", "RatedRange", "ChargeLimitSoc", "DetailedChargeState", "ACChargingPower",
                "DCChargingPower", "TimeToFullCharge", "ScheduledChargingPending", "ScheduledChargingStartTime",
                "ChargePortDoorOpen", "Locked", "HvacPower", "DefrostMode", "InsideTemp", "OutsideTemp",
                "Location", "Gear", "VehicleName");
        assertThat(TeslaTelemetryService.FIELDS.values()).allMatch(seconds -> seconds >= 5);
    }

    @Test
    void konfigurationLaeuftKuerzerAlsEinJahr() {
        assertThat(TeslaTelemetryService.CONFIG_VALIDITY.toDays()).isLessThan(365);
        assertThat(TeslaTelemetryService.RENEW_BEFORE).isLessThan(TeslaTelemetryService.CONFIG_VALIDITY);
    }
}
