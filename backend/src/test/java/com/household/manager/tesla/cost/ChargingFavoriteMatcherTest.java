package com.household.manager.tesla.cost;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ChargingFavoriteMatcherTest {

    private static final ChargingFavoriteMatcher.Favorite ALDI =
            new ChargingFavoriteMatcher.Favorite("1", "Aldi", 50.1900, 8.7360, 0.39, 150.0);
    private static final ChargingFavoriteMatcher.Favorite LIDL =
            new ChargingFavoriteMatcher.Favorite("2", "Lidl", 50.1905, 8.7360, null, null);

    private final ChargingFavoriteMatcher matcher = new ChargingFavoriteMatcher(List.of(ALDI, LIDL));

    @Test
    void nearestFavoriteWithinRadiusWins() {
        assertThat(matcher.at(50.19005, 8.7360)).contains(ALDI);
        assertThat(matcher.at(50.19045, 8.7360)).contains(LIDL);
    }

    @Test
    void nothingBeyondRadiusOrWithoutPosition() {
        assertThat(matcher.at(50.2000, 8.7360)).isEmpty();
        assertThat(matcher.at(null, 8.7360)).isEmpty();
    }
}
