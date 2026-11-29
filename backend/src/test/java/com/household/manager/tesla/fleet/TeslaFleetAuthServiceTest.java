package com.household.manager.tesla.fleet;

import com.household.manager.audit.AuditService;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TeslaFleetAuthServiceTest {

    private final TeslaFleetSettingsService settings = mock(TeslaFleetSettingsService.class);
    private final FleetApiClient client = mock(FleetApiClient.class);
    private final TeslaFleetAuthService service = new TeslaFleetAuthService(settings, new TeslaFleetProperties(),
            client, mock(AuditService.class), Clock.systemUTC());

    @Test
    void anmeldeAdresseTraegtRedirectUndState() {
        when(settings.current()).thenReturn(new TeslaFleetSettings("client-1", "secret", TeslaFleetRegion.EU,
                "home.example.org", null, 8444));

        String url = service.authorizationUrl();

        assertThat(url).startsWith("https://auth.tesla.com/oauth2/v3/authorize?")
                .contains("client_id=client-1")
                .contains("redirect_uri=https%3A%2F%2Fhome.example.org%2Fapi%2Fv1%2Ftesla%2Fsettings%2Ffleet%2Foauth%2Fcallback")
                .contains("offline_access")
                .contains("state=");
        verify(settings).saveOauthState(anyString());
    }

    @Test
    void falscherStateWirdAbgelehntOhneTokenTausch() {
        when(settings.oauthState()).thenReturn(Optional.of("expected"));

        assertThatThrownBy(() -> service.completeAuthorization("code", "forged"))
                .isInstanceOf(IllegalArgumentException.class);
        verify(client, never()).token(anyMap());
    }

    @Test
    void ohneAnmeldungKeinToken() {
        when(settings.tokens()).thenReturn(new TeslaFleetTokens(null, null, null));

        assertThatThrownBy(service::accessToken).isInstanceOf(IllegalStateException.class);
    }
}
