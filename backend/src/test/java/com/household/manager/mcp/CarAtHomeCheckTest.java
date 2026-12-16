package com.household.manager.mcp;

import com.household.manager.tesla.TeslaVehicleService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CarAtHomeCheckTest {

    private final TeslaVehicleService tesla = mock(TeslaVehicleService.class);
    private final CarAtHomeCheck check = new CarAtHomeCheck(tesla);

    @Test
    void freshReadAtHomeNeedsNoTeslaCall() {
        when(tesla.isConfigured()).thenReturn(true);
        when(tesla.freshAtHome(any())).thenReturn(true);

        assertThatCode(check::requireCarAtHome).doesNotThrowAnyException();
        verify(tesla, never()).refresh();
    }

    @Test
    void staleReadIsReadAgainOnce() {
        when(tesla.isConfigured()).thenReturn(true);
        when(tesla.freshAtHome(any())).thenReturn(null, true);

        assertThatCode(check::requireCarAtHome).doesNotThrowAnyException();
        verify(tesla).refresh();
    }

    @Test
    void carAwayIsReadAgainAndStillRefused() {
        when(tesla.isConfigured()).thenReturn(true);
        when(tesla.freshAtHome(any())).thenReturn(false, false);

        assertThatThrownBy(check::requireCarAtHome).isInstanceOf(McpToolException.class)
                .hasMessageContaining("nicht zu Hause");
        verify(tesla).refresh();
    }

    @Test
    void failedOrAsleepReadIsRefused() {
        when(tesla.isConfigured()).thenReturn(true);
        when(tesla.freshAtHome(any())).thenReturn(null, null);
        doThrow(new IllegalStateException("down")).when(tesla).refresh();

        assertThatThrownBy(check::requireCarAtHome).isInstanceOf(McpToolException.class)
                .hasMessageContaining("nicht feststellen");
    }

    @Test
    void noTeslaIsRefused() {
        when(tesla.isConfigured()).thenReturn(false);

        assertThatThrownBy(check::requireCarAtHome).isInstanceOf(McpToolException.class);
        verify(tesla, never()).refresh();
    }
}
