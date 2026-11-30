package com.household.manager.tesla.dto;

/** PUT /v1/tesla/settings/command-log. */
public record TeslaCommandLogSettingsRequest(Integer retentionDays) {
}
