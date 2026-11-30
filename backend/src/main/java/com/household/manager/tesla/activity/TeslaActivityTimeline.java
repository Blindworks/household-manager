package com.household.manager.tesla.activity;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The only rule for the activity timeline: recorded drives, charges and parking periods are
 * clipped to the window and laid out without overlap. Where items overlap, driving wins over
 * charging and charging over parking (a drive between two polls can sit inside a parking period);
 * the lower item keeps only the uncovered parts. Every uncovered stretch of the window becomes an
 * {@link TeslaActivityKind#UNKNOWN} piece, so the pieces always add up to the window.
 */
public final class TeslaActivityTimeline {

    private TeslaActivityTimeline() {
    }

    public static List<TeslaActivitySegment> build(List<TeslaActivitySegment> items, LocalDateTime from,
                                                   LocalDateTime to) {
        List<TeslaActivitySegment> placed = new ArrayList<>();
        items.stream()
                .filter(item -> item.kind() != TeslaActivityKind.UNKNOWN)
                .filter(item -> item.startedAt() != null && item.endedAt() != null)
                .sorted(Comparator.comparingInt((TeslaActivitySegment item) -> item.kind().ordinal())
                        .thenComparing(TeslaActivitySegment::startedAt))
                .forEach(item -> placed.addAll(uncovered(item, max(item.startedAt(), from),
                        min(item.endedAt(), to), placed)));
        placed.sort(Comparator.comparing(TeslaActivitySegment::startedAt));

        List<TeslaActivitySegment> timeline = new ArrayList<>();
        LocalDateTime cursor = from;
        for (TeslaActivitySegment piece : placed) {
            if (piece.startedAt().isAfter(cursor)) {
                timeline.add(TeslaActivitySegment.gap(cursor, piece.startedAt()));
            }
            timeline.add(piece);
            cursor = piece.endedAt();
        }
        if (cursor.isBefore(to)) {
            timeline.add(TeslaActivitySegment.gap(cursor, to));
        }
        return timeline;
    }

    /** The parts of {@code start … end} not yet covered by {@code placed}. */
    private static List<TeslaActivitySegment> uncovered(TeslaActivitySegment item, LocalDateTime start,
                                                        LocalDateTime end, List<TeslaActivitySegment> placed) {
        List<TeslaActivitySegment> pieces = new ArrayList<>();
        if (!start.isBefore(end)) {
            return pieces;
        }
        List<TeslaActivitySegment> blockers = placed.stream()
                .filter(p -> p.startedAt().isBefore(end) && p.endedAt().isAfter(start))
                .sorted(Comparator.comparing(TeslaActivitySegment::startedAt))
                .toList();
        LocalDateTime cursor = start;
        for (TeslaActivitySegment blocker : blockers) {
            if (blocker.startedAt().isAfter(cursor)) {
                pieces.add(item.between(cursor, blocker.startedAt()));
            }
            cursor = max(cursor, blocker.endedAt());
        }
        if (cursor.isBefore(end)) {
            pieces.add(item.between(cursor, end));
        }
        return pieces;
    }

    private static LocalDateTime max(LocalDateTime a, LocalDateTime b) {
        return a.isAfter(b) ? a : b;
    }

    private static LocalDateTime min(LocalDateTime a, LocalDateTime b) {
        return a.isBefore(b) ? a : b;
    }
}
