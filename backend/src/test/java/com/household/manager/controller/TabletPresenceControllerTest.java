package com.household.manager.controller;

import com.household.manager.dto.TabletPresenceRequest;
import com.household.manager.tablet.TabletNightService;
import com.household.manager.tablet.TabletNightStatus;
import com.household.manager.tablet.TabletPresenceService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TabletPresenceControllerTest {

    @Mock
    private TabletPresenceService tabletPresenceService;

    @Mock
    private TabletNightService tabletNightService;

    @Test
    void delegatesPresenceReportToService() {
        TabletPresenceController controller = new TabletPresenceController(tabletPresenceService, tabletNightService);
        TabletNightStatus night = new TabletNightStatus(true, false, "07:00", 10);
        when(tabletNightService.status()).thenReturn(night);

        assertThat(controller.reportPresence("wandtablet", new TabletPresenceRequest(true, 57, false)))
                .isEqualTo(night);

        verify(tabletPresenceService).reportPresence("wandtablet", true);
        verify(tabletPresenceService).reportBattery("wandtablet", 57, false);
    }
}
