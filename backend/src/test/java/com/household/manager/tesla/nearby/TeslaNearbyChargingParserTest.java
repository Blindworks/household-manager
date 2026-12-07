package com.household.manager.tesla.nearby;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TeslaNearbyChargingParserTest {

    private final ObjectMapper mapper = new JsonMapper();

    private JsonNode fixture() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/tesla/nearby-charging-sites.json")) {
            return mapper.readTree(in);
        }
    }

    @Test
    void readsSuperchargersAndDestinationChargersNearestFirst() throws Exception {
        List<TeslaChargingSite> sites = TeslaNearbyChargingParser.parse(fixture());

        assertThat(sites).extracting(TeslaChargingSite::name)
                .containsExactly("Hotel am Kurpark", "Bad Vilbel, Germany", "Frankfurt am Main - Westhafen");
        TeslaChargingSite supercharger = sites.get(1);
        assertThat(supercharger.kind()).isEqualTo(TeslaChargingSite.Kind.SUPERCHARGER);
        assertThat(supercharger.distanceKm()).isEqualTo(4.8);
        assertThat(supercharger.availableStalls()).isEqualTo(7);
        assertThat(supercharger.totalStalls()).isEqualTo(12);
        assertThat(supercharger.closed()).isFalse();
        assertThat(sites.get(2).closed()).isTrue();
        TeslaChargingSite destination = sites.get(0);
        assertThat(destination.kind()).isEqualTo(TeslaChargingSite.Kind.DESTINATION);
        assertThat(destination.availableStalls()).isNull();
        assertThat(destination.latitude()).isEqualTo(50.1872);
        assertThat(destination.longitude()).isEqualTo(8.7381);
    }

    @Test
    void acceptsTheBodyWithoutResponseWrapperAndEmptyAnswers() throws Exception {
        assertThat(TeslaNearbyChargingParser.parse(fixture().path("response"))).hasSize(3);
        assertThat(TeslaNearbyChargingParser.parse(mapper.readTree("{}"))).isEmpty();
        assertThat(TeslaNearbyChargingParser.parse(null)).isEmpty();
    }

    @Test
    void readsStallCountsSentAsNumericText() throws Exception {
        JsonNode body = mapper.readTree("""
                {"superchargers":[{"name":"A","location":{"lat":"50.1","long":"8.7"},
                  "available_stalls":"4","total_stalls":"12"},
                 {"name":"B","location":{"lat":50,"long":8},"available_stalls":"viele","total_stalls":2.5}]}
                """);

        List<TeslaChargingSite> sites = TeslaNearbyChargingParser.parse(body);

        assertThat(sites).hasSize(2);
        TeslaChargingSite a = sites.stream().filter(s -> s.name().equals("A")).findFirst().orElseThrow();
        assertThat(a.availableStalls()).isEqualTo(4);
        assertThat(a.totalStalls()).isEqualTo(12);
        TeslaChargingSite b = sites.stream().filter(s -> s.name().equals("B")).findFirst().orElseThrow();
        assertThat(b.availableStalls()).isNull();
        assertThat(b.totalStalls()).isNull();
    }

    @Test
    void missingDistanceSortsLastAndMissingNameGetsAFallback() throws Exception {
        JsonNode body = mapper.readTree("""
                {"superchargers":[{"location":{"lat":50,"long":8}},
                                  {"location":{"lat":51,"long":9},"name":"Near","distance_miles":1}]}""");

        List<TeslaChargingSite> sites = TeslaNearbyChargingParser.parse(body);

        assertThat(sites).extracting(TeslaChargingSite::name).containsExactly("Near", "Supercharger");
        assertThat(sites.get(1).distanceKm()).isNull();
        assertThat(sites.get(1).availableStalls()).isNull();
    }
}
