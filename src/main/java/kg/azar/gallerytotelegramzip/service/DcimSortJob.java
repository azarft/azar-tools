package kg.azar.gallerytotelegramzip.service;

import java.nio.file.Path;

public final class DcimSortJob {
    private DcimSortJob() {}

    public static void run(Path source,
                           Path target,
                           SortOptions options,
                           java.util.function.BiConsumer<Double, String> uiProgress,
                           java.util.function.Consumer<String> log,
                           java.util.function.BooleanSupplier canceled) throws Exception {
        DcimSortService.sort(source, target, options, uiProgress, log, canceled);
    }
}

