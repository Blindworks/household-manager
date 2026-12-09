package com.household.manager.tesla.drive;

import com.household.manager.tesla.navigation.PhotonGeocodingClient;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TeslaDriveAddressServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-09T17:00:00Z");

    private final PhotonGeocodingClient client = mock(PhotonGeocodingClient.class);
    private final MutableClock clock = new MutableClock(NOW);
    private final TeslaDriveAddressService service = new TeslaDriveAddressService(client, clock);

    @Test
    void cachesAnswers() throws Exception {
        when(client.reverse(50.1, 8.7)).thenReturn(Optional.of("Hauptstraße 1"));

        assertThat(service.addressAt(50.1, 8.7)).isEqualTo("Hauptstraße 1");
        assertThat(service.addressAt(50.1, 8.7)).isEqualTo("Hauptstraße 1");

        verify(client, times(1)).reverse(50.1, 8.7);
    }

    @Test
    void aFailedLookupIsNotRetriedDuringThePause() throws Exception {
        when(client.reverse(50.1, 8.7)).thenThrow(new IOException("timeout"));

        assertThat(service.addressAt(50.1, 8.7)).isNull();
        clock.now = NOW.plus(TeslaDriveAddressService.FAILURE_PAUSE).minusSeconds(1);
        assertThat(service.addressAt(50.1, 8.7)).isNull();
        verify(client, times(1)).reverse(50.1, 8.7);

        clock.now = NOW.plus(TeslaDriveAddressService.FAILURE_PAUSE);
        service.addressAt(50.1, 8.7);
        verify(client, times(2)).reverse(50.1, 8.7);
    }

    private static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
