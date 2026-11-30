package com.household.manager.tesla.consumption;

import com.household.manager.model.entity.TeslaDrive;
import com.household.manager.repository.TeslaDriveRepository;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import com.household.manager.tesla.battery.TeslaBatteryHealthService;
import com.household.manager.tesla.dto.TeslaBatteryResponse;
import com.household.manager.tesla.dto.TeslaConsumptionResponse;
import com.household.manager.tesla.range.TeslaRealRangeCalculator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

/**
 * Consumption of the Tesla per day, week or month and by outside temperature, derived on read from the
 * recorded drives ({@code tesla_drive}) and the battery health (capacity, max range). No own table, no
 * Tesla request. The rule lives in {@link TeslaConsumptionCalculator}.
 */
@Service
@RequiredArgsConstructor
public class TeslaConsumptionService {

    public static final int DEFAULT_DAYS = 30;
    public static final int MAX_DAYS = 365;

    private final TeslaDriveRepository driveRepository;
    private final TeslaBatteryHealthService batteryHealthService;
    private final Clock clock;

    public TeslaConsumptionResponse consumption(TeslaVehicleSnapshot vehicle, int days, String group) {
        if (days < 1 || days > MAX_DAYS) {
            throw new IllegalArgumentException("Der Zeitraum muss zwischen 1 und 365 Tagen liegen.");
        }
        TeslaConsumptionCalculator.Group grouping = parseGroup(group);
        LocalDateTime from = LocalDate.now(clock).minusDays(days - 1L).atStartOfDay();
        String vin = vehicle == null ? null : vehicle.vin();
        List<TeslaDrive> drives = vin != null
                ? driveRepository.findByVinAndStartedAtGreaterThanEqualOrderByStartedAtDesc(vin, from)
                : driveRepository.findByStartedAtGreaterThanEqualOrderByStartedAtDesc(from);
        TeslaBatteryResponse battery = batteryHealthService.health(vin);
        Double capacity = battery.capacityKwh() != null ? battery.capacityKwh() : battery.originalCapacityKwh();
        String capacitySource = battery.capacityKwh() != null ? "ESTIMATED"
                : battery.originalCapacityKwh() != null ? "ORIGINAL" : null;
        Double ratedFull = TeslaRealRangeCalculator.ratedFullRange(battery.maxRangeKm(),
                vehicle == null ? null : vehicle.rangeKm(), vehicle == null ? null : vehicle.batteryLevel());

        TeslaConsumptionCalculator.Result r = TeslaConsumptionCalculator.calculate(drives, grouping, ratedFull, capacity);
        return new TeslaConsumptionResponse(days, grouping.name(), r.basis() == null ? null : r.basis().name(),
                capacity, capacitySource, r.drives(), r.drivesUsed(), r.distanceKm(), r.energyKwh(), r.whPerKm(),
                r.periods().stream().map(p -> new TeslaConsumptionResponse.Period(p.start(), p.drives(),
                        p.distanceKm(), p.energyKwh(), p.whPerKm(), p.outsideTemp())).toList(),
                r.temperatures().stream().map(b -> new TeslaConsumptionResponse.TemperatureBand(b.fromC(), b.toC(),
                        b.drives(), b.distanceKm(), b.whPerKm())).toList());
    }

    private static TeslaConsumptionCalculator.Group parseGroup(String group) {
        if (group == null || group.isBlank()) {
            return TeslaConsumptionCalculator.Group.DAY;
        }
        try {
            return TeslaConsumptionCalculator.Group.valueOf(group.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unbekannte Gruppierung: " + group + " (DAY, WEEK oder MONTH).");
        }
    }
}
