package com.household.manager.tesla.place;

import com.household.manager.audit.AuditService;
import com.household.manager.model.entity.TeslaPlace;
import com.household.manager.repository.TeslaPlaceRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TeslaPlaceServiceTest {

    private final TeslaPlaceRepository repository = mock(TeslaPlaceRepository.class);
    private final AuditService audit = mock(AuditService.class);
    private final TeslaPlaceService service = new TeslaPlaceService(repository, audit);

    @Test
    void createTrimsNameDefaultsRadiusAndAudits() {
        when(repository.save(any())).thenAnswer(inv -> {
            TeslaPlace p = inv.getArgument(0);
            p.setId(7L);
            return p;
        });

        TeslaPlace place = service.create("  Arbeit ", 50.1, 8.7, null, 0.3456, 11.04);

        assertThat(place.getName()).isEqualTo("Arbeit");
        assertThat(place.getRadiusMeters()).isEqualTo(TeslaPlaceService.DEFAULT_RADIUS_METERS);
        assertThat(place.getPricePerKwh()).isEqualTo(0.346);
        assertThat(place.getChargerPowerKw()).isEqualTo(11.0);
        verify(audit).record(eq("tesla.place.create"), any());
    }

    @Test
    void rejectsDuplicateNameIgnoringCase() {
        when(repository.findAllByOrderByNameAsc()).thenReturn(List.of(place(1L, "Arbeit")));

        assertThatThrownBy(() -> service.create("arbeit", 50.1, 8.7, 150, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void rejectsReservedNamesAndInvalidValues() {
        assertThatThrownBy(() -> service.create("away", 50.1, 8.7, 150, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.create("Arbeit", Double.NaN, 8.7, 150, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.create("Arbeit", 50.1, 8.7, 10, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.create("Arbeit", 50.1, 8.7, 150, 3.0, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.create("Arbeit", 50.1, 8.7, 150, null, 0.5))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.create("Arbeit", 50.1, 8.7, 150, null, 500.0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void updateKeepsOwnNameAllowed() {
        TeslaPlace existing = place(1L, "Arbeit");
        when(repository.findById(1L)).thenReturn(java.util.Optional.of(existing));
        when(repository.findAllByOrderByNameAsc()).thenReturn(List.of(existing));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        TeslaPlace updated = service.update(1L, "Arbeit", 50.2, 8.8, 300, null, null);

        assertThat(updated.getRadiusMeters()).isEqualTo(300);
    }

    @Test
    void matcherNeverThrows() {
        when(repository.findAllByOrderByNameAsc()).thenThrow(new IllegalStateException("db down"));

        assertThat(service.matcher().isEmpty()).isTrue();
    }

    private static TeslaPlace place(Long id, String name) {
        return TeslaPlace.builder().id(id).name(name).latitude(50.1).longitude(8.7).radiusMeters(150).build();
    }
}
