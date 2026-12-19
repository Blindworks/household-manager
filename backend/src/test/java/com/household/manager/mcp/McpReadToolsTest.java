package com.household.manager.mcp;

import com.household.manager.blaulicht.BlaulichtCategory;
import com.household.manager.blaulicht.BlaulichtQueryService;
import com.household.manager.blaulicht.dto.BlaulichtBriefingDto;
import com.household.manager.blaulicht.dto.BlaulichtEventDto;
import com.household.manager.config.VentilationProperties;
import com.household.manager.dto.AirQualitySensorSeries;
import com.household.manager.dto.CurrentTemperatureReading;
import com.household.manager.dto.MeterReadingResponse;
import com.household.manager.dto.TimeValue;
import com.household.manager.dto.WeatherConditions;
import com.household.manager.dto.WeatherForecastDay;
import com.household.manager.dto.WeatherOverviewResponse;
import com.household.manager.dto.WeatherWarning;
import com.household.manager.entitystate.EntityDomain;
import com.household.manager.entitystate.EntitySource;
import com.household.manager.entitystate.EntityStateService;
import com.household.manager.entitystate.mapper.EntityStateResponseMapper;
import com.household.manager.exception.MeterReadingNotFoundException;
import com.household.manager.laundry.LaundryDryingService;
import com.household.manager.laundry.LaundryStateView;
import com.household.manager.model.entity.EntityState;
import com.household.manager.model.entity.MeterType;
import com.household.manager.rainradar.RainRadarPollingService;
import com.household.manager.service.AirQualitySeriesService;
import com.household.manager.service.DwdWeatherService;
import com.household.manager.service.MeterReadingService;
import com.household.manager.service.SeriesRange;
import com.household.manager.service.TemperatureSeriesService;
import com.household.manager.washerdryer.MachineMode;
import com.household.manager.washerdryer.WasherDryerDetector;
import com.household.manager.washerdryer.WasherDryerState;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Read-only tools for Grok: wording, filtering and that a failing source never breaks the answer. */
class McpReadToolsTest {

    /** 2026-12-17 13:00 in Berlin. */
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-17T12:00:00Z"), ZoneId.of("Europe/Berlin"));
    private final LocalDateTime now = LocalDateTime.of(2026, 12, 17, 13, 0);
    private final ObjectMapper objectMapper = JsonMapper.builder().build();
    private final EntityStateService entityStateService = mock(EntityStateService.class);

    private static EntityState entity(String entityId, String name, String state, LocalDateTime changed) {
        EntityState entity = new EntityState();
        entity.setEntityId(entityId);
        entity.setFriendlyName(name);
        entity.setState(state);
        entity.setLastChanged(changed);
        return entity;
    }

    // --- Hausstatus ---------------------------------------------------------------------

    private HouseStatusTool houseTool(TemperatureSeriesService temperatures) {
        VentilationProperties ventilation = new VentilationProperties();
        ventilation.setOutdoorSensorEntityIds(List.of("sensor.zigbee_garten_temperature"));
        return new HouseStatusTool(entityStateService, temperatures, ventilation, objectMapper, clock);
    }

    @Test
    void houseStatusListsOpenWindowsButNotTheGasMeterReedContact() {
        when(entityStateService.find(EntityDomain.BINARY_SENSOR, EntitySource.ZIGBEE)).thenReturn(List.of(
                entity("binary_sensor.zigbee_fenster_bad_contact", "Fenster Bad", "on", now.minusMinutes(20)),
                entity("binary_sensor.zigbee_sensor_gas_contact", "Sensor Gas", "on", now),
                entity("binary_sensor.zigbee_fenster_kueche_contact", "Fenster Küche", "unavailable", now)));
        when(entityStateService.find(EntityDomain.BINARY_SENSOR, EntitySource.DIRIGERA)).thenReturn(List.of(
                entity("binary_sensor.dirigera_abc_1_contact", "Terrassentür", "on", now.minusDays(1)),
                entity("binary_sensor.dirigera_def_1_contact", "Badfenster", "off", now)));
        TemperatureSeriesService temperatures = mock(TemperatureSeriesService.class);
        when(temperatures.getCurrent()).thenReturn(List.of());

        String text = houseTool(temperatures).call(null);

        assertThat(text).contains("Offen: Fenster Bad (seit 12:40), Terrassentür (seit gestern 13:00).")
                .contains("Zustand unbekannt: Fenster Küche.")
                .doesNotContain("Sensor Gas").doesNotContain("Badfenster");
    }

    @Test
    void houseStatusSaysAllClosedAndSplitsOutdoorFromRooms() {
        when(entityStateService.find(EntityDomain.BINARY_SENSOR, EntitySource.ZIGBEE)).thenReturn(List.of(
                entity("binary_sensor.zigbee_fenster_bad_contact", "Fenster Bad", "off", now)));
        when(entityStateService.find(EntityDomain.BINARY_SENSOR, EntitySource.DIRIGERA)).thenReturn(List.of());
        TemperatureSeriesService temperatures = mock(TemperatureSeriesService.class);
        when(temperatures.getCurrent()).thenReturn(List.of(
                reading("weather:outdoor", null, "Außen", "4.0", null, now),
                reading("zigbee:1", "sensor.zigbee_garten_temperature", "Garten", "3.4", "91", now),
                reading("zigbee:2", "sensor.zigbee_buero_temperature", "Büro", "21.26", "44", now.minusMinutes(5)),
                reading("zigbee:3", "sensor.zigbee_keller_temperature", "Keller", "14.0", null, now.minusHours(3))));

        String text = houseTool(temperatures).call(null);

        assertThat(text).contains("Alle Fenster und Türen sind zu.")
                .contains("Draußen: Garten 3,4 °C, 91 % Feuchte.")
                .contains("Räume: Büro 21,3 °C, 44 % Feuchte; Keller 14,0 °C (veraltet, Stand 10:00).")
                .doesNotContain("Außen");
    }

    @Test
    void houseStatusKeepsTheContactsWhenTemperaturesFail() {
        when(entityStateService.find(EntityDomain.BINARY_SENSOR, EntitySource.ZIGBEE)).thenReturn(List.of());
        when(entityStateService.find(EntityDomain.BINARY_SENSOR, EntitySource.DIRIGERA)).thenReturn(List.of());
        TemperatureSeriesService temperatures = mock(TemperatureSeriesService.class);
        when(temperatures.getCurrent()).thenThrow(new IllegalStateException("db down"));

        String text = houseTool(temperatures).call(null);

        assertThat(text).contains("Alle Fenster und Türen sind zu.").contains("Temperaturen: nicht abrufbar.")
                .doesNotContain("db down");
    }

    private static CurrentTemperatureReading reading(String sensorId, String entityId, String name,
                                                     String temperature, String humidity, LocalDateTime measuredAt) {
        return CurrentTemperatureReading.builder().sensorId(sensorId).entityId(entityId).name(name)
                .temperature(new BigDecimal(temperature))
                .humidity(humidity == null ? null : new BigDecimal(humidity))
                .measuredAt(measuredAt).build();
    }

    // --- Luftqualität -------------------------------------------------------------------

    @Test
    void airQualityReadsTheNewestValueAndMarksOldOnes() {
        AirQualitySeriesService series = mock(AirQualitySeriesService.class);
        when(series.getSeries(SeriesRange.DAY)).thenReturn(List.of(
                AirQualitySensorSeries.builder().name("Wohnzimmer").metrics(Map.of(
                        "iaq", List.of(point(now.minusMinutes(30), "40"), point(now.minusMinutes(5), "82")),
                        "co", List.of(point(now.minusMinutes(5), "0.4")))).build(),
                AirQualitySensorSeries.builder().name("Draußen").metrics(Map.of(
                        "pm25", List.of(point(now.minusHours(4), "12.34")))).build()));

        String text = new AirQualityTool(series, objectMapper, clock).call(null);

        assertThat(text).contains("Wohnzimmer: Luftqualitätsindex 82 von 100 (höher ist besser), CO 0,4 ppm.")
                .contains("Draußen: Feinstaub PM2,5 12,3 µg/m³ (veraltet, Stand 09:00).");
    }

    @Test
    void airQualityWithoutDataSaysSo() {
        AirQualitySeriesService series = mock(AirQualitySeriesService.class);
        when(series.getSeries(SeriesRange.DAY)).thenReturn(List.of());

        assertThat(new AirQualityTool(series, objectMapper, clock).call(null))
                .isEqualTo("Keine Luftqualitätswerte der letzten 24 Stunden.");
    }

    private static TimeValue point(LocalDateTime time, String value) {
        return TimeValue.builder().time(time).value(new BigDecimal(value)).build();
    }

    // --- Geräte -------------------------------------------------------------------------

    private final WasherDryerDetector washerDryer = mock(WasherDryerDetector.class);
    private final LaundryDryingService laundry = mock(LaundryDryingService.class);

    private ApplianceStatusTool applianceTool() {
        return new ApplianceStatusTool(entityStateService, washerDryer, laundry, objectMapper, clock);
    }

    private void helper(String entityId, String state, LocalDateTime changed) {
        when(entityStateService.getByEntityId(entityId)).thenReturn(Optional.of(entity(entityId, entityId, state, changed)));
    }

    @Test
    void applianceStatusTellsTheRunningDryerAndTheDryingLaundry() {
        when(washerDryer.current()).thenReturn(
                new WasherDryerState(MachineMode.DRYER, now.minusMinutes(45), null, null, null));
        helper(ApplianceStatusTool.DISHWASHER_RUNNING, "on", now.minusMinutes(90));
        when(laundry.currentState()).thenReturn(new LaundryStateView("drying", "NONE",
                now.minusHours(5), LocalDateTime.of(2026, 12, 18, 14, 0), false, 17.5));

        String text = applianceTool().call(null);

        assertThat(text).contains("Trockner läuft seit 12:15.")
                .contains("Spülmaschine läuft seit 11:30.")
                .contains("Wäsche im Keller trocknet seit 08:00, voraussichtlich trocken: morgen 14:00.");
    }

    @Test
    void applianceStatusNamesTheMachineThatFinished() {
        when(washerDryer.current()).thenReturn(
                new WasherDryerState(MachineMode.OFF, null, null, MachineMode.DRYER, now.minusMinutes(20)));
        helper(ApplianceStatusTool.WASHER_DONE, "on", now.minusMinutes(10));
        when(laundry.currentState()).thenReturn(new LaundryStateView("idle", "NONE", null, null, false, 17.5));

        String text = applianceTool().call(null);

        assertThat(text).contains("Trockner ist fertig seit 12:50.")
                .contains("Spülmaschine ist aus.")
                .doesNotContain("Wäsche im Keller");
    }

    @Test
    void applianceStatusSaysTheEstimateIsPaused() {
        when(washerDryer.current()).thenReturn(WasherDryerState.off());
        when(laundry.currentState()).thenReturn(new LaundryStateView("drying", "NONE",
                now.minusHours(2), null, true, 17.5));

        String text = applianceTool().call(null);

        assertThat(text).contains("Waschmaschine und Trockner sind aus.")
                .contains("eine Schätzung ist gerade nicht möglich.");
    }

    // --- Blaulicht ----------------------------------------------------------------------

    @Test
    void blaulichtGivesTheBriefingAndCapsTheCases() {
        BlaulichtQueryService query = mock(BlaulichtQueryService.class);
        List<BlaulichtEventDto> events = java.util.stream.IntStream.range(0, 7)
                .mapToObj(i -> new BlaulichtEventDto((long) i, null, BlaulichtCategory.EINBRUCH,
                        i == 0 ? "Massenheim" : "Karben", i != 0, "Fall " + i, null, now, null, now, null, 100, true))
                .toList();
        when(query.briefing()).thenReturn(new BlaulichtBriefingDto(now.minusHours(17), now.minusHours(5),
                "Heute Nacht: 1 Einbruch in Massenheim.", 1, 6, 0, "", 0, true, false, events, "Bad Vilbel"));

        String text = new BlaulichtReportTool(query, objectMapper).call(null);

        assertThat(text).startsWith("Heute Nacht: 1 Einbruch in Massenheim.")
                .contains("- Massenheim: Fall 0").contains("- Karben (Nachbarort): Fall 1")
                .doesNotContain("Fall 5").contains("Dazu 2 weitere Meldungen.");
    }

    // --- Wetter -------------------------------------------------------------------------

    private final EntityStateResponseMapper mapper = new EntityStateResponseMapper(objectMapper);

    @Test
    void weatherGivesTodayTomorrowWarningsAndUpcomingRain() {
        DwdWeatherService dwd = mock(DwdWeatherService.class);
        when(dwd.getOverview()).thenReturn(WeatherOverviewResponse.builder()
                .current(WeatherConditions.builder().temperature(new BigDecimal("4.3")).windSpeed(new BigDecimal("12")).build())
                .dailyForecast(List.of(
                        WeatherForecastDay.builder().date(LocalDate.of(2026, 12, 17)).temperatureMin(new BigDecimal("1"))
                                .temperatureMax(new BigDecimal("6")).precipitation(BigDecimal.ZERO).build(),
                        WeatherForecastDay.builder().date(LocalDate.of(2026, 12, 18)).temperatureMin(new BigDecimal("-2"))
                                .temperatureMax(new BigDecimal("3")).precipitation(new BigDecimal("2.4"))
                                .windGust(new BigDecimal("55")).build()))
                .warnings(List.of(WeatherWarning.builder().headline("Amtliche WARNUNG vor GLÄTTE")
                        .end(LocalDateTime.of(2026, 12, 18, 10, 0)).build()))
                .build());
        EntityState raining = entity(RainRadarPollingService.RAINING_ENTITY_ID, "Regen", "off", now);
        raining.setAttributes("{\"expectedRainAt\":\"2026-12-17T13:25:00\",\"mmPerHour\":0.0}");
        when(entityStateService.getByEntityId(RainRadarPollingService.RAINING_ENTITY_ID)).thenReturn(Optional.of(raining));

        String text = new WeatherTool(dwd, entityStateService, mapper, objectMapper, clock).call(null);

        assertThat(text).contains("Jetzt 4,3 °C, Wind 12 km/h.")
                .contains("Heute 1 bis 6 °C, trocken.")
                .contains("Morgen -2 bis 3 °C, 2,4 mm Niederschlag, Böen bis 55 km/h.")
                .contains("Warnung: Amtliche WARNUNG vor GLÄTTE bis morgen 10:00.")
                .contains("Regenradar: Gerade trocken, Regen ab etwa 13:25 erwartet.");
    }

    @Test
    void weatherKeepsTheRadarWhenDwdIsDown() {
        DwdWeatherService dwd = mock(DwdWeatherService.class);
        when(dwd.getOverview()).thenThrow(new IllegalStateException("DWD returned an empty response."));
        EntityState raining = entity(RainRadarPollingService.RAINING_ENTITY_ID, "Regen", "on", now);
        raining.setAttributes("{\"mmPerHour\":1.24}");
        when(entityStateService.getByEntityId(RainRadarPollingService.RAINING_ENTITY_ID)).thenReturn(Optional.of(raining));

        String text = new WeatherTool(dwd, entityStateService, mapper, objectMapper, clock).call(null);

        assertThat(text).contains("Wetter: nicht abrufbar.")
                .contains("Regenradar: Es regnet gerade über dem Haus (1,2 mm/h).");
    }

    @Test
    void weatherNeverCallsAnUnavailableRadarDry() {
        DwdWeatherService dwd = mock(DwdWeatherService.class);
        when(dwd.getOverview()).thenReturn(WeatherOverviewResponse.builder().build());
        when(entityStateService.getByEntityId(RainRadarPollingService.RAINING_ENTITY_ID))
                .thenReturn(Optional.of(entity(RainRadarPollingService.RAINING_ENTITY_ID, "Regen", "unavailable", now)));

        String text = new WeatherTool(dwd, entityStateService, mapper, objectMapper, clock).call(null);

        assertThat(text).contains("Regenradar: keine aktuellen Daten.").doesNotContain("Trocken");
    }

    // --- Zähler -------------------------------------------------------------------------

    @Test
    void meterReadingsListEveryMeterAndSayWhenOneHasNone() {
        MeterReadingService meters = mock(MeterReadingService.class);
        when(meters.getLatestReading(MeterType.ELECTRICITY)).thenReturn(MeterReadingResponse.builder()
                .readingValue(new BigDecimal("41234.6")).readingDate(LocalDateTime.of(2026, 12, 11, 9, 0))
                .consumption(new BigDecimal("62.3")).daysSinceLastReading(7).build());
        when(meters.getLatestReading(MeterType.GAS)).thenReturn(MeterReadingResponse.builder()
                .readingValue(new BigDecimal("8123.45")).readingDate(LocalDateTime.of(2026, 12, 17, 9, 0))
                .estimated(true).build());
        when(meters.getLatestReading(MeterType.WATER)).thenThrow(new MeterReadingNotFoundException("none"));

        String text = new MeterReadingsTool(meters, objectMapper, clock).call(null);

        assertThat(text).contains("Strom: 41235 kWh (abgelesen Freitag, 11.12.), Verbrauch 62,3 kWh in 7 Tagen.")
                .contains("Gas: 8123,5 m³ (abgelesen heute, geschätzt).")
                .contains("Wasser: noch keine Ablesung.");
    }
}
