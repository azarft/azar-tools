package kg.azar.gallerytotelegramzip.service;

import kg.azar.gallerytotelegramzip.domain.MediaItem;
import kg.azar.gallerytotelegramzip.domain.MediaType;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ExportService {
    private ExportService() {}

    private static final DateTimeFormatter RANGE_FMT = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    public static void exportGroups(Path targetRoot,
                                    MediaType type,
                                    List<GroupingPlanner.Group> groups,
                                    java.util.function.BiConsumer<Long, Long> progress,
                                    java.util.function.Consumer<String> log,
                                    java.util.function.BooleanSupplier canceled) throws IOException {

        String typeFolderName = switch (type) {
            case PHOTO -> "Фото";
            case VIDEO -> "Видео";
            case OTHER -> "Другие";
        };

        Path typeRoot = targetRoot.resolve(typeFolderName);
        Files.createDirectories(typeRoot);

        long totalFiles = groups.stream().mapToLong(g -> g.items().size()).sum();
        long done = 0;

        Map<String, Integer> nameCounters = new HashMap<>();

        for (GroupingPlanner.Group group : groups) {
            if (canceled != null && canceled.getAsBoolean()) {
                return;
            }

            String rangeName = makeRangeFolderName(group.minDate().orElse(null), group.maxDate().orElse(null), group.totalBytes());
            Path groupDir = typeRoot.resolve(rangeName);
            Files.createDirectories(groupDir);

            for (MediaItem item : group.items()) {
                if (canceled != null && canceled.getAsBoolean()) {
                    return;
                }

                Path dest = uniqueDestination(groupDir, item.sourcePath().getFileName().toString(), nameCounters);

                try {
                    Files.copy(item.sourcePath(), dest, StandardCopyOption.COPY_ATTRIBUTES);
                } catch (IOException e) {
                    // retry without COPY_ATTRIBUTES
                    Files.copy(item.sourcePath(), dest, StandardCopyOption.REPLACE_EXISTING);
                }

                done++;
                if (progress != null) {
                    progress.accept(done, totalFiles);
                }
                if (log != null && (done % 200 == 0)) {
                    log.accept("Скопировано: " + done + "/" + totalFiles + " (" + typeFolderName + ")");
                }
            }
        }

        if (log != null) {
            log.accept("Готово: " + done + " файлов в " + typeFolderName);
        }
    }

    private static Path uniqueDestination(Path dir, String fileName, Map<String, Integer> counters) {
        String base = fileName;
        String key = dir.toString() + "|" + base;

        int n = counters.getOrDefault(key, 0);
        if (n == 0) {
            counters.put(key, 1);
            return dir.resolve(base);
        }

        String name = base;
        String ext = "";
        int idx = base.lastIndexOf('.');
        if (idx > 0) {
            name = base.substring(0, idx);
            ext = base.substring(idx);
        }

        while (true) {
            String candidate = name + "_" + n + ext;
            Path p = dir.resolve(candidate);
            if (!Files.exists(p)) {
                counters.put(key, n + 1);
                return p;
            }
            n++;
        }
    }

    private static String makeRangeFolderName(LocalDate min, LocalDate max, long bytes) {
        String ds;
        if (min == null || max == null) {
            ds = "unknown-date";
        } else {
            ds = RANGE_FMT.format(min) + "-" + RANGE_FMT.format(max);
        }
        return ds + " (" + humanGb(bytes) + ")";
    }

    private static String humanGb(long bytes) {
        double gb = bytes / (1024.0 * 1024.0 * 1024.0);
        return String.format(java.util.Locale.US, "%.1fGB", gb);
    }
}
