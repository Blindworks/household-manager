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
 * Electricity prices for the Tesla cost forecast and charging cost statistics (Admin → Tesla), stored in
 * {@code application_settings}, category {@code TESLA_COST}. All prices are optional: without a home price the
 * electricity price from the utility prices applies, without a Supercharger or other price those sessions have
 * no cost. Fuel price and consumption of a comparable combustion car drive the savings; without both there is
 * no savings figure. Reading never throws, an invalid stored value counts as unset (the loss falls back to its
 * default).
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
    static final String KEY_DC_LOSS = "dc_loss_percent";
    static final String KEY_FUEL_PRICE = "fuel_price_per_liter";
    static final String KEY_FUEL_CONSUMPTION = "fuel_consumption_l_per_100km";

    public static final double MIN_PRICE = 0;
    public static final double MAX_PRICE = 2;
    public static final double MIN_LOSS_PERCENT = 0;
    public static final double MAX_LOSS_PERCENT = 30;
    public static final double DEFAULT_LOSS_PERCENT = 10;
    /**
     * The car reports the energy that reached the battery; a DC charger bills what it delivered, including the
     * conversion and cable losses and, in winter, the battery heating. A real EnBW session (2026-12-14) billed
     * 27 kWh for 23.9 kWh added (13 %).
     */
    public static final double DEFAULT_DC_LOSS_PERCENT = 12;
    public static final double MIN_FUEL_PRICE = 0.5;
    public static final double MAX_FUEL_PRICE = 5;
    public static final double MIN_FUEL_CONSUMPTION = 2;
    public static final double MAX_FUEL_CONSUMPTION = 30;

    private final ApplicationSettingsService applicationSettings;
    private final AuditService auditService;

    /**
     * Prices in €/kWh, {@code null} = not set; losses in % of the energy added, surcharged on AC and DC sessions; fuel
     * price in €/l and consumption in l/100 km of the combustion car to compare with, {@code null} = not set.
     */
    public record Values(Double homePricePerKwh, Double superchargerPricePerKwh, Double otherPricePerKwh,
                         double acLossPercent, double dcLossPercent, Double fuelPricePerLiter,
                         Double fuelConsumptionLPer100Km) {
    }

    public Values current() {
        Map<String, String> values;
        try {
            values = applicationSettings.getSettingsByCategory(CATEGORY);
        } catch (Exception ex) {
            log.warn("Tesla cost settings not readable: {}", ex.getMessage());
            return new Values(null, null, null, DEFAULT_LOSS_PERCENT, DEFAULT_DC_LOSS_PERCENT, null, null);
        }
        Double loss = parse(values.get(KEY_AC_LOSS), MIN_LOSS_PERCENT, MAX_LOSS_PERCENT);
        Double dcLoss = parse(values.get(KEY_DC_LOSS), MIN_LOSS_PERCENT, MAX_LOSS_PERCENT);
        return new Values(parse(values.get(KEY_HOME_PRICE), MIN_PRICE, MAX_PRICE),
                parse(values.get(KEY_SUPERCHARGER_PRICE), MIN_PRICE, MAX_PRICE),
                parse(values.get(KEY_OTHER_PRICE), MIN_PRICE, MAX_PRICE),
                loss == null ? DEFAULT_LOSS_PERCENT : loss,
                dcLoss == null ? DEFAULT_DC_LOSS_PERCENT : dcLoss,
                parse(values.get(KEY_FUEL_PRICE), MIN_FUEL_PRICE, MAX_FUEL_PRICE),
                parse(values.get(KEY_FUEL_CONSUMPTION), MIN_FUEL_CONSUMPTION, MAX_FUEL_CONSUMPTION));
    }

    /** Saves all values; a {@code null} value clears it, a {@code null} loss resets it to the default. */
    public Values update(Double homePrice, Double superchargerPrice, Double otherPrice, Double acLossPercent,
                         Double dcLossPercent, Double fuelPricePerLiter, Double fuelConsumptionLPer100Km) {
        String priceMessage = "Der Preis muss zwischen %.0f und %.0f €/kWh liegen.";
        check(homePrice, MIN_PRICE, MAX_PRICE, priceMessage);
        check(superchargerPrice, MIN_PRICE, MAX_PRICE, priceMessage);
        check(otherPrice, MIN_PRICE, MAX_PRICE, priceMessage);
        check(acLossPercent, MIN_LOSS_PERCENT, MAX_LOSS_PERCENT, "Die Ladeverluste müssen zwischen %.0f und %.0f %% liegen.");
        check(dcLossPercent, MIN_LOSS_PERCENT, MAX_LOSS_PERCENT, "Die Ladeverluste müssen zwischen %.0f und %.0f %% liegen.");
        check(fuelPricePerLiter, MIN_FUEL_PRICE, MAX_FUEL_PRICE, "Der Spritpreis muss zwischen %.1f und %.0f €/l liegen.");
        check(fuelConsumptionLPer100Km, MIN_FUEL_CONSUMPTION, MAX_FUEL_CONSUMPTION,
                "Der Verbrauch muss zwischen %.0f und %.0f l/100 km liegen.");
        Map<String, String> values = new HashMap<>();
        values.put(KEY_HOME_PRICE, format(homePrice, 1000));
        values.put(KEY_SUPERCHARGER_PRICE, format(superchargerPrice, 1000));
        values.put(KEY_OTHER_PRICE, format(otherPrice, 1000));
        values.put(KEY_AC_LOSS, format(acLossPercent, 10));
        values.put(KEY_DC_LOSS, format(dcLossPercent, 10));
        values.put(KEY_FUEL_PRICE, format(fuelPricePerLiter, 1000));
        values.put(KEY_FUEL_CONSUMPTION, format(fuelConsumptionLPer100Km, 10));
        applicationSettings.saveSettings(CATEGORY, values);
        auditService.record("tesla.cost.settings.update",
                "home=" + dash(values.get(KEY_HOME_PRICE)) + " supercharger=" + dash(values.get(KEY_SUPERCHARGER_PRICE))
                        + " other=" + dash(values.get(KEY_OTHER_PRICE)) + " acLoss=" + dash(values.get(KEY_AC_LOSS))
                        + " dcLoss=" + dash(values.get(KEY_DC_LOSS))
                        + " fuel=" + dash(values.get(KEY_FUEL_PRICE)) + " fuelConsumption="
                        + dash(values.get(KEY_FUEL_CONSUMPTION)));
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
