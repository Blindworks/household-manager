package com.household.manager.tesla.navigation;

import com.household.manager.model.entity.TeslaPlace;
import com.household.manager.tesla.TeslaDestination;
import com.household.manager.tesla.TeslaVehicleService;
import com.household.manager.tesla.place.TeslaPlaceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TeslaNavigationServiceTest {

    @Mock
    private TeslaPlaceService placeService;
    @Mock
    private TeslaVehicleService vehicleService;

    private TeslaNavigationService service;

    @BeforeEach
    void setUp() {
        service = new TeslaNavigationService(placeService, vehicleService);
        TeslaPlace office = new TeslaPlace();
        office.setId(7L);
        office.setName("Büro");
        office.setLatitude(50.1);
        office.setLongitude(8.7);
        when(placeService.list()).thenReturn(List.of(office));
    }

    @Test
    void sendsASavedPlaceAsCoordinates() {
        service.send(null, 7L);

        verify(vehicleService).navigate(TeslaDestination.ofCoordinates("Büro", 50.1, 8.7));
    }

    @Test
    void sendsAnAddressAsText() {
        service.send("  Hauptstr. 1, Bad Vilbel ", null);

        verify(vehicleService).navigate(TeslaDestination.ofAddress("Hauptstr. 1, Bad Vilbel"));
    }

    @Test
    void rejectsUnknownPlaceBothOrNeither() {
        assertThatThrownBy(() -> service.send(null, 99L)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.send("Berlin", 7L)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.send(" ", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.send("x".repeat(TeslaDestination.MAX_ADDRESS_LENGTH + 1), null))
                .isInstanceOf(IllegalArgumentException.class);
        verify(vehicleService, never()).navigate(any());
    }

    @Test
    void sendsCoordinatesWithTheirName() {
        service.send(null, null, 50.2, 8.6, " Supercharger Bad Vilbel ");

        verify(vehicleService).navigate(TeslaDestination.ofCoordinates("Supercharger Bad Vilbel", 50.2, 8.6));
    }

    @Test
    void rejectsInvalidOrMixedCoordinates() {
        assertThatThrownBy(() -> service.send(null, null, 50.2, null, "x")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.send(null, null, 91.0, 8.6, "x")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.send(null, null, Double.NaN, 8.6, "x")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.send("Berlin", null, 50.2, 8.6, "x")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.send(null, 7L, 50.2, 8.6, "x")).isInstanceOf(IllegalArgumentException.class);
        verify(vehicleService, never()).navigate(any());
    }

    @Test
    void flowTextMatchesAPlaceNameIgnoringCaseElseIsAnAddress() {
        assertThat(service.resolve(" büro ").hasCoordinates()).isTrue();
        assertThat(service.resolve(" büro ").label()).isEqualTo("Büro");
        TeslaDestination address = service.resolve("Frankfurt Hauptbahnhof");
        assertThat(address.hasCoordinates()).isFalse();
        assertThat(address.shareText()).isEqualTo("Frankfurt Hauptbahnhof");
    }

    @Test
    void coordinatesAreSharedAsLatLonText() {
        assertThat(TeslaDestination.ofCoordinates("Büro", 50.1, 8.7).shareText()).isEqualTo("50.100000,8.700000");
    }
}
