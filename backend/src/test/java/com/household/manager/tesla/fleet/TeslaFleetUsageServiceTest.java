package com.household.manager.tesla.fleet;

import com.household.manager.service.ApplicationSettingsService;
import com.household.manager.tesla.fleet.dto.TeslaFleetUsageResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TeslaFleetUsageServiceTest {

    private final Map<String, String> store = new HashMap<>();
    private ApplicationSettingsService settings;
    private TeslaFleetUsageService service;

    @BeforeEach
    void setUp() {
        settings = mock(ApplicationSettingsService.class);
        when(settings.getSettingsByCategory(TeslaFleetUsageService.CATEGORY)).thenAnswer(inv -> new HashMap<>(store));
        doAnswer(inv -> store.put(inv.getArgument(1), inv.getArgument(2)))
                .when(settings).saveSetting(anyString(), anyString(), anyString());
        service = new TeslaFleetUsageService(settings,
                Clock.fixed(Instant.parse("2026-11-16T00:00:00Z"), ZoneId.of("Europe/Berlin")));
    }

    @Test
    void costMatchesTeslasCaseStudy() {
        for (int i = 0; i < 384; i++) {
            service.record(FleetBillingCategory.DATA);
        }
        for (int i = 0; i < 4; i++) {
            service.record(FleetBillingCategory.COMMAND);
            service.record(FleetBillingCategory.WAKE);
        }

        TeslaFleetUsageResponse usage = service.usage(Duration.ofMinutes(15));

        // Tesla: 384 data, 4 commands, 4 wakes = $0.852, rounded to the cent
        assertThat(usage.totalUsd()).isEqualByComparingTo("0.85");
        assertThat(usage.month()).isEqualTo("2026-11");
        assertThat(store).containsEntry("2026-11.data", "384").containsEntry("2026-11.wake", "4");
    }

    @Test
    void projectsToMonthEndAndEstimatesPolling() {
        store.put("2026-11.data", "1000");

        TeslaFleetUsageResponse usage = service.usage(Duration.ofMinutes(15));

        // $2 after 15 of 30 days
        assertThat(usage.projectedUsd()).isEqualByComparingTo("4.00");
        // 30 days at one read per 15 min = 2880 reads = $5.76
        assertThat(usage.readsPerMonth()).isEqualTo(2880);
        assertThat(usage.pollingEstimateUsd()).isEqualByComparingTo("5.76");
        assertThat(usage.monthlyCreditUsd()).isEqualByComparingTo(BigDecimal.TEN);
    }

    @Test
    void keepsMonthsApart() {
        store.put("2026-10.command", "500");

        TeslaFleetUsageResponse usage = service.usage(Duration.ofMinutes(15));

        assertThat(usage.totalUsd()).isEqualByComparingTo("0");
        assertThat(usage.previousMonth()).isEqualTo("2026-10");
        assertThat(usage.previousTotalUsd()).isEqualByComparingTo("0.50");
    }

    @Test
    void recordingNeverThrows() {
        doThrow(new RuntimeException("db down")).when(settings).saveSetting(anyString(), anyString(), anyString());

        service.record(FleetBillingCategory.COMMAND);
    }
}
