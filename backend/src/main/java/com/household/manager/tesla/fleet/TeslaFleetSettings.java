package com.household.manager.tesla.fleet;

/**
 * User settings of the direct Tesla connection (admin page).
 *
 * @param clientId          client id of the app at developer.tesla.com
 * @param clientSecret      client secret of that app; never sent to the frontend
 * @param region            Fleet API region of the account
 * @param appDomain         public domain of the household manager (allowed origin of the app,
 *                          serves the public key under {@code /.well-known/appspecific/})
 * @param telemetryHostname public host name the car streams telemetry to (DNS only, not proxied)
 * @param telemetryPort     public port of that host name (router forwards it to the telemetry container)
 */
public record TeslaFleetSettings(String clientId, String clientSecret, TeslaFleetRegion region,
                                 String appDomain, String telemetryHostname, int telemetryPort) {

    public boolean hasCredentials() {
        return clientId != null && clientSecret != null;
    }

    public boolean hasTelemetryHost() {
        return telemetryHostname != null;
    }

    /** Redirect URI registered with the Tesla app. */
    public String redirectUri() {
        return appDomain == null ? null : "https://" + appDomain + "/api/v1/tesla/settings/fleet/oauth/callback";
    }

    @Override
    public String toString() {
        return "TeslaFleetSettings[clientId=" + clientId + ", secret=" + (clientSecret == null ? "-" : "***")
                + ", region=" + region + ", appDomain=" + appDomain + ", telemetry=" + telemetryHostname
                + ":" + telemetryPort + "]";
    }
}
