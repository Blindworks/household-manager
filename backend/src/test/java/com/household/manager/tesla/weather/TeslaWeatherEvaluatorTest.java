package com.household.manager.tesla.weather;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TeslaWeatherEvaluatorTest {

    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");

    private static TeslaWeatherHour hour(String time, Double temperature, Double precipitation, String condition) {
        return new TeslaWeatherHour(Instant.parse(time), temperature, precipitation, null, condition, "cloudy",
                null, null, null, null, null);
    }

    @Test
    void currentIsTheNewestStartedHour() throws Exception {
        List<TeslaWeatherHour> hours = BrightSkyWeatherParserTest.fixture(Instant.EPOCH).hours();

        var assessment = TeslaWeatherEvaluator.assess(hours, Instant.parse("2026-12-01T06:20:00Z"), 3.0);

        assertThat(assessment.current().time()).isEqualTo(Instant.parse("2026-12-01T06:00:00Z"));
        assertThat(assessment.current().temperature()).isEqualTo(0.4);
        assertThat(assessment.frost()).isTrue();
        assertThat(assessment.rain()).isFalse();
        assertThat(assessment.rainExpectedAt()).isEqualTo(Instant.parse("2026-12-01T08:00:00Z"));
        assertThat(assessment.minTemperatureNext12h()).isEqualTo(0.4);
    }

    @Test
    void frostAheadWithinThreeHoursCounts() {
        List<TeslaWeatherHour> hours = List.of(
                hour("2026-12-01T03:00:00Z", 5.0, 0.0, "dry"),
                hour("2026-12-01T05:00:00Z", 2.0, 0.0, "dry"),
                hour("2026-12-01T10:00:00Z", -1.0, 0.0, "dry"));

        var soon = TeslaWeatherEvaluator.assess(hours, Instant.parse("2026-12-01T03:10:00Z"), 3.0);
        assertThat(soon.frost()).isTrue();
        assertThat(soon.frostExpectedAt()).isEqualTo(Instant.parse("2026-12-01T05:00:00Z"));

        var later = TeslaWeatherEvaluator.assess(hours, Instant.parse("2026-12-01T03:10:00Z"), 1.0);
        assertThat(later.frost()).isFalse();
        assertThat(later.frostExpectedAt()).isEqualTo(Instant.parse("2026-12-01T10:00:00Z"));
    }

    @Test
    void missingValuesAreNeitherFrostNorRain() {
        List<TeslaWeatherHour> hours = List.of(hour("2026-12-01T03:00:00Z", null, null, null));

        var assessment = TeslaWeatherEvaluator.assess(hours, Instant.parse("2026-12-01T03:10:00Z"), 3.0);

        assertThat(assessment.frost()).isFalse();
        assertThat(assessment.rain()).isFalse();
        assertThat(assessment.minTemperatureNext12h()).isNull();
    }

    @Test
    void wetByAmountOrCondition() {
        assertThat(TeslaWeatherEvaluator.isWet(hour("2026-12-01T03:00:00Z", 2.0, 0.1, "dry"))).isTrue();
        assertThat(TeslaWeatherEvaluator.isWet(hour("2026-12-01T03:00:00Z", 2.0, 0.0, "snow"))).isTrue();
        assertThat(TeslaWeatherEvaluator.isWet(hour("2026-12-01T03:00:00Z", 2.0, 0.05, "dry"))).isFalse();
    }

    @Test
    void rainNowHasNoExpectedTime() {
        List<TeslaWeatherHour> hours = List.of(hour("2026-12-01T03:00:00Z", 8.0, 1.2, "rain"));

        var assessment = TeslaWeatherEvaluator.assess(hours, Instant.parse("2026-12-01T03:10:00Z"), 3.0);

        assertThat(assessment.rain()).isTrue();
        assertThat(assessment.rainExpectedAt()).isNull();
    }

    @Test
    void noHoursGivesNoAssessment() {
        assertThat(TeslaWeatherEvaluator.assess(List.of(), Instant.now(), 3.0)).isNull();
        assertThat(TeslaWeatherEvaluator.upcoming(List.of(), Instant.now())).isEmpty();
    }

    @Test
    void daysSummariseTodayAndTomorrow() throws Exception {
        List<TeslaWeatherHour> hours = BrightSkyWeatherParserTest.fixture(Instant.EPOCH).hours();

        var days = TeslaWeatherEvaluator.days(hours, BERLIN, LocalDate.of(2026, 12, 1));

        assertThat(days).hasSize(2);
        assertThat(days.get(0).date()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(days.get(0).temperatureMin()).isEqualTo(0.4);
        assertThat(days.get(0).temperatureMax()).isEqualTo(3.8);
        assertThat(days.get(0).precipitation()).isEqualTo(0.6);
        assertThat(days.get(1).temperatureMax()).isEqualTo(6.5);
        assertThat(days.get(1).icon()).isEqualTo("cloudy");
    }
}
