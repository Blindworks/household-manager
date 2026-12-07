package com.household.manager.tesla.weather;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class BrightSkyWeatherParserTest {

    static TeslaWeatherSnapshot fixture(Instant fetchedAt) throws Exception {
        try (InputStream in = BrightSkyWeatherParserTest.class.getResourceAsStream("/tesla/brightsky-weather.json")) {
            return BrightSkyWeatherParser.parse(new JsonMapper().readTree(in), 50.2, 8.75, fetchedAt);
        }
    }

    @Test
    void readsHoursAndStations() throws Exception {
        TeslaWeatherSnapshot snapshot = fixture(Instant.parse("2026-12-01T06:20:00Z"));

        assertThat(snapshot.hours()).hasSize(5);
        TeslaWeatherHour first = snapshot.hours().get(0);
        assertThat(first.time()).isEqualTo(Instant.parse("2026-12-01T05:00:00Z"));
        assertThat(first.temperature()).isEqualTo(1.2);
        assertThat(first.icon()).isEqualTo("clear-night");
        assertThat(first.precipitationProbability()).isNull();
        assertThat(first.windGust()).isEqualTo(14.8);
        assertThat(first.sourceId()).isEqualTo(6007);

        assertThat(snapshot.stations().get(238685).name()).isEqualTo("FRANKFURT/M-FLUGHAFEN");
        assertThat(snapshot.stations().get(238685).distanceKm()).isEqualTo(16.5);
        assertThat(snapshot.latitude()).isEqualTo(50.2);
    }
}
