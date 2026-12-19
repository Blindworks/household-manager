package com.household.manager.tesla.charge;

import com.household.manager.exception.ResourceNotFoundException;
import com.household.manager.model.entity.TeslaCharge;
import com.household.manager.model.entity.TeslaStatePoint;
import com.household.manager.repository.TeslaChargeRepository;
import com.household.manager.repository.TeslaStatePointRepository;
import com.household.manager.tesla.dto.TeslaChargeDetailResponse;
import com.household.manager.tesla.state.TeslaVehicleStateKind;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * Details of one recorded charging session, derived on read from the regular reads of the car during it
 * ({@code tesla_state_point}). No Tesla request. Sessions without stored reads use the charge curve stored
 * with the session (battery and power only).
 */
@Service
@RequiredArgsConstructor
public class TeslaChargeDetailService {

    /** Reads are stored at poll time; the session times are the car's measuring times. */
    private static final Duration WINDOW_MARGIN = Duration.ofMinutes(2);

    private final TeslaChargeRepository chargeRepository;
    private final TeslaStatePointRepository statePointRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public TeslaChargeDetailResponse detail(long id) {
        return detail(chargeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ladevorgang " + id + " nicht gefunden.")));
    }

    /** Details of a session row; also of the running session ({@code TeslaChargeService#running}), never saved. */
    public TeslaChargeDetailResponse detail(TeslaCharge charge) {
        List<TeslaStatePoint> points = statePointRepository
                .findByVinAndRecordedAtGreaterThanEqualAndRecordedAtLessThanEqualOrderByRecordedAtAscIdAsc(
                        charge.getVin(), charge.getStartedAt().minus(WINDOW_MARGIN),
                        charge.getEndedAt().plus(WINDOW_MARGIN));
        List<TeslaStatePoint> inside = points.stream()
                .filter(p -> p.getState() != TeslaVehicleStateKind.ASLEEP)
                .filter(p -> {
                    LocalDateTime at = time(p);
                    return !at.isBefore(charge.getStartedAt()) && !at.isAfter(charge.getEndedAt());
                })
                .toList();
        List<TeslaChargeDetailCalculator.Read> reads = inside.isEmpty()
                ? fromCurve(charge.getCurve())
                : inside.stream().map(this::read).toList();

        long minutes = Math.max(0, Duration.between(charge.getStartedAt(), charge.getEndedAt()).toMinutes());
        TeslaChargeDetailCalculator.Result ac = TeslaChargeDetailCalculator.ac(reads, charge.getFastCharger());
        return new TeslaChargeDetailResponse(charge.getId(),
                TeslaChargeDetailCalculator.averagePowerKw(charge.getEnergyAddedKwh(), minutes),
                TeslaChargeDetailCalculator.rangePerHourKm(charge.getRangeAddedKm(), minutes),
                ac.measuredInputKwh(), ac.efficiencyPercent(), ac.averageVoltage(), ac.averageCurrent(), ac.phases(),
                first(inside, TeslaStatePoint::getInsideTemp), last(inside, TeslaStatePoint::getInsideTemp),
                first(inside, TeslaStatePoint::getOutsideTemp), last(inside, TeslaStatePoint::getOutsideTemp),
                reads.stream().map(r -> new TeslaChargeDetailResponse.Sample(r.at(), r.batteryLevel(), r.powerKw(),
                        r.energyAddedKwh(), r.rangeKm(), r.voltage(), r.current())).toList());
    }

    private TeslaChargeDetailCalculator.Read read(TeslaStatePoint p) {
        JsonNode charge = chargeNode(p.getSnapshot());
        boolean charging = "Charging".equalsIgnoreCase(p.getChargingState())
                || "Starting".equalsIgnoreCase(p.getChargingState())
                || (p.getChargingState() == null && p.getState() == TeslaVehicleStateKind.CHARGING);
        return new TeslaChargeDetailCalculator.Read(time(p), charging, p.getBatteryLevel(), p.getChargerPowerKw(),
                number(charge, "energyAddedKwh"), p.getRangeKm(), integer(charge, "chargerVoltage"),
                integer(charge, "chargerActualCurrent"), integer(charge, "chargerPhases"));
    }

    /** The stored curve {@code [epochSecond, battery, powerKw]}; only charging polls were stored there. */
    List<TeslaChargeDetailCalculator.Read> fromCurve(String curve) {
        List<TeslaChargeDetailCalculator.Read> reads = new ArrayList<>();
        if (curve == null || curve.isBlank()) {
            return reads;
        }
        try {
            for (JsonNode entry : objectMapper.readTree(curve)) {
                if (!entry.isArray() || entry.size() < 3 || !entry.get(0).isNumber()) {
                    continue;
                }
                LocalDateTime at = LocalDateTime.ofInstant(Instant.ofEpochSecond(entry.get(0).asLong()), clock.getZone());
                Integer battery = entry.get(1).isNumber() ? entry.get(1).asInt() : null;
                Double power = entry.get(2).isNumber() ? entry.get(2).asDouble() : null;
                reads.add(new TeslaChargeDetailCalculator.Read(at, true, battery, power, null, null, null, null, null));
            }
        } catch (JacksonException ex) {
            return List.of();
        }
        return reads;
    }

    private static LocalDateTime time(TeslaStatePoint p) {
        return p.getMeasuredAt() != null ? p.getMeasuredAt() : p.getRecordedAt();
    }

    private JsonNode chargeNode(String snapshot) {
        if (snapshot == null || snapshot.isBlank()) {
            return null;
        }
        try {
            JsonNode node = objectMapper.readTree(snapshot).get("charge");
            return node != null && node.isObject() ? node : null;
        } catch (JacksonException ex) {
            return null;
        }
    }

    private static Double number(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value != null && value.isNumber() ? value.asDouble() : null;
    }

    private static Integer integer(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value != null && value.isNumber() ? value.asInt() : null;
    }

    private static <T> T first(List<TeslaStatePoint> points, Function<TeslaStatePoint, T> value) {
        return points.stream().map(value).filter(Objects::nonNull).findFirst().orElse(null);
    }

    private static <T> T last(List<TeslaStatePoint> points, Function<TeslaStatePoint, T> value) {
        T result = null;
        for (TeslaStatePoint p : points) {
            T v = value.apply(p);
            if (v != null) {
                result = v;
            }
        }
        return result;
    }
}
