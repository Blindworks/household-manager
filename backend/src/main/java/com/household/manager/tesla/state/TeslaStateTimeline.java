package com.household.manager.tesla.state;

import com.household.manager.model.entity.TeslaStatePoint;
import com.household.manager.tesla.dto.TeslaStatesResponse;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * The only rule for the state timeline: a read's state lasts until the next read, but at most
 * {@code maxGap}; a longer stretch without a read is {@link TeslaVehicleStateKind#UNKNOWN}, so a
 * failed poll or a stopped backend never looks like hours of "asleep". Neighbouring pieces of the
 * same state are merged; the pieces always add up to the window.
 */
public final class TeslaStateTimeline {

    private TeslaStateTimeline() {
    }

    /**
     * @param points reads oldest first; may start with the last read before {@code from}
     */
    public static List<TeslaStatesResponse.Segment> build(List<TeslaStatePoint> points, LocalDateTime from,
                                                          LocalDateTime to, Duration maxGap) {
        List<TeslaStatesResponse.Segment> segments = new ArrayList<>();
        LocalDateTime cursor = from;
        for (int i = 0; i < points.size(); i++) {
            TeslaStatePoint point = points.get(i);
            LocalDateTime start = max(point.getRecordedAt(), from);
            LocalDateTime next = i + 1 < points.size() ? points.get(i + 1).getRecordedAt() : to;
            LocalDateTime end = min(min(next, point.getRecordedAt().plus(maxGap)), to);
            if (!start.isBefore(end)) {
                continue;
            }
            if (start.isAfter(cursor)) {
                add(segments, TeslaVehicleStateKind.UNKNOWN, cursor, start, 0);
            }
            add(segments, point.getState(), start, end, point.getRecordedAt().isBefore(from) ? 0 : 1);
            cursor = end;
        }
        if (cursor.isBefore(to)) {
            add(segments, TeslaVehicleStateKind.UNKNOWN, cursor, to, 0);
        }
        return segments;
    }

    private static void add(List<TeslaStatesResponse.Segment> segments, TeslaVehicleStateKind kind,
                            LocalDateTime start, LocalDateTime end, int reads) {
        if (!segments.isEmpty()) {
            TeslaStatesResponse.Segment last = segments.get(segments.size() - 1);
            if (last.kind() == kind && last.endedAt().equals(start)) {
                segments.set(segments.size() - 1, segment(kind, last.startedAt(), end, last.reads() + reads));
                return;
            }
        }
        segments.add(segment(kind, start, end, reads));
    }

    private static TeslaStatesResponse.Segment segment(TeslaVehicleStateKind kind, LocalDateTime start,
                                                       LocalDateTime end, int reads) {
        return new TeslaStatesResponse.Segment(kind, start, end,
                Math.round(Duration.between(start, end).toSeconds() / 60.0), reads);
    }

    private static LocalDateTime max(LocalDateTime a, LocalDateTime b) {
        return a.isAfter(b) ? a : b;
    }

    private static LocalDateTime min(LocalDateTime a, LocalDateTime b) {
        return a.isBefore(b) ? a : b;
    }
}
