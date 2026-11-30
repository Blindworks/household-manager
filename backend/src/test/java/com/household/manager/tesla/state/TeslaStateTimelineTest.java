package com.household.manager.tesla.state;

import com.household.manager.model.entity.TeslaStatePoint;
import com.household.manager.tesla.dto.TeslaStatesResponse;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import static com.household.manager.tesla.state.TeslaVehicleStateKind.ASLEEP;
import static com.household.manager.tesla.state.TeslaVehicleStateKind.DRIVING;
import static com.household.manager.tesla.state.TeslaVehicleStateKind.ONLINE;
import static com.household.manager.tesla.state.TeslaVehicleStateKind.UNKNOWN;
import static org.assertj.core.api.Assertions.assertThat;

class TeslaStateTimelineTest {

    private static final LocalDateTime FROM = LocalDateTime.of(2026, 11, 30, 0, 0);
    private static final LocalDateTime TO = FROM.plusHours(2);
    private static final Duration GAP = Duration.ofMinutes(35);

    @Test
    void mergesReadsOfTheSameStateAndFillsTheWindow() {
        List<TeslaStatesResponse.Segment> segments = TeslaStateTimeline.build(List.of(
                point(-10, ONLINE), point(15, ONLINE), point(30, DRIVING), point(45, ASLEEP), point(60, ASLEEP),
                point(75, ASLEEP), point(90, ASLEEP), point(105, ASLEEP)), FROM, TO, GAP);

        assertThat(segments).extracting(TeslaStatesResponse.Segment::kind).containsExactly(ONLINE, DRIVING, ASLEEP);
        assertThat(segments.get(0).startedAt()).isEqualTo(FROM);
        assertThat(segments.get(0).reads()).isEqualTo(1);
        assertThat(segments.get(2).endedAt()).isEqualTo(TO);
        assertThat(segments.stream().mapToLong(TeslaStatesResponse.Segment::minutes).sum()).isEqualTo(120);
    }

    @Test
    void aStretchWithoutReadsIsUnknownNotTheLastState() {
        List<TeslaStatesResponse.Segment> segments = TeslaStateTimeline.build(List.of(
                point(0, ASLEEP), point(100, ONLINE)), FROM, TO, GAP);

        assertThat(segments).extracting(TeslaStatesResponse.Segment::kind).containsExactly(ASLEEP, UNKNOWN, ONLINE);
        assertThat(segments.get(0).endedAt()).isEqualTo(FROM.plusMinutes(35));
        assertThat(segments.get(1).endedAt()).isEqualTo(FROM.plusMinutes(100));
    }

    @Test
    void noReadsAtAllIsOneUnknownPiece() {
        List<TeslaStatesResponse.Segment> segments = TeslaStateTimeline.build(List.of(), FROM, TO, GAP);

        assertThat(segments).singleElement().satisfies(s -> {
            assertThat(s.kind()).isEqualTo(UNKNOWN);
            assertThat(s.minutes()).isEqualTo(120);
        });
    }

    @Test
    void aReadLongBeforeTheWindowDoesNotReachIntoIt() {
        List<TeslaStatesResponse.Segment> segments = TeslaStateTimeline.build(List.of(
                point(-60, ONLINE), point(10, DRIVING)), FROM, TO, GAP);

        assertThat(segments).extracting(TeslaStatesResponse.Segment::kind).containsExactly(UNKNOWN, DRIVING, UNKNOWN);
    }

    private static TeslaStatePoint point(int minutes, TeslaVehicleStateKind state) {
        return TeslaStatePoint.builder().vin("VIN").recordedAt(FROM.plusMinutes(minutes)).state(state).build();
    }
}
