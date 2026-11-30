package com.household.manager.flowengine.nodes;

import com.household.manager.flowengine.FlowMessage;
import com.household.manager.flowengine.NodeResult;
import com.household.manager.flowengine.model.NodeConfig;
import com.household.manager.tesla.TeslaCommand;
import com.household.manager.tesla.TeslaDestination;
import com.household.manager.tesla.TeslaVehicleService;
import com.household.manager.tesla.navigation.TeslaNavigationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class TeslaCommandNodeHandlerTest {

    @Mock
    private TeslaVehicleService vehicleService;
    @Mock
    private TeslaNavigationService navigationService;

    private final FlowMessage msg = FlowMessage.of(Map.of());

    private TeslaCommandNodeHandler handler() {
        return new TeslaCommandNodeHandler(vehicleService, navigationService);
    }

    @Test
    void sendsCommandWithoutValueAndPassesMessageOn() {
        NodeResult result = handler().handle(msg, new NodeConfig(Map.of("action", "climate_on")), null);

        verify(vehicleService).execute(TeslaCommand.START_CLIMATE, null);
        assertThat(result.outputs()).isNotEmpty();
    }

    @Test
    void sendsChargeLimitWithValue() {
        handler().handle(msg, new NodeConfig(Map.of("action", "charge_limit", "value", 80)), null);

        verify(vehicleService).execute(TeslaCommand.SET_CHARGE_LIMIT, 80);
    }

    @Test
    void commandErrorsAreNotSwallowed() {
        doThrow(new IllegalStateException("Tesla ist nicht eingerichtet"))
                .when(vehicleService).execute(any(), any());

        assertThatThrownBy(() -> handler().handle(msg, new NodeConfig(Map.of("action", "lock")), null))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void neverOffersCommandsThatOpenTheCar() {
        assertThat(TeslaCommandNodeHandler.ACTIONS.values()).doesNotContain(
                TeslaCommand.UNLOCK, TeslaCommand.OPEN_FRUNK, TeslaCommand.TOGGLE_TRUNK, TeslaCommand.VENT_WINDOWS);
        assertThat(handler().validate(new NodeConfig(Map.of("action", "unlock")))).isNotEmpty();
    }

    @Test
    void validateChecksActionAndValue() {
        assertThat(handler().validate(NodeConfig.empty())).hasSize(1);
        assertThat(handler().validate(new NodeConfig(Map.of("action", "sentry_off")))).isEmpty();
        assertThat(handler().validate(new NodeConfig(Map.of("action", "charge_limit")))).hasSize(1);
        assertThat(handler().validate(new NodeConfig(Map.of("action", "charge_limit", "value", 30)))).hasSize(1);
        assertThat(handler().validate(new NodeConfig(Map.of("action", "charge_limit", "value", "80.5")))).hasSize(1);
        assertThat(handler().validate(new NodeConfig(Map.of("action", "charge_limit", "value", "80")))).isEmpty();
        assertThat(handler().validate(new NodeConfig(Map.of("action", "charging_amps", "value", 16)))).isEmpty();
    }

    @Test
    void navigateSendsTheResolvedDestination() {
        TeslaDestination office = TeslaDestination.ofCoordinates("Büro", 50.1, 8.7);
        org.mockito.Mockito.when(navigationService.resolve("Büro")).thenReturn(office);

        NodeResult result = handler().handle(msg,
                new NodeConfig(Map.of("action", "navigate", "destination", "Büro")), null);

        verify(vehicleService).navigate(office);
        assertThat(result.outputs()).isNotEmpty();
    }

    @Test
    void navigateNeedsADestination() {
        assertThat(handler().validate(new NodeConfig(Map.of("action", "navigate")))).hasSize(1);
        assertThat(handler().validate(new NodeConfig(Map.of("action", "navigate", "destination", "  ")))).hasSize(1);
        assertThat(handler().validate(new NodeConfig(Map.of("action", "navigate", "destination", "Hauptstr. 1, Bad Vilbel"))))
                .isEmpty();
    }

    @Test
    void typeAndFieldsAreDescribed() {
        assertThat(handler().type()).isEqualTo("tesla-command");
        assertThat(handler().fields()).extracting(f -> f.key()).containsExactly("action", "value", "destination");
    }
}
