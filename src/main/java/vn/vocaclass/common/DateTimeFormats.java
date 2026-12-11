package vn.vocaclass.common;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Date;

/** Converts database/API timestamps to UTC JSON values and readable local display strings. */
public final class DateTimeFormats {
    private static final DateTimeFormatter DISPLAY = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    private DateTimeFormats() { }

    /** Formats an instant using the operating system's current time zone. */
    public static String formatInstant(Object value) {
        Instant instant = toInstant(value);
        return instant == null ? fallback(value) : DISPLAY.format(instant.atZone(ZoneId.systemDefault()));
    }

    /** Formats a database DATETIME whose stored wall-clock value represents UTC. */
    public static String formatUtcWallClock(Object value) {
        LocalDateTime dateTime = toLocalDateTime(value);
        return dateTime == null ? formatInstant(value) : formatInstant(dateTime.toInstant(ZoneOffset.UTC));
    }

    /** Formats a database DATETIME stored in the database server's local time zone. */
    public static String formatLocalWallClock(Object value) {
        LocalDateTime dateTime = toLocalDateTime(value);
        return dateTime == null ? formatInstant(value) : DISPLAY.format(dateTime);
    }

    /** Makes JDBC date/time objects safe for Gson, including Connector/J LocalDateTime values. */
    public static Object jsonValue(Object value) {
        if (value instanceof Instant instant) return instant.toString();
        if (value instanceof Timestamp timestamp) return timestamp.toInstant().toString();
        if (value instanceof OffsetDateTime dateTime) return dateTime.toInstant().toString();
        if (value instanceof ZonedDateTime dateTime) return dateTime.toInstant().toString();
        if (value instanceof LocalDateTime dateTime) return dateTime.toInstant(ZoneOffset.UTC).toString();
        if (value instanceof LocalDate date) return date.toString();
        if (value instanceof Date date) return date.toInstant().toString();
        return value;
    }

    private static Instant toInstant(Object value) {
        if (value instanceof Instant instant) return instant;
        if (value instanceof Timestamp timestamp) return timestamp.toInstant();
        if (value instanceof OffsetDateTime dateTime) return dateTime.toInstant();
        if (value instanceof ZonedDateTime dateTime) return dateTime.toInstant();
        if (value instanceof LocalDateTime dateTime) return dateTime.toInstant(ZoneOffset.UTC);
        if (value instanceof Date date) return date.toInstant();
        if (value instanceof String text && !text.isBlank()) {
            try { return Instant.parse(text); } catch (RuntimeException ignored) { }
            try { return OffsetDateTime.parse(text).toInstant(); } catch (RuntimeException ignored) { }
            try { return ZonedDateTime.parse(text).toInstant(); } catch (RuntimeException ignored) { }
            try { return LocalDateTime.parse(text).toInstant(ZoneOffset.UTC); } catch (RuntimeException ignored) { }
        }
        return null;
    }

    private static LocalDateTime toLocalDateTime(Object value) {
        if (value instanceof LocalDateTime dateTime) return dateTime;
        if (value instanceof Timestamp timestamp) return timestamp.toLocalDateTime();
        if (value instanceof String text && !text.isBlank()) {
            try { return LocalDateTime.parse(text); } catch (RuntimeException ignored) { }
        }
        return null;
    }

    private static String fallback(Object value) {
        if (value == null) return "—";
        if (value instanceof LocalDate date) return date.toString();
        return value.toString();
    }
}
