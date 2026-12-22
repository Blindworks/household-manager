package com.household.manager.doorkey;

import com.household.manager.audit.AuditService;
import com.household.manager.model.entity.DoorKey;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

/** Door keys (ADMIN via the {@code /v1/admin/**} matcher). */
@RestController
@RequestMapping("/v1/admin/door-keys")
@RequiredArgsConstructor
public class DoorKeyAdminController {

    private final DoorKeyService keyService;
    private final AuditService auditService;

    public record CreateRequest(@NotBlank @Size(max = 60) String name) {
    }

    public record KeyResponse(Long id, String name, LocalDateTime createdAt, LocalDateTime lastUsedAt) {
        static KeyResponse from(DoorKey key) {
            return new KeyResponse(key.getId(), key.getName(), key.getCreatedAt(), key.getLastUsedAt());
        }
    }

    public record CreatedResponse(KeyResponse info, String key) {
    }

    @GetMapping
    public List<KeyResponse> list() {
        return keyService.list().stream().map(KeyResponse::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreatedResponse create(@Valid @RequestBody CreateRequest request) {
        DoorKeyService.CreatedKey created = keyService.create(request.name());
        auditService.record("door-key.create", created.key().getName());
        return new CreatedResponse(KeyResponse.from(created.key()), created.plaintext());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        auditService.record("door-key.delete", keyService.delete(id).getName());
    }
}
