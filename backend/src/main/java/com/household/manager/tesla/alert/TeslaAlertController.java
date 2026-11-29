package com.household.manager.tesla.alert;

import com.household.manager.audit.AuditService;
import com.household.manager.common.DeliveryResult;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Tesla alert settings (Admin → Tesla). ADMIN through the existing method-less
 * {@code /v1/tesla/settings/**} matcher in {@code SecurityConfig}.
 */
@RestController
@RequestMapping("/v1/tesla/settings/alerts")
@RequiredArgsConstructor
public class TeslaAlertController {

    private final TeslaAlertSettingsService settingsService;
    private final TeslaAlertService alertService;
    private final AuditService auditService;

    @GetMapping
    public AlertSettingsResponse get() {
        return toResponse(settingsService.current());
    }

    @PutMapping
    public AlertSettingsResponse update(@RequestBody AlertSettingsRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Einstellungen fehlen.");
        }
        Map<TeslaAlertType, TeslaAlertRule> rules = new EnumMap<>(TeslaAlertType.class);
        if (request.rules() != null) {
            for (RuleRequest rule : request.rules()) {
                if (rule == null || rule.type() == null) {
                    throw new IllegalArgumentException("Warnung ohne Typ.");
                }
                rules.put(rule.type(), new TeslaAlertRule(Boolean.TRUE.equals(rule.enabled()), rule.threshold(),
                        rule.option(), rule.time(), rule.lastDoneDate(), rule.lastDoneKm()));
            }
        }
        TeslaAlertSettings saved = settingsService.update(!Boolean.FALSE.equals(request.pushEnabled()),
                !Boolean.FALSE.equals(request.telegramEnabled()), rules);
        long enabled = saved.rules().values().stream().filter(TeslaAlertRule::enabled).count();
        auditService.record("tesla.alerts.update", enabled + " alerts on, push=" + saved.pushEnabled()
                + ", telegram=" + saved.telegramEnabled());
        return toResponse(saved);
    }

    @PostMapping("/test")
    public TestResponse test() {
        DeliveryResult result = alertService.sendTest();
        return new TestResponse(result.delivered(), result.failure());
    }

    private AlertSettingsResponse toResponse(TeslaAlertSettings settings) {
        List<RuleResponse> rules = Arrays.stream(TeslaAlertType.values()).map(type -> {
            TeslaAlertRule rule = settings.rule(type);
            return new RuleResponse(type, type.getGroup(), type.getLabel(), rule.enabled(),
                    type.getThresholdUnit(), rule.threshold(), type.getThresholdMin(), type.getThresholdMax(),
                    type.getThresholdStep(), type.getOptionLabel(), rule.option(), type.getDefaultTime() != null,
                    rule.time(), type.isMaintenance(), type.maintenanceByKm(), rule.lastDoneDate(), rule.lastDoneKm());
        }).toList();
        return new AlertSettingsResponse(settings.pushEnabled(), settings.telegramEnabled(),
                alertService.lastOdometerKm(), rules);
    }

    public record AlertSettingsRequest(Boolean pushEnabled, Boolean telegramEnabled, List<RuleRequest> rules) {
    }

    public record RuleRequest(TeslaAlertType type, Boolean enabled, Double threshold, Boolean option, String time,
                              LocalDate lastDoneDate, Double lastDoneKm) {
    }

    public record AlertSettingsResponse(boolean pushEnabled, boolean telegramEnabled, Double lastOdometerKm,
                                        List<RuleResponse> rules) {
    }

    public record RuleResponse(TeslaAlertType type, TeslaAlertGroup group, String label, boolean enabled,
                               String thresholdUnit, Double threshold, Double thresholdMin, Double thresholdMax,
                               Double thresholdStep, String optionLabel, Boolean option, boolean hasTime,
                               String time, boolean maintenance, boolean maintenanceByKm,
                               LocalDate lastDoneDate, Double lastDoneKm) {
    }

    public record TestResponse(boolean delivered, String problem) {
    }
}
