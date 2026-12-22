package com.household.manager.doorkey;

import com.household.manager.exception.DuplicateEntityException;
import com.household.manager.exception.ResourceNotFoundException;
import com.household.manager.repository.DoorKeyRepository;
import com.household.manager.security.TokenHasher;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DoorKeyServiceTest {

    private final DoorKeyRepository repository = mock(DoorKeyRepository.class);
    private final DoorKeyService service = new DoorKeyService(repository,
            Clock.fixed(Instant.parse("2026-12-22T14:00:00Z"), ZoneId.of("Europe/Berlin")));

    @Test
    void storesOnlyTheHashAndAuthenticatesWithThePlaintext() {
        when(repository.save(any())).thenAnswer(call -> call.getArgument(0));

        DoorKeyService.CreatedKey created = service.create("  iPhone ");

        assertThat(created.key().getName()).isEqualTo("iPhone");
        assertThat(created.plaintext()).startsWith("door_").hasSizeGreaterThan(40);
        assertThat(created.key().getKeyHash()).isEqualTo(TokenHasher.sha256Hex(created.plaintext()));

        when(repository.findByKeyHash(created.key().getKeyHash())).thenReturn(Optional.of(created.key()));
        assertThat(service.authenticate(created.plaintext())).contains(created.key());
        assertThat(service.authenticate(created.plaintext() + "x")).isEmpty();
    }

    @Test
    void aMissingKeyNeverAuthenticates() {
        assertThat(service.authenticate(null)).isEmpty();
        assertThat(service.authenticate(" ")).isEmpty();
        verifyNoInteractions(repository);
    }

    @Test
    void namesAreUnique() {
        when(repository.existsByName("iPhone")).thenReturn(true);
        assertThatThrownBy(() -> service.create("iPhone")).isInstanceOf(DuplicateEntityException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void deletingAnUnknownKeyIsNotFound() {
        assertThatThrownBy(() -> service.delete(9L)).isInstanceOf(ResourceNotFoundException.class);
    }
}
