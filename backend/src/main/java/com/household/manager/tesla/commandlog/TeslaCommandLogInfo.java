package com.household.manager.tesla.commandlog;

import com.household.manager.tesla.TeslaCommand;
import com.household.manager.tesla.TeslaDestination;
import com.household.manager.tesla.climate.TeslaClimateCommand;

import java.util.Locale;

/**
 * What the command log shows for one command: technical name, German label and parameters.
 * The factories are the only place that turn commands into log text.
 */
public record TeslaCommandLogInfo(String command, String label, String params) {

    public static TeslaCommandLogInfo of(TeslaCommand command, Integer value) {
        return new TeslaCommandLogInfo(command.name().toLowerCase(Locale.ROOT), command.getLabel(),
                value == null ? null : formatValue(command, value));
    }

    public static TeslaCommandLogInfo of(TeslaClimateCommand command) {
        String detail = command.auditDetail();
        String name = command.action().name().toLowerCase(Locale.ROOT);
        String params = detail.startsWith(name) ? detail.substring(name.length()).trim() : detail;
        return new TeslaCommandLogInfo(name, command.action().getLabel(), params.isEmpty() ? null : params);
    }

    public static TeslaCommandLogInfo of(TeslaDestination destination) {
        return new TeslaCommandLogInfo("navigate", "Ziel senden", destination.label());
    }

    public static TeslaCommandLogInfo wakeUp() {
        return new TeslaCommandLogInfo("wake_up", "Aufwecken", null);
    }

    private static String formatValue(TeslaCommand command, int value) {
        return switch (command) {
            case SET_CHARGE_LIMIT -> value + " %";
            case SET_CHARGING_AMPS -> value + " A";
            case SET_SCHEDULED_CHARGING -> String.format(Locale.ROOT, "%02d:%02d", value / 60, value % 60);
            default -> String.valueOf(value);
        };
    }
}
