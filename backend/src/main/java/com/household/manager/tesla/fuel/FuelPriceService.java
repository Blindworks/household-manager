package com.household.manager.tesla.fuel;

import com.household.manager.model.entity.FuelPriceDay;
import com.household.manager.repository.FuelPriceDayRepository;
import com.household.manager.systemlog.SystemJobMonitor;
import com.household.manager.tesla.cost.TeslaCostSettingsService;
import com.household.manager.tractive.TractiveHomeSettings;
import com.household.manager.tractive.TractiveHomeSettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Live E10 price near home for the combustion comparison of the Tesla costs. Polls Tankerkönig every
 * {@code fuel.tankerkoenig.poll-ms} (30 min) around the household home (dog tracker home, like the sun and
 * the Tesla "at home" rule), keeps the latest quote in memory and averages the day's quotes into
 * {@code fuel_price_day}, so past drives are compared with the price of their day. Without an API key or home
 * the job is inactive and the manual fuel price from Admin → Tesla applies. Never throws from the tick.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class FuelPriceService {

    /** Used when no consumption is set: a petrol A-Class (W176/W177, A 180) in mixed real-world driving. */
    public static final double DEFAULT_CONSUMPTION_L_PER_100KM = 6.5;

    private final TankerkoenigClient client;
    private final FuelComparisonSettingsService settingsService;
    private final TeslaCostSettingsService costSettings;
    private final TractiveHomeSettingsService homeSettings;
    private final FuelPriceDayRepository repository;
    private final SystemJobMonitor jobMonitor;
    private final Clock clock;

    private volatile LiveQuote latest;

    /** Latest quote; {@code at} is when it was read. */
    public record LiveQuote(double median, double min, int stations, LocalDateTime at) {
    }

    public enum Source { E10_LIVE, MANUAL }

    /**
     * Everything the cost views need for the comparison. {@code pricePerLiter} is the current price (live E10,
     * else the manual price; {@code null} = none), {@code dailyPrices} the stored E10 day averages of the
     * requested range, {@code litersPer100Km} the consumption ({@code consumptionDefault} when not set).
     */
    public record Comparison(String carName, Double litersPer100Km, boolean consumptionDefault,
                             Double pricePerLiter, Source source, LocalDateTime priceAt, Integer stations,
                             Map<LocalDate, Double> dailyPrices) {

        /** Price of a day: its E10 average, else the current price. */
        public Double priceOn(LocalDate day) {
            Double daily = dailyPrices.get(day);
            return daily != null ? daily : pricePerLiter;
        }
    }

    @Scheduled(fixedDelayString = "${fuel.tankerkoenig.poll-ms:1800000}",
            initialDelayString = "${fuel.tankerkoenig.initial-delay-ms:120000}")
    public void poll() {
        try {
            String inactive = refresh();
            if (inactive != null) {
                jobMonitor.reportInactive(inactive);
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (Exception ex) {
            log.warn("E10 price read failed: {}", ex.getMessage());
            jobMonitor.reportFailure("E10-Preis nicht abrufbar: " + ex.getMessage());
        }
    }

    /** Reads a quote right away (after the settings changed); returns the error text or {@code null}. */
    public String refreshNow() {
        try {
            return refresh();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return "Abgebrochen";
        } catch (Exception ex) {
            log.warn("E10 price read failed: {}", ex.getMessage());
            return "E10-Preis nicht abrufbar: " + ex.getMessage();
        }
    }

    /** Reads and stores one quote; returns a reason when there is nothing to do. */
    String refresh() throws Exception {
        FuelComparisonSettingsService.Values settings = settingsService.current();
        if (!settings.apiKeyConfigured()) {
            return "Kein Tankerkönig-Schlüssel (Admin → Tesla)";
        }
        TractiveHomeSettings home = homeSettings.getSettings();
        if (home == null || !home.hasHomeCoordinates()) {
            return "Kein Zuhause hinterlegt";
        }
        List<TankerkoenigClient.Station> stations = client.e10Stations(home.homeLatitude(), home.homeLongitude(),
                settings.radiusKm(), settings.apiKey());
        Optional<E10PriceStats.Quote> quote = E10PriceStats.quote(stations);
        if (quote.isEmpty()) {
            throw new IllegalStateException("keine geöffnete Tankstelle mit E10-Preis im Umkreis");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        E10PriceStats.Quote q = quote.get();
        latest = new LiveQuote(q.median(), q.min(), q.stations(), now);
        store(q, now);
        return null;
    }

    private void store(E10PriceStats.Quote q, LocalDateTime now) {
        FuelPriceDay day = repository.findById(now.toLocalDate()).orElse(null);
        if (day == null) {
            day = FuelPriceDay.builder().priceDate(now.toLocalDate()).avgPrice(q.median()).minPrice(q.min())
                    .samples(1).stations(q.stations()).updatedAt(now).build();
        } else {
            int n = day.getSamples();
            day.setAvgPrice(E10PriceStats.round((day.getAvgPrice() * n + q.median()) / (n + 1)));
            day.setMinPrice(Math.min(day.getMinPrice(), q.min()));
            day.setSamples(n + 1);
            day.setStations(q.stations());
            day.setUpdatedAt(now);
        }
        repository.save(day);
    }

    /** Comparison data for drives between {@code from} and {@code to}; never throws. */
    public Comparison comparison(LocalDate from, LocalDate to) {
        FuelComparisonSettingsService.Values settings = settingsService.current();
        TeslaCostSettingsService.Values costs = costSettings.current();
        Double consumption = costs.fuelConsumptionLPer100Km();
        boolean consumptionDefault = consumption == null;
        Map<LocalDate, Double> daily = new HashMap<>();
        LiveQuote live = settings.apiKeyConfigured() ? latestQuote() : null;
        if (settings.apiKeyConfigured()) {
            try {
                repository.findByPriceDateBetweenOrderByPriceDateAsc(from, to)
                        .forEach(d -> daily.put(d.getPriceDate(), d.getAvgPrice()));
            } catch (Exception ex) {
                log.warn("Stored E10 prices not readable: {}", ex.getMessage());
            }
        }
        if (live != null) {
            return new Comparison(settings.carName(), consumptionDefault ? DEFAULT_CONSUMPTION_L_PER_100KM : consumption,
                    consumptionDefault, live.median(), Source.E10_LIVE, live.at(), live.stations(), daily);
        }
        return new Comparison(settings.carName(), consumptionDefault ? DEFAULT_CONSUMPTION_L_PER_100KM : consumption,
                consumptionDefault, costs.fuelPricePerLiter(), costs.fuelPricePerLiter() == null ? null : Source.MANUAL,
                null, null, daily);
    }

    /** The in-memory quote, after a restart the newest stored day until the next poll. */
    private LiveQuote latestQuote() {
        LiveQuote quote = latest;
        if (quote != null) {
            return quote;
        }
        try {
            return repository.findTopByOrderByPriceDateDesc()
                    .map(d -> new LiveQuote(d.getAvgPrice(), d.getMinPrice(), d.getStations(), d.getUpdatedAt()))
                    .orElse(null);
        } catch (Exception ex) {
            log.warn("Stored E10 price not readable: {}", ex.getMessage());
            return null;
        }
    }

    /** Admin view: the latest quote, {@code null} = none yet. */
    public LiveQuote latest() {
        return settingsService.current().apiKeyConfigured() ? latestQuote() : null;
    }
}
