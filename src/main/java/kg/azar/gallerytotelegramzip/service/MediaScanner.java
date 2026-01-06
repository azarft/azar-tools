package kg.azar.gallerytotelegramzip.service;

import kg.azar.gallerytotelegramzip.domain.DateSource;
import kg.azar.gallerytotelegramzip.domain.MediaItem;
import kg.azar.gallerytotelegramzip.domain.MediaType;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class MediaScanner {
    private MediaScanner() {}

    public static List<MediaItem> scan(Path sourceRoot, java.util.function.Consumer<String> log) throws IOException {
        List<MediaItem> items = new ArrayList<>();

        Files.walkFileTree(sourceRoot, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                if (!attrs.isRegularFile()) {
                    return FileVisitResult.CONTINUE;
                }

                String name = file.getFileName().toString();
                MediaType type = MediaClassifier.classifyByExtension(name);
                long size = attrs.size();

                // put empty date for now; will be populated by extractor
                items.add(new MediaItem(file, size, type, Optional.empty(), DateSource.UNKNOWN));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFileFailed(Path file, IOException exc) {
                if (log != null) {
                    log.accept("Не могу прочитать: " + file + " (" + (exc != null ? exc.getMessage() : "") + ")");
                }
                return FileVisitResult.CONTINUE;
            }
        });

        return items;
    }

    public static Optional<LocalDateTime> fileMtime(Path path) {
        try {
            Instant i = Files.getLastModifiedTime(path).toInstant();
            return Optional.of(LocalDateTime.ofInstant(i, ZoneId.systemDefault()));
        } catch (Exception e) {
            return Optional.empty();
        }
    }
}

