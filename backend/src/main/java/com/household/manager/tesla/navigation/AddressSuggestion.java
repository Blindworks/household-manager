package com.household.manager.tesla.navigation;

/** One address found while typing a destination: display label and position. */
public record AddressSuggestion(String label, double latitude, double longitude) {
}
