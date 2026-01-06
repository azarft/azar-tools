package kg.azar.gallerytotelegramzip.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class FilenameDateParser {
    private FilenameDateParser() {}

    // IMG_20240105_123456, VID_20240105_123456
    private static final Pattern P1 = Pattern.compile("(?:IMG|VID|PXL|DSC|MVIMG|WA)_(\\d{8})_(\\d{6})", Pattern.CASE_INSENSITIVE);

    // 2024-01-05 12.34.56 or 2024-01-05_12-34-56
    private static final Pattern P2 = Pattern.compile("(\\d{4}-\\d{2}-\\d{2})[ _](\\d{2})[.:-](\\d{2})[.:-](\\d{2})");

    // 20240105_123456
    private static final Pattern P3 = Pattern.compile("(\\d{8})[ _-](\\d{6})");

    private static final DateTimeFormatter BASIC = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final DateTimeFormatter ISO_DATE = DateTimeFormatter.ofPattern("yyyy-MM-ddHHmmss");

    public static Optional<LocalDateTime> parse(String fileName) {
        if (fileName == null || fileName.isBlank()) return Optional.empty();

        Optional<LocalDateTime> dt;

        dt = matchBasic(fileName, P1);
        if (dt.isPresent()) return dt;

        dt = matchIso(fileName, P2);
        if (dt.isPresent()) return dt;

        dt = matchBasic(fileName, P3);
        return dt;
    }

    private static Optional<LocalDateTime> matchBasic(String name, Pattern pattern) {
        Matcher m = pattern.matcher(name);
        if (!m.find()) return Optional.empty();
        String d = m.group(1);
        String t = m.group(2);
        try {
            return Optional.of(LocalDateTime.parse(d + t, BASIC));
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }

    private static Optional<LocalDateTime> matchIso(String name, Pattern pattern) {
        Matcher m = pattern.matcher(name);
        if (!m.find()) return Optional.empty();
        String date = m.group(1);
        String hh = m.group(2);
        String mm = m.group(3);
        String ss = m.group(4);
        try {
            return Optional.of(LocalDateTime.parse(date + hh + mm + ss, ISO_DATE));
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }
}

