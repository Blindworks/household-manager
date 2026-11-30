package com.household.manager.tesla.nearby;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Reads Tesla's {@code nearby_charging_sites} answer (Fleet API and Tessie share the shape).
 * The only place that knows its field names: {@code superchargers} and
 * {@code destination_charging}, each with {@code name}, {@code location.lat/long},
 * {@code distance_miles}, and for Superchargers {@code available_stalls},
 * {@code total_stalls}, {@code site_closed}. Numbers may also come as numeric text. Field names
 * follow Tesla's docs and were never checked against a real response. Sites without a position
 * are dropped, never guessed.
 */
public final class TeslaNearbyChargingParser {

    static final double KM_PER_MILE = 1.609344;

    private TeslaNearbyChargingParser() {
    }

    /** Sites sorted by distance (unknown distance last); accepts the body with or without {@code response}. */
    public static List<TeslaChargingSite> parse(JsonNode body) {
        JsonNode root = body == null ? null : body.has("response") ? body.path("response") : body;
        List<TeslaChargingSite> sites = new ArrayList<>();
        if (root == null) {
            return sites;
        }
        read(root.path("superchargers"), TeslaChargingSite.Kind.SUPERCHARGER, sites);
        read(root.path("destination_charging"), TeslaChargingSite.Kind.DESTINATION, sites);
        sites.sort(Comparator.comparing(TeslaChargingSite::distanceKm,
                Comparator.nullsLast(Comparator.naturalOrder())));
        return sites;
    }

    private static void read(JsonNode items, TeslaChargingSite.Kind kind, List<TeslaChargingSite> into) {
        if (!items.isArray()) {
            return;
        }
        for (JsonNode item : items) {
            Double latitude = number(item.path("location").path("lat"));
            Double longitude = number(item.path("location").path("long"));
            if (latitude == null || longitude == null || Math.abs(latitude) > 90 || Math.abs(longitude) > 180) {
                continue;
            }
            String name = item.path("name").asText("").trim();
            Double miles = number(item.path("distance_miles"));
            boolean supercharger = kind == TeslaChargingSite.Kind.SUPERCHARGER;
            into.add(new TeslaChargingSite(
                    kind,
                    name.isEmpty() ? (supercharger ? "Supercharger" : "Ladestation") : name,
                    latitude,
                    longitude,
                    miles == null || miles < 0 ? null : Math.round(miles * KM_PER_MILE * 10) / 10.0,
                    supercharger ? count(item.path("available_stalls")) : null,
                    supercharger ? count(item.path("total_stalls")) : null,
                    item.path("site_closed").asBoolean(false)));
        }
    }

    private static Double number(JsonNode node) {
        Double value = null;
        if (node.isNumber()) {
            value = node.asDouble();
        } else if (node.isTextual()) {
            try {
                value = Double.parseDouble(node.asText().trim());
            } catch (NumberFormatException ex) {
                return null;
            }
        }
        return value != null && Double.isFinite(value) ? value : null;
    }

    private static Integer count(JsonNode node) {
        Double value = number(node);
        return value == null || value < 0 || value != Math.rint(value) ? null : value.intValue();
    }
}
