package com.household.manager.tesla.commandlog;

import com.household.manager.audit.AuditActor;
import com.household.manager.audit.AuditActorResolver;
import com.household.manager.model.entity.AuditActorType;
import com.household.manager.model.entity.Flow;
import com.household.manager.model.entity.TeslaCommandLogEntry;
import com.household.manager.repository.FlowRepository;
import com.household.manager.repository.TeslaCommandLogRepository;
import com.household.manager.tesla.TeslaSource;
import com.household.manager.tesla.dto.TeslaCommandLogResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Log of every command sent to the Tesla (Tessie or Fleet API), successful or not. Written by
 * {@code TeslaVehicleService} around the actual send, so it costs no extra Tesla request.
 * The origin (user, flow, Telegram …) is the audit actor of the calling thread; flow names are
 * resolved when reading, so renamed flows show their current name. Writing never throws.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TeslaCommandLogService {

    public static final int MIN_DAYS = 1;
    public static final int MAX_DAYS = 365;
    public static final int DEFAULT_DAYS = 30;
    public static final int MAX_LIMIT = 500;

    static final int MAX_ERROR_LENGTH = 500;
    static final int MAX_PARAMS_LENGTH = 300;
    static final int MAX_ACTOR_LENGTH = 100;
    static final int MAX_LABEL_LENGTH = 80;
    static final int MAX_COMMAND_LENGTH = 40;

    private final TeslaCommandLogRepository repository;
    private final AuditActorResolver actorResolver;
    private final FlowRepository flowRepository;
    private final TeslaCommandLogSettingsService settingsService;
    private final Clock clock;

    /**
     * Stores one sent command. {@code error} is {@code null} on success.
     *
     * @param startedAt when the command was handed to the source (for the duration)
     */
    public void record(TeslaCommandLogInfo info, String vin, TeslaSource source, Instant startedAt, String error) {
        try {
            AuditActor actor = actorResolver.currentActor();
            Instant now = clock.instant();
            Long duration = startedAt == null ? null : Duration.between(startedAt, now).toMillis();
            repository.save(TeslaCommandLogEntry.builder()
                    .executedAt(local(startedAt != null ? startedAt : now))
                    .vin(vin)
                    .source(source == null ? "?" : source.name())
                    .command(cut(info.command(), MAX_COMMAND_LENGTH))
                    .label(cut(info.label(), MAX_LABEL_LENGTH))
                    .params(cut(info.params(), MAX_PARAMS_LENGTH))
                    .actorType(actor.type())
                    .actor(cut(actor.name(), MAX_ACTOR_LENGTH))
                    .success(error == null)
                    .errorMessage(error == null ? null : cut(error.isBlank() ? "Unbekannter Fehler" : error, MAX_ERROR_LENGTH))
                    .durationMs(duration == null ? null : (int) Math.min(Integer.MAX_VALUE, Math.max(0, duration)))
                    .build());
        } catch (Exception ex) {
            log.warn("Tesla command not logged ({}): {}", info == null ? null : info.command(), ex.getMessage());
        }
    }

    /**
     * Commands of the last {@code days} days, newest first, at most {@code limit}.
     *
     * @throws IllegalArgumentException when {@code days} or {@code limit} are out of range (400)
     */
    public TeslaCommandLogResponse list(int days, boolean onlyFailed, int limit) {
        if (days < MIN_DAYS || days > MAX_DAYS) {
            throw new IllegalArgumentException("days muss zwischen " + MIN_DAYS + " und " + MAX_DAYS + " liegen.");
        }
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new IllegalArgumentException("limit muss zwischen 1 und " + MAX_LIMIT + " liegen.");
        }
        LocalDateTime from = local(clock.instant()).minusDays(days);
        PageRequest page = PageRequest.of(0, limit);
        List<TeslaCommandLogEntry> rows = onlyFailed
                ? repository.findBySuccessFalseAndExecutedAtGreaterThanEqualOrderByExecutedAtDescIdDesc(from, page)
                : repository.findByExecutedAtGreaterThanEqualOrderByExecutedAtDescIdDesc(from, page);
        long total = repository.countByExecutedAtGreaterThanEqual(from);
        long failed = repository.countBySuccessFalseAndExecutedAtGreaterThanEqual(from);
        Map<Long, String> flowNames = flowNames(rows);
        List<TeslaCommandLogResponse.Entry> entries = rows.stream().map(row -> {
            Origin origin = origin(row.getActorType(), row.getActor(), flowNames);
            return new TeslaCommandLogResponse.Entry(row.getId(), row.getExecutedAt(), row.getVin(), row.getSource(),
                    row.getCommand(), row.getLabel(), row.getParams(), origin.kind(), origin.label(),
                    row.isSuccess(), row.getErrorMessage(), row.getDurationMs());
        }).toList();
        return new TeslaCommandLogResponse(days, total, failed, entries);
    }

    /** Deletes rows older than the retention from Admin → Tesla. */
    public int purgeOld() {
        int days = settingsService.retentionDays();
        return repository.deleteByExecutedAtBefore(local(clock.instant()).minusDays(days));
    }

    /** Origin of a command: kind plus display text; the only mapping from audit actors. */
    static Origin origin(AuditActorType type, String actor, Map<Long, String> flowNames) {
        String name = actor == null ? "" : actor;
        if (type == AuditActorType.USER) {
            return new Origin("USER", name);
        }
        if (type == AuditActorType.SERVICE) {
            return new Origin("SERVICE", "API-Token " + name);
        }
        if (type == AuditActorType.TELEGRAM || name.startsWith("TELEGRAM:")) {
            return new Origin("TELEGRAM", "Telegram");
        }
        Long flowId = flowId(name);
        if (flowId != null) {
            String flow = flowNames.get(flowId);
            return new Origin("FLOW", flow != null ? "Flow „" + flow + "“" : "Flow " + flowId);
        }
        if ("AGENT".equals(name)) {
            return new Origin("AGENT", "Hausverstand");
        }
        return new Origin("SYSTEM", "System");
    }

    record Origin(String kind, String label) {
    }

    private Map<Long, String> flowNames(List<TeslaCommandLogEntry> rows) {
        List<Long> ids = rows.stream().map(r -> flowId(r.getActor())).filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        try {
            return flowRepository.findAllById(ids).stream()
                    .collect(Collectors.toMap(Flow::getId, Flow::getName, (a, b) -> a));
        } catch (Exception ex) {
            log.warn("Flow names for the Tesla command log not readable: {}", ex.getMessage());
            return Map.of();
        }
    }

    private static Long flowId(String actor) {
        if (actor == null || !actor.startsWith("FLOW:")) {
            return null;
        }
        try {
            return Long.parseLong(actor.substring("FLOW:".length()));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private LocalDateTime local(Instant instant) {
        return LocalDateTime.ofInstant(instant, clock.getZone()).withNano(0);
    }

    private static String cut(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
