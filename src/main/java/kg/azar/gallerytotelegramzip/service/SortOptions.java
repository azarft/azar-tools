package kg.azar.gallerytotelegramzip.service;

public record SortOptions(
        long maxFolderBytes
) {
    public static SortOptions defaultOptions() {
        return new SortOptions(2L * 1024L * 1024L * 1024L); // 2 GiB
    }
}

