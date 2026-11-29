package com.household.manager.tesla.fleet;

import java.time.Instant;

/** OAuth tokens of the connected Tesla account. Never leave the backend. */
public record TeslaFleetTokens(String accessToken, String refreshToken, Instant accessExpiresAt) {

    public boolean present() {
        return refreshToken != null;
    }

    @Override
    public String toString() {
        return "TeslaFleetTokens[access=" + (accessToken == null ? "-" : "***") + ", refresh="
                + (refreshToken == null ? "-" : "***") + ", expiresAt=" + accessExpiresAt + "]";
    }
}
