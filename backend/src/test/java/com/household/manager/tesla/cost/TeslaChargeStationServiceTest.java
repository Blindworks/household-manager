package com.household.manager.tesla.cost;

import com.household.manager.charging.ChargingFavoriteService;
import com.household.manager.charging.ChargingProperties;
import com.household.manager.charging.ChargingStation;
import com.household.manager.charging.ChargingStationSource;
import com.household.manager.model.entity.ChargingFavorite;
import com.household.manager.model.entity.TeslaCharge;
import com.household.manager.repository.ChargingFavoriteRepository;
import com.household.manager.repository.TeslaChargeRepository;
import com.household.manager.tesla.dto.TeslaChargeStationResponse;
import com.household.manager.tesla.dto.TeslaChargesResponse;
import com.household.manager.tesla.place.TeslaPlaceMatcher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TeslaChargeStationServiceTest {

    private static final double LAT = 50.429454;
    private static final double LON = 8.683232;
    private static final ChargingStation ELECTRA = new ChargingStation("3378031", "In der Alböhn 9", "ELECTRA SAS",
            "In der Alböhn 9, 35510 Butzbach", 50.429497, 8.683154, 400.0, 6, 6);
    private static final ChargingStation FAR = new ChargingStation("1", "Weit weg", "X", null,
            50.4330, 8.6900, 22.0, 2, 2);

    private final TeslaChargeRepository chargeRepository = mock(TeslaChargeRepository.class);
    private final ChargingFavoriteRepository favoriteRepository = mock(ChargingFavoriteRepository.class);
    private final ChargingFavoriteService favoriteService = mock(ChargingFavoriteService.class);
    private final ChargingStationSource source = mock(ChargingStationSource.class);
    private final TeslaChargePricing pricing = mock(TeslaChargePricing.class);
    private final List<ChargingFavoriteMatcher.Favorite> favorites = new ArrayList<>();
    private TeslaChargeStationService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-07T08:00:00Z"), ZoneId.of("Europe/Berlin"));
        service = new TeslaChargeStationService(chargeRepository, favoriteRepository, favoriteService, source,
                new ChargingProperties(), pricing, clock);
        when(pricing.pricer()).thenAnswer(inv -> new TeslaChargePricing.Pricer(
                new TeslaCostSettingsService.Values(null, null, null, 10, 12, null, null), null, List.of(),
                new ChargingFavoriteMatcher(favorites), TeslaPlaceMatcher.EMPTY));
        when(chargeRepository.findById(2L)).thenReturn(Optional.of(TeslaCharge.builder().id(2L)
                .startedAt(LocalDateTime.of(2026, 12, 6, 17, 31)).latitude(LAT).longitude(LON)
                .atHome(false).fastCharger(true).energyAddedKwh(28.28).build()));
    }

    @Test
    void findsNearestStationOfTheSourceWithinTheMatchRadius() {
        when(source.searchArea(any(), anyDouble())).thenReturn(List.of(FAR, ELECTRA));

        TeslaChargeStationResponse station = service.station(2L);

        assertThat(station.found()).isTrue();
        assertThat(station.stationId()).isEqualTo("3378031");
        assertThat(station.favorite()).isFalse();
        assertThat(station.distanceMeters()).isLessThan(20);
    }

    @Test
    void reportsNoStationWhenNothingIsNear() {
        when(source.searchArea(any(), anyDouble())).thenReturn(List.of(FAR));

        assertThat(service.station(2L).found()).isFalse();
        assertThatThrownBy(() -> service.setPrice(2L, 0.59, null, null)).isInstanceOf(IllegalArgumentException.class);
        verify(favoriteService, never()).setDirectPrice(any(), any(), any());
    }

    @Test
    void settingThePriceFavoritesTheStationAndStoresItsDirectPrice() {
        when(source.searchArea(any(), anyDouble())).thenReturn(List.of(ELECTRA));
        doAnswer(inv -> {
            favorites.add(new ChargingFavoriteMatcher.Favorite("3378031", "In der Alböhn 9", ELECTRA.lat(),
                    ELECTRA.lon(), 0.59, null));
            when(favoriteRepository.findByStationId("3378031")).thenReturn(Optional.of(ChargingFavorite.builder()
                    .stationId("3378031").displayName("In der Alböhn 9").operator("ELECTRA SAS")
                    .lat(ELECTRA.lat()).lon(ELECTRA.lon()).directPricePerKwh(new BigDecimal("0.590")).build()));
            return null;
        }).when(favoriteService).setDirectPrice("3378031", 0.59, null);

        TeslaChargeStationResponse result = service.setPrice(2L, 0.59, null, "Aldi");

        verify(favoriteService).addStation(ELECTRA);
        verify(favoriteService).setOperator("3378031", "Aldi");
        verify(favoriteService).setDirectPrice(eq("3378031"), eq(0.59), eq(null));
        assertThat(result.favorite()).isTrue();
        assertThat(result.pricePerKwh()).isEqualTo(0.59);
        verify(source, times(1)).searchArea(any(), anyDouble());
    }

    @Test
    void listCarriesStationPriceAndCostOfEachSession() {
        favorites.add(new ChargingFavoriteMatcher.Favorite("3378031", "Electra Butzbach", ELECTRA.lat(),
                ELECTRA.lon(), 0.59, null, "Electra", "Am Wald 1, Butzbach"));
        TeslaChargesResponse.Charge dc = charge(1, LAT, LON, true, 28.28);
        TeslaChargesResponse.Charge elsewhere = charge(2, 50.16, 8.68, true, 14.5);

        TeslaChargesResponse priced = service.withPrices(new TeslaChargesResponse(30, 2, 42.78,
                List.of(dc, elsewhere)));

        TeslaChargesResponse.Charge first = priced.charges().get(0);
        assertThat(first.station()).isEqualTo("Electra Butzbach");
        assertThat(first.stationOperator()).isEqualTo("Electra");
        assertThat(first.stationAddress()).isEqualTo("Am Wald 1, Butzbach");
        assertThat(first.priceSource()).isEqualTo("STATION");
        // DC: 28.28 kWh added + 12 % charger loss = 31.7 kWh billed × 0.59 €
        assertThat(first.gridKwh()).isEqualTo(31.7);
        assertThat(first.cost()).isEqualTo(18.69);
        TeslaChargesResponse.Charge second = priced.charges().get(1);
        assertThat(second.priceSource()).isEqualTo("OTHER");
        assertThat(second.cost()).isNull();
    }

    private static TeslaChargesResponse.Charge charge(long id, double lat, double lon, boolean dc, double kwh) {
        return new TeslaChargesResponse.Charge(id, LocalDateTime.of(2026, 12, 6, 17, 0),
                LocalDateTime.of(2026, 12, 6, 17, 30), 30, lat, lon, false, null, null, null, null, null, null, kwh,
                null, null, dc, null, null, null, 1, null, null, null, null, null, null, null, null, null);
    }
}
