package com.household.manager.tesla.idle;

import java.time.Instant;

/**
 * A parking period ("idle") as the detector derived it from polled states.
 *
 * @param startedAt     first poll that saw the car parked (the real start lies up to one poll earlier)
 * @param endedAt       last poll that still saw the car parked or asleep (the real end lies up to one poll later)
 * @param start         values at the start
 * @param end           values of the last awake parked poll; the loss is measured up to {@code end.at()}
 * @param asleepSeconds time the car slept, estimated from the polls that found it asleep
 * @param pluggedIn     plugged in at any poll (then the loss is not pure phantom drain)
 * @param sentryUsed    sentry mode on at any poll
 * @param climateUsed   climate on at any poll
 * @param polls         number of awake parked polls
 * @param ongoing       {@code true} for the period still running (not stored)
 */
record TeslaDetectedIdle(String vin, Instant startedAt, Instant endedAt, TeslaIdlePoint start, TeslaIdlePoint end,
                         long asleepSeconds, boolean pluggedIn, boolean sentryUsed, boolean climateUsed, int polls,
                         boolean ongoing) {
}
