package kg.azar.gallerytotelegramzip.domain;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Optional;

public record MediaItem(
        Path sourcePath,
        long sizeBytes,
        MediaType type,
        Optional<LocalDateTime> dateTime,
        DateSource dateSource
) {
}

