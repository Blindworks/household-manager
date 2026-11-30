package com.household.manager.tesla.sentry;

import java.time.Instant;

/**
 * A sentry period as the detector derived it from polled states.
 *
 * @param startedAt first poll that saw sentry mode on (the real start lies up to one poll earlier)
 * @param endedAt   first observation without sentry mode (poll with it off, asleep answer or a poll
 *                  after the car moved); the real end lies between {@code lastOn.at()} and this
 * @param start     values of the first poll with sentry mode on
 * @param lastOn    values of the last poll with sentry mode on; the battery use is measured up to here
 * @param polls     number of polls with sentry mode on
 * @param ongoing   {@code true} for the period still running (not stored)
 */
record TeslaDetectedSentry(String vin, Instant startedAt, Instant endedAt, TeslaSentryPoint start,
                           TeslaSentryPoint lastOn, int polls, boolean ongoing) {
}
