package com.household.manager.tesla.dto;

import com.household.manager.tesla.TeslaCommand;
import jakarta.validation.constraints.NotNull;

/** {@code value}: charge limit in %, charging amps or schedule start in minutes after midnight; else omitted. */
public record TeslaCommandRequest(@NotNull TeslaCommand command, Integer value) {
}
