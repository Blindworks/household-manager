package com.household.manager.tesla;

import com.household.manager.tractive.GeoZone;

import java.time.Instant;

/**
 * Derives "parked since" from polled snapshots. Only place with this rule; state lives in memory.
 *
 * <ul>
 *   <li>Driving (gear D/R/N) ends the parking period.</li>
 *   <li>A parked snapshot after a driving one, or one that moved more than {@link #MOVED_METERS} from the
 *       last parked position (a drive between two polls), starts a new period at the snapshot time. With
 *       polling, the real start lies up to one poll interval earlier.</li>
 *   <li>The first parked snapshot after a restart starts a period flagged as "at least": the car may
 *       have been there much longer.</li>
 *   <li>Without a position nothing is tracked.</li>
 * </ul>
 */
final class TeslaParkingTracker {

    /** Larger jumps of a parked car mean it was driven between two polls (GPS noise stays below). */
    static final double MOVED_METERS = 200;

    private String vin;
    private Instant parkedSince;
    private boolean minimum;
    private Double parkedLatitude;
    private Double parkedLongitude;
    private boolean seenDriving;

    /** Feeds a new snapshot; {@code fallbackTime} is used when the snapshot carries no time. */
    void update(TeslaVehicleSnapshot snapshot, Instant fallbackTime) {
        if (vin != null && !vin.equalsIgnoreCase(snapshot.vin())) {
            reset();
        }
        vin = snapshot.vin();
        if (snapshot.isDriving()) {
            parkedSince = null;
            minimum = false;
            seenDriving = true;
            parkedLatitude = null;
            parkedLongitude = null;
            return;
        }
        Double lat = snapshot.latitude();
        Double lon = snapshot.longitude();
        if (lat == null || lon == null) {
            return;
        }
        Instant time = snapshot.measuredAt() != null ? snapshot.measuredAt() : fallbackTime;
        if (parkedSince == null) {
            parkedSince = time;
            minimum = !seenDriving;
        } else if (GeoZone.distanceMeters(parkedLatitude, parkedLongitude, lat, lon) > MOVED_METERS) {
            parkedSince = time;
            minimum = false;
        } else {
            return;
        }
        parkedLatitude = lat;
        parkedLongitude = lon;
    }

    Instant parkedSince() {
        return parkedSince;
    }

    boolean isMinimum() {
        return parkedSince != null && minimum;
    }

    private void reset() {
        parkedSince = null;
        minimum = false;
        parkedLatitude = null;
        parkedLongitude = null;
        seenDriving = false;
    }
}
