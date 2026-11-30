package com.household.manager.tesla.cost;

import com.household.manager.audit.AuditService;
import com.household.manager.service.ApplicationSettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Electricity prices for the Tesla cost forecast (Admin → Tesla), stored in {@code application_settings},
 * category {@code TESLA_COST}. All prices are optional: without a home price the electricity price from the
 * utility prices applies, without a Supercharger or other price those sessions have no cost. Reading never
 * throws, an invalid stored value counts as unset (the loss falls back to its default).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TeslaCostSettingsService {

    static final String CATEGORY = "TESLA_COST";
    static final String KEY_HOME_PRICE = "home_price_per_kwh";
    static final String KEY_SUPERCHARGER_PRICE = "supercharger_price_per_kwh";
    static final String KEY_OTHER_PRICE = "other_price_per_kwh";
    static final String KEY_AC_LOSS = "ac_loss_percent";

    public static final double MIN_PRICE = 0;
    public static final double MAX_PRICE = 2;
    public static final double MIN_LOSS_PERCENT = 0;
    public static final double MAX_LOSS_PERCENT = 30;
    public static final double DEFAULT_LOSS_PERCENT = 10;

    private final ApplicationSettingsService applicationSettings;
    private final AuditService auditService;

    /** Prices in €/kWh, {@code null} = not set; loss in % of the energy added, surcharged on AC sessions. */
    public record Values(Double homePricePerKwh, Double superchargerPricePerKwh, Double otherPricePerKwh,
                         double acLossPercent) {
    }

    public Values current() {
        Map<String, String> values;
        try {
            values = applicationSettings.getSettingsByCategory(CATEGORY);
        } catch (Exception ex) {
            log.warn("Tesla cost settings not readable: {}", ex.getMessage());
            return new Values(null, null, null, DEFAULT_LOSS_PERCENT);
        }
        Double loss = parse(values.get(KEY_AC_LOSS), MIN_LOSS_PERCENT, MAX_LOSS_PERCENT);
        return new Values(parse(values.get(KEY_HOME_PRICE), MIN_PRICE, MAX_PRICE),
                parse(values.get(KEY_SUPERCHARGER_PRICE), MIN_PRICE, MAX_PRICE),
                parse(values.get(KEY_OTHER_PRICE), MIN_PRICE, MAX_PRICE),
                loss == null ? DEFAULT_LOSS_PERCENT : loss);
    }

    /** Saves all values; a {@code null} price clears it, a {@code null} loss resets it to the default. */
    public Values update(Double homePrice, Double superchargerPrice, Double otherPrice, Double acLossPercent) {
        String priceMessage = "Der Preis muss zwischen %.0f und %.0f €/kWh liegen.";
        check(homePrice, MIN_PRICE, MAX_PRICE, priceMessage);
        check(superchargerPrice, MIN_PRICE, MAX_PRICE, priceMessage);
        check(otherPrice, MIN_PRICE, MAX_PRICE, priceMessage);
        check(acLossPercent, MIN_LOSS_PERCENT, MAX_LOSS_PERCENT, "Die Ladeverluste müssen zwischen %.0f und %.0f %% liegen.");
        Map<String, String> values = new HashMap<>();
        values.put(KEY_HOME_PRICE, format(homePrice, 1000));
        values.put(KEY_SUPERCHARGER_PRICE, format(superchargerPrice, 1000));
        values.put(KEY_OTHER_PRICE, format(otherPrice, 1000));
        values.put(KEY_AC_LOSS, format(acLossPercent, 10));
        applicationSettings.saveSettings(CATEGORY, values);
        auditService.record("tesla.cost.settings.update",
                "home=" + dash(values.get(KEY_HOME_PRICE)) + " supercharger=" + dash(values.get(KEY_SUPERCHARGER_PRICE))
                        + " other=" + dash(values.get(KEY_OTHER_PRICE)) + " acLoss=" + dash(values.get(KEY_AC_LOSS)));
        return current();
    }

    private static String format(Double value, int scale) {
        return value == null ? "" : String.valueOf(Math.round(value * scale) / (double) scale);
    }

    private static String dash(String value) {
        return value.isEmpty() ? "-" : value;
    }

    private static void check(Double value, double min, double max, String message) {
        if (value != null && !(Double.isFinite(value) && value >= min && value <= max)) {
            throw new IllegalArgumentException(String.format(Locale.GERMANY, message, min, max));
        }
    }

    private static Double parse(String raw, double min, double max) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            double value = Double.parseDouble(raw.trim());
            if (Double.isFinite(value) && value >= min && value <= max) {
                return value;
            }
        } catch (NumberFormatException ignored) {
            // counts as unset
        }
        log.warn("Invalid Tesla cost setting '{}', ignored", raw);
        return null;
    }
}
