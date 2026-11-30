package com.household.manager.tesla.software;

import com.household.manager.model.entity.TeslaSoftwareVersion;
import com.household.manager.repository.TeslaSoftwareVersionRepository;
import com.household.manager.tesla.TeslaVehicleRefreshedEvent;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import com.household.manager.tesla.dto.TeslaSoftwareResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Software version history of the Tesla. Uses only the regular {@code vehicle_data} poll (no extra
 * Tesla request): whenever a poll reports a version different from the last recorded one, a row is
 * stored in {@code tesla_software_version}. The first version ever seen is flagged as initial, its
 * install date is unknown. Recording never throws (the poll must not fail on it).
 */
@Service
@Slf4j
public class TeslaSoftwareService {

    private final TeslaSoftwareVersionRepository repository;
    private final Clock clock;
    /** Last recorded version per VIN; an empty string means "none recorded yet". Loaded lazily. */
    private final Map<String, String> lastVersion = new HashMap<>();

    public TeslaSoftwareService(TeslaSoftwareVersionRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @EventListener
    public void onRefreshed(TeslaVehicleRefreshedEvent event) {
        try {
            record(event.vehicle());
        } catch (Exception ex) {
            log.warn("Tesla software version not recorded: {}", ex.getMessage());
        }
    }

    private synchronized void record(TeslaVehicleSnapshot vehicle) {
        if (vehicle == null || vehicle.vin() == null || vehicle.softwareVersion() == null) {
            return;
        }
        String vin = vehicle.vin();
        String version = vehicle.softwareVersion();
        String last = lastVersion.get(vin);
        if (last == null) {
            last = repository.findTopByVinOrderBySeenAtDescIdDesc(vin)
                    .map(TeslaSoftwareVersion::getVersion).orElse("");
            lastVersion.put(vin, last);
        }
        if (version.equals(last)) {
            return;
        }
        repository.save(TeslaSoftwareVersion.builder()
                .vin(vin)
                .version(version)
                .previousVersion(last.isEmpty() ? null : last)
                .seenAt(local(clock.instant()))
                .initial(last.isEmpty())
                .build());
        lastVersion.put(vin, version);
        log.info("Tesla software version recorded: {} → {}", last.isEmpty() ? "-" : last, version);
    }

    /** Version history newest first, with the installed version and a pending update of {@code vehicle}. */
    public TeslaSoftwareResponse history(TeslaVehicleSnapshot vehicle) {
        String vin = vehicle == null ? null : vehicle.vin();
        List<TeslaSoftwareVersion> rows = vin != null
                ? repository.findByVinOrderBySeenAtDescIdDesc(vin)
                : repository.findAllByOrderBySeenAtDescIdDesc();
        LocalDateTime now = local(clock.instant());
        List<TeslaSoftwareResponse.Version> versions = new ArrayList<>(rows.size());
        LocalDateTime until = null;
        for (TeslaSoftwareVersion row : rows) {
            LocalDateTime end = until == null ? now : until;
            long days = Math.max(0, Duration.between(row.getSeenAt(), end).toDays());
            versions.add(new TeslaSoftwareResponse.Version(row.getId(), row.getVersion(), row.getPreviousVersion(),
                    row.getSeenAt(), row.isInitial(), until, days));
            until = row.getSeenAt();
        }
        String current = vehicle != null && vehicle.softwareVersion() != null
                ? vehicle.softwareVersion()
                : rows.isEmpty() ? null : rows.get(0).getVersion();
        TeslaSoftwareVersion newest = rows.isEmpty() ? null : rows.get(0);
        boolean newestIsCurrent = newest != null && newest.getVersion().equals(current);
        return new TeslaSoftwareResponse(current,
                newestIsCurrent ? newest.getSeenAt() : null,
                newestIsCurrent ? newest.isInitial() : null,
                vehicle == null ? null : vehicle.softwareUpdateVersion(),
                vehicle == null ? null : vehicle.softwareUpdateStatus(),
                versions);
    }

    private LocalDateTime local(Instant instant) {
        return LocalDateTime.ofInstant(instant, clock.getZone()).withNano(0);
    }
}
