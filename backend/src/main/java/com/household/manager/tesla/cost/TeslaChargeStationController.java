package com.household.manager.tesla.cost;

import com.household.manager.tesla.dto.TeslaChargeStationResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Charging station and price of a recorded Tesla charge. Reading is KIOSK via the generic GET rule, setting the
 * price falls to {@code anyRequest} → MEMBER (like the direct price on /charging).
 */
@RestController
@RequiredArgsConstructor
public class TeslaChargeStationController {

    private final TeslaChargeStationService service;

    /** {@code operator} {@code null}/blank keeps the stored one. */
    public record PriceRequest(Double pricePerKwh, String note, String operator) {
    }

    @GetMapping("/v1/tesla/charges/{chargeId}/station")
    public TeslaChargeStationResponse station(@PathVariable long chargeId) {
        return service.station(chargeId);
    }

    @PutMapping("/v1/tesla/charges/{chargeId}/price")
    public TeslaChargeStationResponse setPrice(@PathVariable long chargeId, @RequestBody PriceRequest request) {
        return service.setPrice(chargeId, request.pricePerKwh(), request.note(), request.operator());
    }
}
