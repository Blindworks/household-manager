package com.household.manager.tesla.software;

import com.household.manager.model.entity.TeslaSoftwareVersion;
import com.household.manager.repository.TeslaSoftwareVersionRepository;
import com.household.manager.tesla.TeslaVehicleRefreshedEvent;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import com.household.manager.tesla.dto.TeslaSoftwareResponse;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TeslaSoftwareServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-30T18:00:00Z");
    private final TeslaSoftwareVersionRepository repository = mock(TeslaSoftwareVersionRepository.class);
    private final Clock clock = Clock.fixed(NOW, ZoneId.of("Europe/Berlin"));
    private final TeslaSoftwareService service = new TeslaSoftwareService(repository, clock);

    @Test
    void theFirstVersionIsStoredAsInitial() {
        when(repository.findTopByVinOrderBySeenAtDescIdDesc("VIN")).thenReturn(Optional.empty());

        service.onRefreshed(event("2026.38.4"));

        ArgumentCaptor<TeslaSoftwareVersion> saved = ArgumentCaptor.forClass(TeslaSoftwareVersion.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getVersion()).isEqualTo("2026.38.4");
        assertThat(saved.getValue().isInitial()).isTrue();
        assertThat(saved.getValue().getPreviousVersion()).isNull();
        assertThat(saved.getValue().getSeenAt()).isEqualTo(LocalDateTime.of(2026, 11, 30, 19, 0));
    }

    @Test
    void anUnchangedVersionIsNotStoredAgainAndTheDatabaseIsReadOnce() {
        when(repository.findTopByVinOrderBySeenAtDescIdDesc("VIN")).thenReturn(Optional.of(row(1, "2026.38.4", 1)));

        service.onRefreshed(event("2026.38.4"));
        service.onRefreshed(event("2026.38.4"));

        verify(repository, never()).save(any());
        verify(repository, times(1)).findTopByVinOrderBySeenAtDescIdDesc("VIN");
    }

    @Test
    void aNewVersionIsStoredWithItsPredecessor() {
        when(repository.findTopByVinOrderBySeenAtDescIdDesc("VIN")).thenReturn(Optional.of(row(1, "2026.38.4", 1)));

        service.onRefreshed(event("2026.44.1"));

        ArgumentCaptor<TeslaSoftwareVersion> saved = ArgumentCaptor.forClass(TeslaSoftwareVersion.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getPreviousVersion()).isEqualTo("2026.38.4");
        assertThat(saved.getValue().isInitial()).isFalse();
    }

    @Test
    void aPollWithoutVersionChangesNothing() {
        service.onRefreshed(event(null));
        verify(repository, never()).save(any());
        verify(repository, never()).findTopByVinOrderBySeenAtDescIdDesc(any());
    }

    @Test
    void aRepositoryErrorDoesNotEscape() {
        when(repository.findTopByVinOrderBySeenAtDescIdDesc("VIN")).thenThrow(new RuntimeException("db down"));
        service.onRefreshed(event("2026.38.4"));
    }

    @Test
    void historyCountsDaysUntilTheNextVersion() {
        TeslaSoftwareVersion old = row(1, "2026.38.4", 20);
        old.setInitial(true);
        TeslaSoftwareVersion current = row(2, "2026.44.1", 5);
        current.setPreviousVersion("2026.38.4");
        when(repository.findByVinOrderBySeenAtDescIdDesc("VIN")).thenReturn(List.of(current, old));

        TeslaSoftwareResponse response = service.history(vehicle("2026.44.1").toBuilder()
                .softwareUpdateVersion("2026.44.6").softwareUpdateStatus("available").build());

        assertThat(response.currentVersion()).isEqualTo("2026.44.1");
        assertThat(response.currentSince()).isEqualTo(current.getSeenAt());
        assertThat(response.currentSinceRecording()).isFalse();
        assertThat(response.updateVersion()).isEqualTo("2026.44.6");
        assertThat(response.versions()).hasSize(2);
        assertThat(response.versions().get(0).until()).isNull();
        assertThat(response.versions().get(0).days()).isEqualTo(5);
        assertThat(response.versions().get(1).until()).isEqualTo(current.getSeenAt());
        assertThat(response.versions().get(1).days()).isEqualTo(15);
        assertThat(response.versions().get(1).initial()).isTrue();
    }

    @Test
    void historyWithoutCarUsesTheNewestRow() {
        when(repository.findAllByOrderBySeenAtDescIdDesc()).thenReturn(List.of(row(1, "2026.38.4", 3)));

        TeslaSoftwareResponse response = service.history(null);

        assertThat(response.currentVersion()).isEqualTo("2026.38.4");
        assertThat(response.updateVersion()).isNull();
    }

    private TeslaSoftwareVersion row(long id, String version, int daysAgo) {
        return TeslaSoftwareVersion.builder().id(id).vin("VIN").version(version)
                .seenAt(LocalDateTime.of(2026, 11, 30, 19, 0).minusDays(daysAgo)).build();
    }

    private static TeslaVehicleRefreshedEvent event(String version) {
        return new TeslaVehicleRefreshedEvent(vehicle(version), true);
    }

    private static TeslaVehicleSnapshot vehicle(String version) {
        return TeslaVehicleSnapshot.builder().vin("VIN").softwareVersion(version).build();
    }
}
