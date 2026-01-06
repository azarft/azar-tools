package kg.azar.gallerytotelegramzip.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class ZipEachSubfolderService {
    private ZipEachSubfolderService() {}

    public static void zipEachDirectChildFolder(Path root,
                                                java.util.function.BiConsumer<Double, String> progress,
                                                java.util.function.Consumer<String> log,
                                                java.util.function.BooleanSupplier canceled) throws IOException {
        if (!Files.isDirectory(root)) {
            throw new IOException("Root не папка: " + root);
        }

        List<Path> children = new ArrayList<>();
        try (var stream = Files.list(root)) {
            stream.filter(Files::isDirectory).forEach(children::add);
        }

        if (children.isEmpty()) {
            if (log != null) log.accept("Внутри нет подпапок для архивации");
            if (progress != null) progress.accept(1.0, "Готово");
            return;
        }

        int totalFolders = children.size();

        if (log != null) {
            log.accept("Найдено подпапок: " + totalFolders);
            for (int idx = 0; idx < totalFolders; idx++) {
                log.accept("  [" + (idx + 1) + "/" + totalFolders + "] " + children.get(idx).getFileName());
            }
        }

        for (int i = 0; i < totalFolders; i++) {
            if (canceled != null && canceled.getAsBoolean()) {
                if (log != null) log.accept("Отменено");
                return;
            }

            Path folder = children.get(i);

            String zipName = folder.getFileName().toString() + ".zip";
            Path zipPath = root.resolve(zipName);

            if (log != null) log.accept("ZIP: " + folder.getFileName() + " -> " + zipName);

            int folderIndex = i;
            zipFolder(folder, zipPath,
                    bytesDone -> {
                        if (progress != null) {
                            double folderPart = (bytesDone.totalBytes == 0) ? 1.0 : (bytesDone.doneBytes / (double) bytesDone.totalBytes);
                            double overall = (folderIndex + folderPart) / (double) totalFolders;
                            progress.accept(overall, "Архивация… " + (folderIndex + 1) + "/" + totalFolders + " (" + (int) Math.round(folderPart * 100) + "%)");
                        }
                    },
                    canceled);

            if (log != null) {
                log.accept("OK: " + zipName);
            }

            if (progress != null) {
                double overall = (folderIndex + 1) / (double) totalFolders;
                progress.accept(overall, "Архивация… " + (folderIndex + 1) + "/" + totalFolders);
            }
        }

        if (log != null) log.accept("Готово");
        if (progress != null) progress.accept(1.0, "Готово");
    }

    private static void zipFolder(Path folder,
                                  Path zipPath,
                                  java.util.function.Consumer<BytesProgress> onBytesProgress,
                                  java.util.function.BooleanSupplier canceled) throws IOException {
        // overwrite existing zip
        if (Files.exists(zipPath)) {
            Files.delete(zipPath);
        }

        // collect file list + total bytes
        List<Path> files = new ArrayList<>();
        long totalBytes = 0;
        try (var walk = Files.walk(folder)) {
            for (Path p : (Iterable<Path>) walk.filter(Files::isRegularFile)::iterator) {
                files.add(p);
                try {
                    totalBytes += Files.size(p);
                } catch (IOException ignored) {
                }
            }
        }

        long doneBytes = 0;
        if (onBytesProgress != null) {
            onBytesProgress.accept(new BytesProgress(doneBytes, totalBytes));
        }

        byte[] buffer = new byte[1024 * 1024]; // 1MB

        try (ZipOutputStream zos = new ZipOutputStream(
                Files.newOutputStream(zipPath, StandardOpenOption.CREATE_NEW))) {

            for (Path file : files) {
                if (canceled != null && canceled.getAsBoolean()) {
                    cleanupPartial(zipPath);
                    return;
                }

                Path rel = folder.relativize(file);
                String entryName = folder.getFileName().toString() + "/" + rel.toString().replace('\\', '/');

                zos.putNextEntry(new ZipEntry(entryName));
                try (InputStream in = Files.newInputStream(file)) {
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        if (canceled != null && canceled.getAsBoolean()) {
                            zos.closeEntry();
                            cleanupPartial(zipPath);
                            return;
                        }
                        zos.write(buffer, 0, read);
                        doneBytes += read;

                        if (onBytesProgress != null) {
                            onBytesProgress.accept(new BytesProgress(doneBytes, totalBytes));
                        }
                    }
                }
                zos.closeEntry();
            }
        } catch (IOException e) {
            cleanupPartial(zipPath);
            throw e;
        }
    }

    private static void cleanupPartial(Path zipPath) {
        try {
            Files.deleteIfExists(zipPath);
        } catch (Exception ignored) {
        }
    }

    public static final class BytesProgress {
        public final long doneBytes;
        public final long totalBytes;

        public BytesProgress(long doneBytes, long totalBytes) {
            this.doneBytes = doneBytes;
            this.totalBytes = totalBytes;
        }
    }
}
