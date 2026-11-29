package com.household.manager.tesla;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TeslaCommandTest {

    @Test
    void befehlOhneWertLehntWertAb() {
        assertThatCode(() -> TeslaCommand.START_CHARGING.validate(null, null)).doesNotThrowAnyException();
        assertThatThrownBy(() -> TeslaCommand.START_CHARGING.validate(5, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void wertBefehlBrauchtWertImBereich() {
        assertThatThrownBy(() -> TeslaCommand.SET_CHARGE_LIMIT.validate(null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TeslaCommand.SET_CHARGE_LIMIT.validate(49, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatCode(() -> TeslaCommand.SET_CHARGE_LIMIT.validate(100, null)).doesNotThrowAnyException();
        assertThatThrownBy(() -> TeslaCommand.SET_SCHEDULED_CHARGING.validate(1440, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void grenzenDesAutosEngenEin() {
        TeslaChargeDetails charge = TeslaChargeDetails.builder()
                .chargeLimitMin(50).chargeLimitMax(90).chargeCurrentRequestMax(16).build();

        assertThatThrownBy(() -> TeslaCommand.SET_CHARGE_LIMIT.validate(95, charge))
                .hasMessageContaining("50 bis 90");
        assertThatThrownBy(() -> TeslaCommand.SET_CHARGING_AMPS.validate(20, charge))
                .hasMessageContaining("1 bis 16");
        assertThatCode(() -> TeslaCommand.SET_CHARGING_AMPS.validate(16, charge)).doesNotThrowAnyException();
    }
}
