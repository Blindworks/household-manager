package com.household.manager.tesla.battery;

import com.household.manager.model.entity.TeslaCharge;
import com.household.manager.repository.TeslaChargeRepository;
import com.household.manager.tesla.dto.TeslaBatteryResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Battery health of the Tesla, derived on read from the recorded charging sessions
 * ({@code tesla_charge}) and the original values from Admin → Tesla. No own table,
 * no Tesla request. The rule lives in {@link TeslaBatteryHealthCalculator}.
 */
@Service
@RequiredArgsConstructor
public class TeslaBatteryHealthService {

    private final TeslaChargeRepository chargeRepository;
    private final TeslaBatterySettingsService settingsService;

    public TeslaBatteryResponse health(String vin) {
        List<TeslaCharge> sessions = vin != null
                ? chargeRepository.findByVinOrderByStartedAtAsc(vin)
                : chargeRepository.findAllByOrderByStartedAtAsc();
        TeslaBatterySettingsService.Values original = settingsService.current();
        TeslaBatteryHealthCalculator.Result r = TeslaBatteryHealthCalculator.calculate(sessions,
                original.originalCapacityKwh(), original.originalMaxRangeKm());
        Double degradation = r.healthPercent() == null ? null
                : Math.round((100 - r.healthPercent()) * 10) / 10.0;
        List<TeslaBatteryResponse.Point> points = r.samples().stream()
                .map(s -> new TeslaBatteryResponse.Point(s.at(), s.odometerKm(), s.capacityKwh(), s.maxRangeKm()))
                .toList();
        return new TeslaBatteryResponse(r.sessions(), points.size(), r.energyChargedKwh(), r.capacityKwh(),
                original.originalCapacityKwh(), r.maxRangeKm(), original.originalMaxRangeKm(), r.healthPercent(),
                degradation, r.basis(), r.cycles(), points);
    }
}
