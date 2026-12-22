package com.household.manager.doorkey;

import com.household.manager.model.entity.DoorKey;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Called by the iPhone Shortcut behind the NFC tag. Reachable without login (see SecurityConfig):
 * the door key in the header is the only credential, and it grants no session and no role.
 */
@RestController
@RequestMapping("/v1/door-keys")
@RequiredArgsConstructor
@Slf4j
public class DoorOpenController {

    public static final String KEY_HEADER = "X-Door-Key";

    private final DoorKeyService keyService;
    private final DoorOpenService openService;

    @PostMapping("/open")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void open(@RequestHeader(name = KEY_HEADER, required = false) String plaintext) {
        DoorKey key = keyService.authenticate(plaintext).orElseThrow(() -> {
            log.warn("Front door opening rejected: unknown or deleted door key");
            return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Dieser Schlüssel gilt nicht.");
        });
        openService.open(key);
    }
}
