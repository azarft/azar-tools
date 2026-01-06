package kg.azar.gallerytotelegramzip.service;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Optional;

public final class XmpDateParser {
    private XmpDateParser() {}

    public static Optional<LocalDateTime> tryParse(String value) {
        if (value == null || value.isBlank()) return Optional.empty();

        // Most common: 2024-01-05T12:34:56Z or 2024-01-05T12:34:56+03:00
        try {
            return Optional.of(OffsetDateTime.parse(value).toLocalDateTime());
        } catch (DateTimeParseException ignored) {
        }

        // Sometimes: 2024-01-05T12:34:56
        try {
            return Optional.of(LocalDateTime.parse(value));
        } catch (DateTimeParseException ignored) {
        }

        return Optional.empty();
    }
}

