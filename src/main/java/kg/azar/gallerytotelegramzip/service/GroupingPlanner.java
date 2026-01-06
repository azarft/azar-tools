package kg.azar.gallerytotelegramzip.service;

import kg.azar.gallerytotelegramzip.domain.MediaItem;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public final class GroupingPlanner {
    private GroupingPlanner() {}

    public static List<Group> plan(List<MediaItem> items, long limitBytes) {
        List<MediaItem> sorted = new ArrayList<>(items);
        sorted.sort(Comparator
                .comparing((MediaItem i) -> i.dateTime().orElse(LocalDateTime.MAX))
                .thenComparing(i -> i.sourcePath().toString()));

        List<Group> groups = new ArrayList<>();

        Group current = null;
        long currentSize = 0;

        for (MediaItem item : sorted) {
            long size = Math.max(item.sizeBytes(), 0);
            if (current == null) {
                current = new Group(new ArrayList<>(), 0, Optional.empty(), Optional.empty());
                currentSize = 0;
            }

            // if single file bigger than limit, still put it in its own group
            boolean wouldOverflow = currentSize > 0 && (currentSize + size) > limitBytes;
            if (wouldOverflow) {
                groups.add(current.withSize(currentSize));
                current = new Group(new ArrayList<>(), 0, Optional.empty(), Optional.empty());
                currentSize = 0;
            }

            current.items().add(item);
            currentSize += size;

            var d = item.dateTime().map(LocalDateTime::toLocalDate);
            if (d.isPresent()) {
                LocalDate date = d.get();
                current = current.expandDateRange(date);
            }
        }

        if (current != null && !current.items().isEmpty()) {
            groups.add(current.withSize(currentSize));
        }

        return groups;
    }

    public record Group(
            List<MediaItem> items,
            long totalBytes,
            Optional<LocalDate> minDate,
            Optional<LocalDate> maxDate
    ) {
        Group withSize(long bytes) {
            return new Group(items, bytes, minDate, maxDate);
        }

        Group expandDateRange(LocalDate date) {
            Optional<LocalDate> min = minDate.isPresent() ? Optional.of(minDate.get().isAfter(date) ? date : minDate.get()) : Optional.of(date);
            Optional<LocalDate> max = maxDate.isPresent() ? Optional.of(maxDate.get().isBefore(date) ? date : maxDate.get()) : Optional.of(date);
            return new Group(items, totalBytes, min, max);
        }
    }
}

