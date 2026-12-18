package com.household.manager.mcp;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Shared wording for the read-only tools: each answer is a few short German lines the
 * assistant can read out in the car. A failing part says so instead of breaking the answer.
 */
@Slf4j
final class McpReadTexts {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.GERMAN);
    private static final DateTimeFormatter DAY_TIME =
            DateTimeFormatter.ofPattern("EEEE, dd.MM. 'um' HH:mm", Locale.GERMAN);

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE, dd.MM.", Locale.GERMAN);

    private McpReadTexts() {
    }

    static ObjectNode noArguments(ObjectMapper objectMapper) {
        ObjectNode schema = objectMapper.createObjectNode();
        schema.put("type", "object");
        schema.putObject("properties");
        return schema;
    }

    /** "17:46", "gestern 17:46" or "Montag, 15.12. um 17:46"; null stays null. */
    static String when(LocalDateTime time, LocalDate today) {
        if (time == null) {
            return null;
        }
        LocalDate day = time.toLocalDate();
        if (day.equals(today)) {
            return time.format(TIME);
        }
        if (day.equals(today.minusDays(1))) {
            return "gestern " + time.format(TIME);
        }
        if (day.equals(today.plusDays(1))) {
            return "morgen " + time.format(TIME);
        }
        return time.format(DAY_TIME);
    }

    /** "heute", "gestern" or "Freitag, 12.12.". */
    static String day(LocalDate day, LocalDate today) {
        if (day.equals(today)) {
            return "heute";
        }
        if (day.equals(today.minusDays(1))) {
            return "gestern";
        }
        return day.format(DAY);
    }

    /** German decimal with the given digits, e.g. "21,3"; null becomes "?". */
    static String number(BigDecimal value, int digits) {
        return value == null ? "?" : number(value.doubleValue(), digits);
    }

    static String number(double value, int digits) {
        return String.format(Locale.GERMAN, "%." + digits + "f", value);
    }

    /** One part of an answer; a failing source becomes "<title>: nicht abrufbar." */
    static String part(String title, Supplier<String> body) {
        try {
            return body.get();
        } catch (RuntimeException ex) {
            log.warn("MCP read part '{}' failed: {}", title, ex.toString());
            return title + ": nicht abrufbar.";
        }
    }

    /** Joins the non-blank parts line by line; a part may be null (nothing to say). */
    static String lines(String... parts) {
        return lines(java.util.Arrays.asList(parts));
    }

    static String lines(List<String> parts) {
        return parts.stream().filter(Objects::nonNull).filter(p -> !p.isBlank()).collect(Collectors.joining("\n"));
    }
}
