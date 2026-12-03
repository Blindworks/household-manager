package com.household.manager.tesla.navigation;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Saved places offered as destinations on the Tesla page: names only, KIOSK via the generic
 * GET rule (the full place list with coordinates and prices stays ADMIN under settings).
 */
@RestController
@RequiredArgsConstructor
public class TeslaNavigationController {

    private final TeslaNavigationService navigationService;
    private final TeslaAddressSearchService addressSearchService;

    public record DestinationPlace(long id, String name) {
    }

    @GetMapping("/v1/tesla/navigation/places")
    public List<DestinationPlace> places() {
        return navigationService.places().stream()
                .map(place -> new DestinationPlace(place.getId(), place.getName()))
                .toList();
    }

    /** Address suggestions while typing (KIOSK via the generic GET rule, no Tesla request). */
    @GetMapping("/v1/tesla/navigation/search")
    public List<AddressSuggestion> search(@RequestParam("q") String query) {
        return addressSearchService.search(query);
    }
}
