package com.household.manager.thermostat.dto;

import jakarta.validation.constraints.Size;

/** Body of {@code PUT /v1/thermostats/{id}/group}; {@code name} null or blank removes the group. */
public record GroupRequest(@Size(max = 60) String name) {
}
