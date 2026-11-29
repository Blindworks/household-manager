package com.household.manager.tesla.alert;

/** One alert to deliver; {@code message} is a full German sentence. */
public record TeslaAlert(TeslaAlertType type, String message) {
}
