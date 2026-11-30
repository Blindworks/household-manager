package com.household.manager.tesla.charge;

import java.time.Instant;
import java.util.List;

/**
 * A finished charging session as the detector derived it from polled states.
 *
 * @param startedAt      first poll that saw the car charging (the real start lies up to one poll earlier)
 * @param endedAt        first poll that no longer saw it charging, or the time it was found asleep
 * @param start          values at the start (the plugged-in poll before, if the car was already waiting there)
 * @param end            values at the end (the end poll while still plugged in, else the last charging poll)
 * @param energyAddedKwh highest {@code charge_energy_added} seen in the session
 * @param rangeAddedKm   highest {@code charge_miles_added_rated} seen, in km
 * @param maxPowerKw     highest charger power seen
 * @param fastCharger    {@code true} if any poll reported a DC fast charger, {@code null} if never reported
 * @param polls          number of polls that saw the car charging
 * @param curve          {@code [epochSecond, battery, powerKw]} per charging poll (battery/power may be null)
 */
record TeslaDetectedCharge(String vin, Instant startedAt, Instant endedAt, TeslaChargePoint start,
                           TeslaChargePoint end, Double energyAddedKwh, Double rangeAddedKm, Double maxPowerKw,
                           Boolean fastCharger, int polls, List<Number[]> curve) {
}
