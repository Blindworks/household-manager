package com.household.manager.tesla.fleet;

import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public half of the fleet key. nginx serves it under
 * {@code /.well-known/appspecific/com.tesla.3p.public-key.pem}, where Tesla fetches it when the
 * domain is registered and the car checks it when the key is paired. No login (permitAll).
 */
@RestController
@RequiredArgsConstructor
public class TeslaPublicKeyController {

    public static final String PATH = "/v1/tesla/fleet/public-key.pem";

    private final TeslaKeyMaterial keyMaterial;

    @GetMapping(PATH)
    public ResponseEntity<String> publicKey() {
        return keyMaterial.publicKeyPem()
                .map(pem -> ResponseEntity.ok().contentType(MediaType.TEXT_PLAIN).body(pem))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
