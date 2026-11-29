package com.household.manager.tesla.alert;

import java.util.Map;

/** All alert settings: delivery channels and one rule per {@link TeslaAlertType} (always complete). */
public record TeslaAlertSettings(boolean pushEnabled, boolean telegramEnabled,
                                 Map<TeslaAlertType, TeslaAlertRule> rules) {

    public TeslaAlertRule rule(TeslaAlertType type) {
        TeslaAlertRule rule = rules.get(type);
        return rule != null ? rule : type.defaultRule();
    }

    public boolean enabled(TeslaAlertType type) {
        return rule(type).enabled();
    }

    public double threshold(TeslaAlertType type) {
        Double value = rule(type).threshold();
        return value != null ? value : type.getDefaultThreshold();
    }

    public boolean option(TeslaAlertType type) {
        Boolean value = rule(type).option();
        return value != null ? value : type.isDefaultOption();
    }
}
