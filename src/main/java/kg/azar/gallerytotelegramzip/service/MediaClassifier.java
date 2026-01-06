package kg.azar.gallerytotelegramzip.service;

import kg.azar.gallerytotelegramzip.domain.MediaType;

import java.util.Locale;
import java.util.Set;

public final class MediaClassifier {
    private MediaClassifier() {}

    private static final Set<String> PHOTO_EXT = Set.of(
            "jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "tif", "tiff", "bmp"
    );

    private static final Set<String> VIDEO_EXT = Set.of(
            "mp4", "mov", "m4v", "3gp", "mkv", "avi", "webm"
    );

    public static MediaType classifyByExtension(String fileName) {
        String ext = extension(fileName);
        if (ext.isEmpty()) {
            return MediaType.OTHER;
        }
        if (PHOTO_EXT.contains(ext)) {
            return MediaType.PHOTO;
        }
        if (VIDEO_EXT.contains(ext)) {
            return MediaType.VIDEO;
        }
        return MediaType.OTHER;
    }

    private static String extension(String fileName) {
        if (fileName == null) return "";
        int idx = fileName.lastIndexOf('.');
        if (idx < 0 || idx == fileName.length() - 1) return "";
        return fileName.substring(idx + 1).toLowerCase(Locale.ROOT);
    }
}

