package com.household.manager.tesla;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;

import java.util.stream.Stream;

/**
 * Doors, frunk, trunk and windows of the car, {@code true} = open (a vented window counts as open).
 * Unknown values are {@code null}, never "closed".
 */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TeslaOpenings(
        Boolean driverFrontDoor,
        Boolean driverRearDoor,
        Boolean passengerFrontDoor,
        Boolean passengerRearDoor,
        Boolean frunk,
        Boolean trunk,
        Boolean driverFrontWindow,
        Boolean driverRearWindow,
        Boolean passengerFrontWindow,
        Boolean passengerRearWindow
) {

    /** True when at least one door is known to be open; {@code null} when no door state is known. */
    @JsonIgnore
    public Boolean anyDoorOpen() {
        return any(driverFrontDoor, driverRearDoor, passengerFrontDoor, passengerRearDoor);
    }

    /** True when at least one window is known to be open or vented; {@code null} when unknown. */
    @JsonIgnore
    public Boolean anyWindowOpen() {
        return any(driverFrontWindow, driverRearWindow, passengerFrontWindow, passengerRearWindow);
    }

    @JsonIgnore
    public boolean isEmpty() {
        return anyDoorOpen() == null && anyWindowOpen() == null && frunk == null && trunk == null;
    }

    private static Boolean any(Boolean... values) {
        if (Stream.of(values).allMatch(v -> v == null)) {
            return null;
        }
        return Stream.of(values).anyMatch(Boolean.TRUE::equals);
    }
}
