package com.household.manager.security;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

class AuthControllerReauthTest {

    private final AuthController controller = new AuthController(null, null, null, null, null, null, null);

    @Test
    void reauthClearsStaleAppButKeepsCookies() {
        ResponseEntity<String> response = controller.reauth();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        String clearSiteData = response.getHeaders().getFirst("Clear-Site-Data");
        assertThat(clearSiteData).contains("\"cache\"", "\"storage\"").doesNotContain("cookies");
        assertThat(response.getBody())
                .contains("navigator.serviceWorker.getRegistrations()", "r.unregister()",
                        "caches.delete(k)", "location.replace('/')");
    }
}
