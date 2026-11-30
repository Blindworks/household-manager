package com.household.manager.tesla.place;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TeslaPlaceMatcherTest {

    private static final TeslaPlaceMatcher.Place WORK =
            new TeslaPlaceMatcher.Place(1, "Arbeit", 50.1100, 8.6800, 200, 0.25);
    private static final TeslaPlaceMatcher.Place CAMPUS =
            new TeslaPlaceMatcher.Place(2, "Campus", 50.1110, 8.6800, 1000, null);

    @Test
    void positionInsideRadiusMatchesPlace() {
        TeslaPlaceMatcher matcher = new TeslaPlaceMatcher(List.of(WORK));

        assertThat(matcher.nameAt(50.1101, 8.6801)).isEqualTo("Arbeit");
    }

    @Test
    void positionOutsideAllPlacesHasNoName() {
        TeslaPlaceMatcher matcher = new TeslaPlaceMatcher(List.of(WORK));

        assertThat(matcher.nameAt(50.2, 8.7)).isNull();
    }

    @Test
    void overlappingPlacesPickNearestCenter() {
        TeslaPlaceMatcher matcher = new TeslaPlaceMatcher(List.of(CAMPUS, WORK));

        assertThat(matcher.nameAt(50.1100, 8.6800)).isEqualTo("Arbeit");
        assertThat(matcher.nameAt(50.1112, 8.6800)).isEqualTo("Campus");
    }

    @Test
    void unknownPositionHasNoPlace() {
        TeslaPlaceMatcher matcher = new TeslaPlaceMatcher(List.of(WORK));

        assertThat(matcher.at(null, 8.68)).isEmpty();
        assertThat(TeslaPlaceMatcher.EMPTY.nameAt(50.11, 8.68)).isNull();
    }
}
