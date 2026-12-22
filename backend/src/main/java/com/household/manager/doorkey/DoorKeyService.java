package com.household.manager.doorkey;

import com.household.manager.exception.DuplicateEntityException;
import com.household.manager.exception.ResourceNotFoundException;
import com.household.manager.model.entity.DoorKey;
import com.household.manager.repository.DoorKeyRepository;
import com.household.manager.security.TokenHasher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

/** Creates, checks and deletes door keys. A deleted key stops working at once. */
@Service
@RequiredArgsConstructor
public class DoorKeyService {

    private static final String KEY_PREFIX = "door_";
    private static final int KEY_BYTES = 32;

    private final DoorKeyRepository repository;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    /** The plaintext exists only in this answer. */
    public record CreatedKey(DoorKey key, String plaintext) {
    }

    public List<DoorKey> list() {
        return repository.findAllByOrderByName();
    }

    public CreatedKey create(String name) {
        String trimmed = name.trim();
        if (repository.existsByName(trimmed)) {
            throw new DuplicateEntityException("Es gibt schon einen Schlüssel mit dem Namen „" + trimmed + "“.");
        }
        byte[] bytes = new byte[KEY_BYTES];
        random.nextBytes(bytes);
        String plaintext = KEY_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        DoorKey key = repository.save(DoorKey.builder()
                .name(trimmed)
                .keyHash(TokenHasher.sha256Hex(plaintext))
                .createdAt(LocalDateTime.now(clock))
                .build());
        return new CreatedKey(key, plaintext);
    }

    public DoorKey delete(Long id) {
        DoorKey key = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Schlüssel nicht gefunden: " + id));
        repository.delete(key);
        return key;
    }

    public Optional<DoorKey> authenticate(String plaintext) {
        if (plaintext == null || plaintext.isBlank()) {
            return Optional.empty();
        }
        return repository.findByKeyHash(TokenHasher.sha256Hex(plaintext.trim()));
    }

    public void markUsed(DoorKey key) {
        repository.markUsed(key.getId(), LocalDateTime.now(clock));
    }
}
