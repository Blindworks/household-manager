package com.household.manager.tesla.activity;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static com.household.manager.tesla.activity.TeslaActivityKind.CHARGING;
import static com.household.manager.tesla.activity.TeslaActivityKind.DRIVING;
import static com.household.manager.tesla.activity.TeslaActivityKind.PARKED;
import static com.household.manager.tesla.activity.TeslaActivityKind.UNKNOWN;
import static org.assertj.core.api.Assertions.assertThat;

class TeslaActivityTimelineTest {

    private static final LocalDateTime FROM = LocalDateTime.of(2026, 11, 30, 0, 0);
    private static final LocalDateTime TO = FROM.plusHours(10);

    @Test
    void anEmptyWindowIsOneUnknownPiece() {
        List<TeslaActivitySegment> timeline = TeslaActivityTimeline.build(List.of(), FROM, TO);

        assertThat(timeline).extracting(TeslaActivitySegment::kind).containsExactly(UNKNOWN);
        assertThat(timeline.get(0).startedAt()).isEqualTo(FROM);
        assertThat(timeline.get(0).endedAt()).isEqualTo(TO);
    }

    @Test
    void clipsToTheWindowAndFillsGaps() {
        List<TeslaActivitySegment> timeline = TeslaActivityTimeline.build(List.of(
                item(PARKED, -2, 3),
                item(DRIVING, 4, 5)), FROM, TO);

        assertThat(timeline).extracting(TeslaActivitySegment::kind)
                .containsExactly(PARKED, UNKNOWN, DRIVING, UNKNOWN);
        assertThat(timeline.get(0).startedAt()).isEqualTo(FROM);
        assertThat(timeline.get(0).endedAt()).isEqualTo(at(3));
        assertThat(timeline.get(3).endedAt()).isEqualTo(TO);
    }

    @Test
    void aDriveInsideAParkingPeriodSplitsIt() {
        List<TeslaActivitySegment> timeline = TeslaActivityTimeline.build(List.of(
                item(PARKED, 0, 10),
                item(DRIVING, 4, 5)), FROM, TO);

        assertThat(timeline).extracting(TeslaActivitySegment::kind).containsExactly(PARKED, DRIVING, PARKED);
        assertThat(timeline.get(0).endedAt()).isEqualTo(at(4));
        assertThat(timeline.get(2).startedAt()).isEqualTo(at(5));
    }

    @Test
    void chargingWinsOverParkingAndDrivingOverCharging() {
        List<TeslaActivitySegment> timeline = TeslaActivityTimeline.build(List.of(
                item(PARKED, 0, 3),
                item(CHARGING, 2, 6),
                item(DRIVING, 5, 7)), FROM, TO);

        assertThat(timeline).extracting(TeslaActivitySegment::kind)
                .containsExactly(PARKED, CHARGING, DRIVING, UNKNOWN);
        assertThat(timeline.get(0).endedAt()).isEqualTo(at(2));
        assertThat(timeline.get(1).endedAt()).isEqualTo(at(5));
    }

    @Test
    void itemsOutsideTheWindowAreDropped() {
        List<TeslaActivitySegment> timeline = TeslaActivityTimeline.build(List.of(item(DRIVING, -3, -1)), FROM, TO);

        assertThat(timeline).extracting(TeslaActivitySegment::kind).containsExactly(UNKNOWN);
    }

    private static TeslaActivitySegment item(TeslaActivityKind kind, int fromHour, int toHour) {
        return new TeslaActivitySegment(kind, 1L, at(fromHour), at(toHour), false, null, null, null, null, null);
    }

    private static LocalDateTime at(int hour) {
        return FROM.plusHours(hour);
    }
}
