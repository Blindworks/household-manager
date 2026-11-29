package com.household.manager.tesla.alert;

import com.household.manager.common.DeliveryResult;
import com.household.manager.entitystate.EntityDomain;
import com.household.manager.entitystate.EntitySource;
import com.household.manager.entitystate.EntityStateService;
import com.household.manager.entitystate.EntityStateUpdate;
import com.household.manager.push.PushNotificationService;
import com.household.manager.tesla.TeslaEntityMapper;
import com.household.manager.telegram.TelegramNotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Map;

/**
 * Delivers an alert: Web Push and Telegram as switched on the admin page, plus always the event
 * {@code event.tesla_<vin>_alert} (state = alert key in lower case, e.g. {@code battery_below})
 * so flows can add Alexa announcements or anything else. Never throws.
 */
@Component
@RequiredArgsConstructor
public class TeslaAlertNotifier {

    private final PushNotificationService pushService;
    private final TelegramNotificationService telegramService;
    private final EntityStateService entityStateService;

    public DeliveryResult deliver(TeslaAlertSettings settings, String vin, String name, TeslaAlert alert) {
        String title = name == null || name.isBlank() ? "Tesla" : name;
        DeliveryResult result = DeliveryResult.ok();
        if (settings.pushEnabled()) {
            result = result.and(pushService.sendToAll(title, alert.message()));
        }
        if (settings.telegramEnabled()) {
            result = result.and(telegramService.sendToAllowedChats(title + ": " + alert.message()));
        }
        if (vin != null && alert.type() != null) {
            entityStateService.reportEvent(EntityStateUpdate.builder()
                    .entityId(TeslaEntityMapper.entityId(EntityDomain.EVENT, vin, "alert"))
                    .domain(EntityDomain.EVENT)
                    .source(EntitySource.TESLA)
                    .sourceRef(vin)
                    .friendlyName(title + " Warnung")
                    .state(alert.type().name().toLowerCase(Locale.ROOT))
                    .attributes(Map.of("message", alert.message(), "alert", alert.type().getLabel()))
                    .build());
        }
        return result;
    }
}
