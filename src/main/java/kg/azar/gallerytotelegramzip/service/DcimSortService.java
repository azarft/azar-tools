package kg.azar.gallerytotelegramzip.service;

import com.drew.imaging.ImageMetadataReader;
import com.drew.metadata.Directory;
import com.drew.metadata.Metadata;
import com.drew.metadata.exif.ExifSubIFDDirectory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Port of your DCIMSorter + VideoSorter + DCIMOthersOnly into clean service for UI.
 */
public final class DcimSortService {
    private DcimSortService() {}

    private static final Set<String> IMAGE_EXT = Set.of("jpg", "jpeg", "png", "heic", "heif", "tif", "tiff", "bmp", "webp", "gif");
    private static final Set<String> VIDEO_EXT = Set.of("mp4", "mov", "avi", "mkv", "m4v", "3gp", "webm");

    public enum Stage {
        SCAN, PHOTO, VIDEO, OTHER
    }

    private static String stageMsg(Stage stage, String msg) {
        return stage.name() + "|" + msg;
    }

    public static void sort(Path sourceRoot,
                            Path targetRoot,
                            SortOptions options,
                            java.util.function.BiConsumer<Double, String> progress,
                            java.util.function.Consumer<String> log,
                            java.util.function.BooleanSupplier canceled) throws IOException {

        if (!Files.isDirectory(sourceRoot)) {
            throw new IOException("Source не папка: " + sourceRoot);
        }
        Files.createDirectories(targetRoot);

        if (targetRoot.normalize().startsWith(sourceRoot.normalize())) {
            throw new IOException("Папка назначения находится внутри папки-источника. Это запрещено.");
        }

        if (progress != null) progress.accept(0.02, stageMsg(Stage.SCAN, "Сканирование файлов…"));

        List<Path> allFiles;
        try (var stream = Files.walk(sourceRoot)) {
            allFiles = stream.filter(Files::isRegularFile).collect(Collectors.toList());
        }

        List<Path> images = new ArrayList<>();
        List<Path> videos = new ArrayList<>();
        List<Path> others = new ArrayList<>();

        for (Path p : allFiles) {
            if (canceled != null && canceled.getAsBoolean()) return;

            String ext = extension(p.getFileName().toString());
            if (IMAGE_EXT.contains(ext)) {
                images.add(p);
            } else if (VIDEO_EXT.contains(ext)) {
                videos.add(p);
            } else {
                others.add(p);
            }
        }

        if (log != null) {
            log.accept("Найдено: фото=" + images.size() + ", видео=" + videos.size() + ", другие=" + others.size());
        }

        if (progress != null) progress.accept(0.10, stageMsg(Stage.PHOTO, "Сортировка фото…"));
        sortAndSplitPhoto(images, targetRoot.resolve("Фото"), options.maxFolderBytes(), progress, log, canceled, 0.10, 0.45);

        if (progress != null) progress.accept(0.50, stageMsg(Stage.VIDEO, "Сортировка видео…"));
        sortAndSplitVideo(videos, targetRoot.resolve("Видео"), options.maxFolderBytes(), progress, log, canceled, 0.50, 0.90);

        if (progress != null) progress.accept(0.92, stageMsg(Stage.OTHER, "Копирование других файлов…"));
        copyOthers(others, targetRoot.resolve("Другие"), options.maxFolderBytes(), progress, log, canceled);

        if (progress != null) progress.accept(1.0, stageMsg(Stage.OTHER, "Готово"));
    }

    // ---------- PHOTOS (DCIMSorter logic) ----------

    private static void sortAndSplitPhoto(List<Path> files,
                                          Path outputRoot,
                                          long maxFolderBytes,
                                          java.util.function.BiConsumer<Double, String> progress,
                                          java.util.function.Consumer<String> log,
                                          java.util.function.BooleanSupplier canceled,
                                          double pStart,
                                          double pEnd) throws IOException {

        if (files.isEmpty()) {
            if (log != null) log.accept("Фото: нечего сортировать");
            return;
        }

        Files.createDirectories(outputRoot);

        files.sort(Comparator.comparing(DcimSortService::getRealPhotoDate));

        long currentSize = 0;
        List<Path> batch = new ArrayList<>();
        LocalDate minDate = null;
        LocalDate maxDate = null;

        int processed = 0;

        for (Path p : files) {
            if (canceled != null && canceled.getAsBoolean()) return;

            long size = safeSize(p);
            LocalDate date = getRealPhotoDate(p).toLocalDate();

            if (minDate == null) minDate = date;
            if (maxDate == null) maxDate = date;
            minDate = minDate.isAfter(date) ? date : minDate;
            maxDate = maxDate.isBefore(date) ? date : maxDate;

            if (currentSize + size > maxFolderBytes && !batch.isEmpty()) {
                saveBatch(batch, minDate, maxDate, outputRoot);
                batch.clear();
                currentSize = 0;
                minDate = date;
                maxDate = date;
            }

            batch.add(p);
            currentSize += size;

            processed++;
            if (progress != null && processed % 200 == 0) {
                double t = processed / (double) files.size();
                progress.accept(pStart + (pEnd - pStart) * t, stageMsg(Stage.PHOTO, "Фото… " + processed + "/" + files.size()));
            }
        }

        if (!batch.isEmpty()) {
            saveBatch(batch, minDate, maxDate, outputRoot);
        }

        if (log != null) log.accept("Фото: готово");
    }

    private static LocalDateTime getRealPhotoDate(Path path) {
        try {
            LocalDateTime exif = readExifDate(path);
            if (exif != null) return exif;
        } catch (Exception ignored) {
        }

        return fileTimesFallback(path);
    }

    private static LocalDateTime readExifDate(Path file) {
        try {
            Metadata metadata = ImageMetadataReader.readMetadata(file.toFile());
            ExifSubIFDDirectory dir = metadata.getFirstDirectoryOfType(ExifSubIFDDirectory.class);

            if (dir != null && dir.getDateOriginal() != null) {
                Instant instant = dir.getDateOriginal().toInstant();
                return LocalDateTime.ofInstant(instant, ZoneId.systemDefault());
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    // ---------- VIDEO (VideoSorter logic, but without mp4parser imports) ----------

    private static void sortAndSplitVideo(List<Path> files,
                                          Path outputRoot,
                                          long maxFolderBytes,
                                          java.util.function.BiConsumer<Double, String> progress,
                                          java.util.function.Consumer<String> log,
                                          java.util.function.BooleanSupplier canceled,
                                          double pStart,
                                          double pEnd) throws IOException {

        if (files.isEmpty()) {
            if (log != null) log.accept("Видео: нечего сортировать");
            return;
        }

        Files.createDirectories(outputRoot);

        files.sort(Comparator.comparing(DcimSortService::getRealVideoDate));

        long currentSize = 0;
        List<Path> batch = new ArrayList<>();
        LocalDate minDate = null;
        LocalDate maxDate = null;

        int processed = 0;

        for (Path p : files) {
            if (canceled != null && canceled.getAsBoolean()) return;

            long size = safeSize(p);
            LocalDate date = getRealVideoDate(p).toLocalDate();

            if (minDate == null || date.isBefore(minDate)) minDate = date;
            if (maxDate == null || date.isAfter(maxDate)) maxDate = date;

            if (currentSize + size > maxFolderBytes && !batch.isEmpty()) {
                saveBatch(batch, minDate, maxDate, outputRoot);
                batch.clear();
                currentSize = 0;
                minDate = date;
                maxDate = date;
            }

            batch.add(p);
            currentSize += size;

            processed++;
            if (progress != null && processed % 100 == 0) {
                double t = processed / (double) files.size();
                progress.accept(pStart + (pEnd - pStart) * t, stageMsg(Stage.VIDEO, "Видео… " + processed + "/" + files.size()));
            }
        }

        if (!batch.isEmpty()) {
            saveBatch(batch, minDate, maxDate, outputRoot);
        }

        if (log != null) log.accept("Видео: готово");
    }

    private static LocalDateTime getRealVideoDate(Path p) {
        try {
            LocalDateTime mediaCreated = readMediaCreatedFromMetadata(p);
            if (mediaCreated != null) return mediaCreated;

            BasicFileAttributes attr = Files.readAttributes(p, BasicFileAttributes.class);
            Instant modified = attr.lastModifiedTime().toInstant();
            return LocalDateTime.ofInstant(modified, ZoneId.systemDefault());
        } catch (Exception e) {
            return LocalDateTime.now();
        }
    }

    private static LocalDateTime readMediaCreatedFromMetadata(Path file) {
        try {
            Metadata metadata = ImageMetadataReader.readMetadata(file.toFile());

            Date date = tryReadDate(metadata, "com.drew.metadata.mov.QuickTimeMovieHeaderDirectory",
                    "TAG_CREATED", "TAG_CREATION_TIME", "TAG_CREATION_DATE");

            if (date == null) {
                date = tryReadDate(metadata, "com.drew.metadata.mov.QuickTimeMediaHeaderDirectory",
                        "TAG_CREATION_TIME", "TAG_CREATED", "TAG_CREATION_DATE");
            }

            if (date == null) {
                date = tryReadDate(metadata, "com.drew.metadata.mp4.Mp4MovieHeaderDirectory",
                        "TAG_CREATION_TIME", "TAG_CREATED", "TAG_CREATION_DATE");
            }

            if (date == null) {
                date = tryReadDate(metadata, "com.drew.metadata.mp4.media.Mp4MediaHeaderDirectory",
                        "TAG_CREATION_TIME", "TAG_CREATED", "TAG_CREATION_DATE");
            }

            if (date == null) {
                String s = tryReadString(metadata,
                        "com.drew.metadata.mov.metadata.QuickTimeMetadataDirectory",
                        new String[]{"creationdate", "com.apple.quicktime.creationdate", "Creation Date", "Creationdate"});
                if (s != null) {
                    Instant instant = parseInstantLoose(s);
                    if (instant != null) {
                        return LocalDateTime.ofInstant(instant, ZoneId.systemDefault());
                    }
                }
            }

            if (date == null) return null;
            return LocalDateTime.ofInstant(date.toInstant(), ZoneId.systemDefault());
        } catch (Exception ignored) {
            return null;
        }
    }

    private static Date tryReadDate(Metadata metadata, String dirClassName, String... tagFieldNames) {
        try {
            Class<?> dirClass = Class.forName(dirClassName);
            @SuppressWarnings("unchecked")
            Class<? extends Directory> typed = (Class<? extends Directory>) dirClass;

            Directory dir = metadata.getFirstDirectoryOfType(typed);
            if (dir == null) return null;

            for (String field : tagFieldNames) {
                try {
                    int tag = dirClass.getField(field).getInt(null);
                    Date d = dir.getDate(tag);
                    if (d != null) return d;
                } catch (Exception ignored) {
                }
            }
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    private static String tryReadString(Metadata metadata, String dirClassName, String[] keys) {
        try {
            Class<?> dirClass = Class.forName(dirClassName);
            @SuppressWarnings("unchecked")
            Class<? extends Directory> typed = (Class<? extends Directory>) dirClass;

            Directory dir = metadata.getFirstDirectoryOfType(typed);
            if (dir == null) return null;

            for (var tag : dir.getTags()) {
                String tagName = tag.getTagName();
                if (tagName == null) continue;

                for (String k : keys) {
                    if (tagName.equalsIgnoreCase(k) || tagName.toLowerCase(Locale.ROOT).contains(k.toLowerCase(Locale.ROOT))) {
                        String val = dir.getString(tag.getTagType());
                        if (val != null && !val.isBlank()) return val.trim();
                    }
                }
            }

            return null;
        } catch (Exception e) {
            return null;
        }
    }

    private static Instant parseInstantLoose(String s) {
        if (s == null) return null;

        try {
            return Instant.parse(s.trim());
        } catch (Exception ignored) {
        }

        try {
            String t = s.trim().replace(" ", "T");
            if (!t.endsWith("Z")) t = t + "Z";
            return Instant.parse(t);
        } catch (Exception ignored) {
        }

        return null;
    }

    // ---------- OTHERS (improved: also splits by size + date, not just flat copy) ----------

    private static void copyOthers(List<Path> files,
                                   Path outputRoot,
                                   long maxFolderBytes,
                                   java.util.function.BiConsumer<Double, String> progress,
                                   java.util.function.Consumer<String> log,
                                   java.util.function.BooleanSupplier canceled) throws IOException {

        if (files.isEmpty()) {
            if (log != null) log.accept("Другие: нечего копировать");
            return;
        }

        Files.createDirectories(outputRoot);

        // We'll also group others by date and size (same style), using filesystem + filename best-effort.
        files.sort(Comparator.comparing(DcimSortService::getOtherDate));

        long currentSize = 0;
        List<Path> batch = new ArrayList<>();
        LocalDate minDate = null;
        LocalDate maxDate = null;

        for (Path p : files) {
            if (canceled != null && canceled.getAsBoolean()) return;

            long size = safeSize(p);
            LocalDate date = getOtherDate(p).toLocalDate();

            if (minDate == null || date.isBefore(minDate)) minDate = date;
            if (maxDate == null || date.isAfter(maxDate)) maxDate = date;

            if (currentSize + size > maxFolderBytes && !batch.isEmpty()) {
                saveBatch(batch, minDate, maxDate, outputRoot);
                batch.clear();
                currentSize = 0;
                minDate = date;
                maxDate = date;
            }

            batch.add(p);
            currentSize += size;
        }

        if (!batch.isEmpty()) {
            saveBatch(batch, minDate, maxDate, outputRoot);
        }

        if (progress != null) progress.accept(0.98, stageMsg(Stage.OTHER, "Другие… готово"));
        if (log != null) log.accept("Другие: готово");
    }

    private static LocalDateTime getOtherDate(Path p) {
        // 1) filename hints (best for iPhone sidecars like .AAE, .MOV, etc)
        LocalDateTime fromName = tryParseDateFromName(p.getFileName().toString());
        if (fromName != null) {
            return fromName;
        }
        // 2) lastModified (usually closer to real capture time than creationTime for copied files)
        try {
            Instant lm = Files.getLastModifiedTime(p).toInstant();
            return LocalDateTime.ofInstant(lm, ZoneId.systemDefault());
        } catch (Exception ignored) {
        }
        // 3) fallback
        return LocalDateTime.now();
    }

    private static LocalDateTime tryParseDateFromName(String name) {
        if (name == null) return null;

        // IMG_20240105_123456, VID_20240105_123456
        var m1 = java.util.regex.Pattern.compile("(?:IMG|VID|PXL|DSC|MVIMG|WA)_(\\d{8})_(\\d{6})", java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(name);
        if (m1.find()) {
            String d = m1.group(1);
            String t = m1.group(2);
            try {
                return LocalDateTime.parse(d + t, java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
            } catch (Exception ignored) {}
        }

        // 20240105_123456
        var m2 = java.util.regex.Pattern.compile("(\\d{8})[ _-](\\d{6})").matcher(name);
        if (m2.find()) {
            try {
                return LocalDateTime.parse(m2.group(1) + m2.group(2), java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
            } catch (Exception ignored) {}
        }

        // 2024-01-05 12.34.56
        var m3 = java.util.regex.Pattern.compile("(\\d{4}-\\d{2}-\\d{2})[ _](\\d{2})[.:-](\\d{2})[.:-](\\d{2})")
                .matcher(name);
        if (m3.find()) {
            try {
                return LocalDateTime.parse(m3.group(1) + m3.group(2) + m3.group(3) + m3.group(4), java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-ddHHmmss"));
            } catch (Exception ignored) {}
        }

        return null;
    }

    // ---------- common: same folder naming and unique file naming ----------

    private static void saveBatch(List<Path> batch, LocalDate minDate, LocalDate maxDate, Path outputRoot) throws IOException {
        DateTimeFormatter dateFmt = DateTimeFormatter.ofPattern("dd.MM.yyyy");

        Files.createDirectories(outputRoot);

        String baseName = dateFmt.format(minDate) + "-" + dateFmt.format(maxDate);
        Path folder = outputRoot.resolve(baseName);

        int version = 1;
        while (Files.exists(folder)) {
            version++;
            folder = outputRoot.resolve(baseName + " (V" + version + ")");
        }

        Files.createDirectories(folder);

        for (Path p : batch) {
            Path target = makeUniqueIfExists(folder.resolve(p.getFileName()));
            try {
                Files.copy(p, target, StandardCopyOption.COPY_ATTRIBUTES);
            } catch (IOException e) {
                Files.copy(p, target, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    private static Path makeUniqueIfExists(Path target) {
        if (!Files.exists(target)) return target;

        String name = target.getFileName().toString();
        String base = name;
        String ext = "";

        int dot = name.lastIndexOf('.');
        if (dot != -1) {
            base = name.substring(0, dot);
            ext = name.substring(dot);
        }

        int i = 2;
        Path parent = target.getParent();
        Path candidate = parent.resolve(base + " (" + i + ")" + ext);

        while (Files.exists(candidate)) {
            i++;
            candidate = parent.resolve(base + " (" + i + ")" + ext);
        }

        return candidate;
    }

    private static long safeSize(Path p) {
        try {
            return Files.size(p);
        } catch (IOException e) {
            return 0;
        }
    }

    private static String extension(String name) {
        if (name == null) return "";
        int i = name.lastIndexOf('.');
        String ext = (i == -1) ? "" : name.substring(i + 1);
        return ext.toLowerCase(Locale.ROOT);
    }

    private static LocalDateTime fileTimesFallback(Path p) {
        // best-effort for "Other": use creationTime if available, otherwise lastModified
        try {
            BasicFileAttributes attr = Files.readAttributes(p, BasicFileAttributes.class);
            Instant time = attr.creationTime() != null ? attr.creationTime().toInstant() : attr.lastModifiedTime().toInstant();
            return LocalDateTime.ofInstant(time, ZoneId.systemDefault());
        } catch (Exception e) {
            try {
                Instant lm = Files.getLastModifiedTime(p).toInstant();
                return LocalDateTime.ofInstant(lm, ZoneId.systemDefault());
            } catch (Exception ignored) {
                return LocalDateTime.now();
            }
        }
    }
}
