package com.household.manager.mcp;

import com.household.manager.thermostat.ThermostatDto;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Resolves a spoken room name to thermostats. An exact group name wins over an exact thermostat
 * name, then word beginnings count ("Wohnzimmer" finds "Wohnzimmer Fenster"). Several different
 * hits are an error that lists the names, never a guess. Every thermostat only on "alle".
 */
final class HeatingTargets {

    private static final Set<String> ALL = Set.of("alle", "ueberall", "all");

    private HeatingTargets() {
    }

    static List<ThermostatDto> resolve(List<ThermostatDto> thermostats, String room) {
        if (thermostats.isEmpty()) {
            throw new McpToolException("Es ist kein Thermostat eingerichtet.");
        }
        String query = normalize(room);
        if (query.isEmpty()) {
            throw new McpToolException("Welcher Raum? Möglich sind: " + names(thermostats) + " oder alle.");
        }
        if (ALL.contains(query)) {
            return thermostats;
        }
        Predicate<String> exact = query::equals;
        Predicate<String> wordStart = name -> (" " + name).contains(" " + query);

        for (List<ThermostatDto> hits : List.of(groupMembers(thermostats, exact), named(thermostats, exact))) {
            if (!hits.isEmpty()) {
                return requireOneTile(hits, room);
            }
        }
        List<ThermostatDto> groups = groupMembers(thermostats, wordStart);
        List<ThermostatDto> others = named(thermostats, wordStart).stream().filter(t -> !groups.contains(t)).toList();
        List<ThermostatDto> hits = Stream.concat(groups.stream(), others.stream()).toList();
        if (!hits.isEmpty()) {
            return requireOneTile(hits, room);
        }
        throw new McpToolException("Kein Thermostat für „" + room.trim() + "“. Möglich sind: "
                + names(thermostats) + " oder alle.");
    }

    /** Name without a leading "Thermostat", like on the tablet. */
    static String displayName(ThermostatDto thermostat) {
        String shortened = thermostat.name().replaceFirst("(?i)^\\s*thermostat\\b[\\s:\\-–]*", "").trim();
        return shortened.isEmpty() ? thermostat.name() : shortened;
    }

    static boolean isGrouped(ThermostatDto thermostat) {
        return thermostat.groupName() != null && !thermostat.groupName().isBlank();
    }

    private static List<ThermostatDto> groupMembers(List<ThermostatDto> thermostats, Predicate<String> rule) {
        return thermostats.stream().filter(t -> isGrouped(t) && rule.test(normalize(t.groupName()))).toList();
    }

    private static List<ThermostatDto> named(List<ThermostatDto> thermostats, Predicate<String> rule) {
        return thermostats.stream().filter(t -> rule.test(normalize(displayName(t)))).toList();
    }

    /** One thermostat, or several of one group; anything else is ambiguous. */
    private static List<ThermostatDto> requireOneTile(List<ThermostatDto> hits, String room) {
        boolean oneGroup = hits.stream().allMatch(HeatingTargets::isGrouped)
                && hits.stream().map(t -> normalize(t.groupName())).distinct().count() == 1;
        if (hits.size() == 1 || oneGroup) {
            return hits;
        }
        throw new McpToolException("„" + room.trim() + "“ ist nicht eindeutig. Gemeint sein kann: "
                + names(hits) + ".");
    }

    private static String names(List<ThermostatDto> thermostats) {
        return thermostats.stream()
                .flatMap(t -> isGrouped(t) ? Stream.of(t.groupName().trim(), displayName(t)) : Stream.of(displayName(t)))
                .distinct().collect(Collectors.joining(", "));
    }

    private static String normalize(String text) {
        return text == null ? "" : text.toLowerCase(Locale.GERMAN)
                .replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss")
                .replaceAll("[^a-z0-9]+", " ").trim();
    }
}
