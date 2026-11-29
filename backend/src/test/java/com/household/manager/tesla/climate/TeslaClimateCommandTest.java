package com.household.manager.tesla.climate;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TeslaClimateCommandTest {

    private static TeslaClimateCommand of(TeslaClimateAction action, TeslaSeat seat, Integer level,
                                          Double driver, Double passenger, Boolean on, String mode) {
        return new TeslaClimateCommand(action, seat, level, driver, passenger, on, mode);
    }

    @Test
    void temperatureIsRoundedToHalfDegreesAndPassengerFollowsDriver() {
        TeslaClimateCommand result = of(TeslaClimateAction.SET_TEMPERATURE, null, null, 20.8, null, null, null)
                .validate();

        assertThat(result.driverTemp()).isEqualTo(21.0);
        assertThat(result.passengerTemp()).isEqualTo(21.0);
    }

    @Test
    void temperatureOutsideTeslaRangeIsRejected() {
        assertThatThrownBy(() -> of(TeslaClimateAction.SET_TEMPERATURE, null, null, 29.0, null, null, null).validate())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> of(TeslaClimateAction.SET_TEMPERATURE, null, null, Double.NaN, null, null, null)
                .validate()).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void seatHeaterNeedsSeatAndLevelZeroToThree() {
        assertThat(of(TeslaClimateAction.SEAT_HEATER, TeslaSeat.REAR_CENTER, 0, null, null, null, null)
                .validate().level()).isZero();
        assertThatThrownBy(() -> of(TeslaClimateAction.SEAT_HEATER, null, 2, null, null, null, null).validate())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> of(TeslaClimateAction.SEAT_HEATER, TeslaSeat.FRONT_LEFT, -1, null, null, null, null)
                .validate()).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void seatCoolerOnlyInFront() {
        assertThatThrownBy(() -> of(TeslaClimateAction.SEAT_COOLER, TeslaSeat.REAR_LEFT, 1, null, null, null, null)
                .validate()).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void modeIsCheckedPerAction() {
        assertThat(of(TeslaClimateAction.CLIMATE_KEEPER, null, null, null, null, null, "dog").validate().mode())
                .isEqualTo("DOG");
        assertThatThrownBy(() -> of(TeslaClimateAction.CLIMATE_KEEPER, null, null, null, null, null, "FAN_ONLY")
                .validate()).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> of(TeslaClimateAction.COP_TEMPERATURE, null, null, null, null, null, null)
                .validate()).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void switchesNeedOn() {
        assertThatThrownBy(() -> of(TeslaClimateAction.STEERING_WHEEL_HEATER, null, null, null, null, null, null)
                .validate()).isInstanceOf(IllegalArgumentException.class);
    }
}
