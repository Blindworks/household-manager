package com.household.manager.tesla.navigation;

import com.household.manager.tesla.TeslaException;
import com.household.manager.tesla.TeslaVehicleService;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TeslaAddressSearchServiceTest {

    private final PhotonGeocodingClient client = mock(PhotonGeocodingClient.class);
    private final TeslaVehicleService vehicleService = mock(TeslaVehicleService.class);
    private final TeslaAddressSearchService service = new TeslaAddressSearchService(client, vehicleService);

    @Test
    void shortQueriesAskNobody() {
        assertThat(service.search(" ab ")).isEmpty();
        assertThat(service.search(null)).isEmpty();
        verifyNoInteractions(client);
    }

    @Test
    void tooLongQueryIsRejected() {
        assertThatThrownBy(() -> service.search("x".repeat(201))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void repeatedQueryComesFromCache() throws Exception {
        List<AddressSuggestion> found = List.of(new AddressSuggestion("Hauptstraße 1, 61118 Bad Vilbel", 50.1, 8.7));
        when(client.search(eq("Hauptstraße 1"), any(), any())).thenReturn(found);

        assertThat(service.search("Hauptstraße  1")).isEqualTo(found);
        assertThat(service.search("hauptstraße 1 ")).isEqualTo(found);

        verify(client, times(1)).search(eq("Hauptstraße 1"), any(), any());
    }

    @Test
    void unreachableSearchBecomesTeslaException() throws Exception {
        when(client.search(any(), any(), any())).thenThrow(new IOException("down"));

        assertThatThrownBy(() -> service.search("Berlin")).isInstanceOf(TeslaException.class);
    }
}
