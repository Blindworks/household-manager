package com.household.manager.tesla.range;

import com.household.manager.model.entity.TeslaDrive;
import com.household.manager.repository.TeslaDriveRepository;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import com.household.manager.tesla.battery.TeslaBatteryHealthService;
import com.household.manager.tesla.dto.TeslaBatteryResponse;
import com.household.manager.tesla.dto.TeslaRealRangeResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Real-world range of the Tesla, derived on read from the recorded drives ({@code tesla_drive}), the
 * current state in memory and the battery health (capacity, max range). No own table, no Tesla request.
 * The rule lives in {@link TeslaRealRangeCalculator}.
 */
@Service
@RequiredArgsConstructor
public class TeslaRealRangeService {

    public static final double MIN_BASIS_KM = 50;
    public static final double MAX_BASIS_KM = 100_000;

    private final TeslaDriveRepository driveRepository;
    private final TeslaBatteryHealthService batteryHealthService;

    public TeslaRealRangeResponse realRange(TeslaVehicleSnapshot vehicle, Double basisKm) {
        if (basisKm != null && !(Double.isFinite(basisKm) && basisKm >= MIN_BASIS_KM && basisKm <= MAX_BASIS_KM)) {
            throw new IllegalArgumentException("Die Basis muss zwischen 50 und 100000 km liegen.");
        }
        String vin = vehicle == null ? null : vehicle.vin();
        List<TeslaDrive> drives = vin != null
                ? driveRepository.findByVinOrderByStartedAtAsc(vin)
                : driveRepository.findAllByOrderByStartedAtAsc();
        TeslaBatteryResponse battery = batteryHealthService.health(vin);
        Double capacity = battery.capacityKwh() != null ? battery.capacityKwh() : battery.originalCapacityKwh();
        String capacitySource = battery.capacityKwh() != null ? "ESTIMATED"
                : battery.originalCapacityKwh() != null ? "ORIGINAL" : null;
        Double ratedRange = vehicle == null ? null : vehicle.rangeKm();
        Integer batteryLevel = vehicle == null ? null : vehicle.batteryLevel();

        TeslaRealRangeCalculator.Result r = TeslaRealRangeCalculator.calculate(drives, basisKm, ratedRange,
                batteryLevel, battery.maxRangeKm(), capacity);
        return new TeslaRealRangeResponse(drives.size(), r.drivesUsed(), r.distanceKm(), basisKm,
                r.efficiencyPercent(), batteryLevel, ratedRange, r.realRangeKm(), r.ratedFullRangeKm(),
                r.realFullRangeKm(), r.consumptionWhPerKm(), capacity, capacitySource);
    }
}
