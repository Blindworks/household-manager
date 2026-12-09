package com.household.manager.tesla.drive;

import com.household.manager.exception.ResourceNotFoundException;
import com.household.manager.model.entity.TeslaDrive;
import com.household.manager.model.entity.TeslaStatePoint;
import com.household.manager.repository.TeslaDriveRepository;
import com.household.manager.repository.TeslaStatePointRepository;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import com.household.manager.tesla.consumption.TeslaConsumptionService;
import com.household.manager.tesla.dto.TeslaDriveAddressesResponse;
import com.household.manager.tesla.dto.TeslaDriveDetailResponse;
import com.household.manager.tesla.dto.TeslaDrivesResponse;
import com.household.manager.tesla.place.TeslaPlaceMatcher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Function;

/**
 * Details of one recorded drive, derived on read: the stored drive, the regular reads of the car during
 * it ({@code tesla_state_point}), its energy by the consumption rule; the street addresses at start and
 * end come from a separate call. No Tesla request.
 */
@Service
@RequiredArgsConstructor
public class TeslaDriveDetailService {

    private final TeslaDriveRepository driveRepository;
    private final TeslaStatePointRepository statePointRepository;
    private final TeslaDriveService driveService;
    private final TeslaConsumptionService consumptionService;
    private final TeslaDriveAddressService addressService;

    public TeslaDriveDetailResponse detail(long id, TeslaVehicleSnapshot vehicle, TeslaPlaceMatcher places) {
        TeslaDrive drive = driveRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Fahrt " + id + " nicht gefunden."));
        TeslaDrivesResponse.Drive dto = driveService.toDto(drive).named(places);
        List<TeslaStatePoint> points = statePointRepository
                .findByVinAndRecordedAtGreaterThanEqualAndRecordedAtLessThanEqualOrderByRecordedAtAscIdAsc(
                        drive.getVin(), drive.getStartedAt(), drive.getEndedAt());
        List<TeslaDriveDetailResponse.Sample> samples = points.stream().map(TeslaDriveDetailService::sample).toList();
        TeslaConsumptionService.DriveEnergy energy = consumptionService.driveEnergy(drive, vehicle);
        long minutes = Duration.between(drive.getStartedAt(), drive.getEndedAt()).toMinutes();

        return new TeslaDriveDetailResponse(dto, minutes,
                averageSpeed(drive, minutes),
                energy.energyKwh(), energy.whPerKm(), energy.basis(),
                efficiency(dto),
                drive.getStartRangeKm(), drive.getEndRangeKm(),
                first(points, TeslaStatePoint::getInsideTemp), last(points, TeslaStatePoint::getInsideTemp),
                first(points, TeslaStatePoint::getOutsideTemp), last(points, TeslaStatePoint::getOutsideTemp),
                climateOn(points),
                samples);
    }

    /**
     * Street addresses at start and end, asked separately so the details never wait for the geocoder.
     * Both lookups run at the same time.
     */
    public TeslaDriveAddressesResponse addresses(long id) {
        TeslaDrive drive = driveRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Fahrt " + id + " nicht gefunden."));
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<String> start = executor.submit(
                    () -> addressService.addressAt(drive.getStartLatitude(), drive.getStartLongitude()));
            Future<String> end = executor.submit(
                    () -> addressService.addressAt(drive.getEndLatitude(), drive.getEndLongitude()));
            return new TeslaDriveAddressesResponse(result(start), result(end));
        }
    }

    private static String result(Future<String> future) {
        try {
            return future.get();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return null;
        } catch (ExecutionException ex) {
            return null;
        }
    }

    /** Only when a poll saw the car driving: a drive between two polls has no meaningful duration. */
    static Double averageSpeed(TeslaDrive drive, long minutes) {
        if (!drive.isObserved() || minutes < 1 || drive.getDistanceKm() == null || drive.getDistanceKm() <= 0) {
            return null;
        }
        return (double) Math.round(drive.getDistanceKm() * 60 / minutes);
    }

    static Double efficiency(TeslaDrivesResponse.Drive drive) {
        if (drive.rangeUsedKm() == null || drive.rangeUsedKm() <= 0 || drive.distanceKm() < 1) {
            return null;
        }
        return (double) Math.round(drive.distanceKm() / drive.rangeUsedKm() * 100);
    }

    private static Boolean climateOn(List<TeslaStatePoint> points) {
        if (points.stream().noneMatch(p -> p.getClimateOn() != null)) {
            return null;
        }
        return points.stream().anyMatch(p -> Boolean.TRUE.equals(p.getClimateOn()));
    }

    private static TeslaDriveDetailResponse.Sample sample(TeslaStatePoint p) {
        return new TeslaDriveDetailResponse.Sample(p.getRecordedAt(), p.getState().name(), p.getSpeedKmh(),
                p.getBatteryLevel(), p.getRangeKm(), p.getInsideTemp(), p.getOutsideTemp());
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
