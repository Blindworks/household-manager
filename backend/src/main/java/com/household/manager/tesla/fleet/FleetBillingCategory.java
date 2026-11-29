package com.household.manager.tesla.fleet;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.math.BigDecimal;

/**
 * Tesla's pay-per-use categories with their list price per request in USD. This is the only
 * place with these prices; they are checked against the case study on
 * developer.tesla.com/docs/fleet-api/billing-and-limits (384 data requests, 4 commands and
 * 4 wakes cost $0.852). Tesla bills every request with a status below 500.
 */
@Getter
@RequiredArgsConstructor
public enum FleetBillingCategory {

    /** Device data: vehicle list, vehicle state, vehicle_data, telemetry config ($1 per 500). */
    DATA("Datenabrufe", new BigDecimal("0.002")),
    /** Signed vehicle commands ($1 per 1,000). */
    COMMAND("Befehle", new BigDecimal("0.001")),
    /** Waking the car ($1 per 50). */
    WAKE("Aufwecken", new BigDecimal("0.02"));

    /** Tesla grants this much per month for small applications. */
    public static final BigDecimal MONTHLY_CREDIT_USD = new BigDecimal("10");

    private final String label;
    private final BigDecimal pricePerRequestUsd;
}
