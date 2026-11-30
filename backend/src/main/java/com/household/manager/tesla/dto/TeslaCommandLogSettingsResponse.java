package com.household.manager.tesla.dto;

/** GET/PUT /v1/tesla/settings/command-log. */
public record TeslaCommandLogSettingsResponse(int retentionDays, int minRetentionDays, int maxRetentionDays) {
}
