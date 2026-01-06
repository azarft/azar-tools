package kg.azar.gallerytotelegramzip.service;

public record CompressOptions(int factor) {
    public CompressOptions {
        if (factor < 2 || factor > 10) {
            throw new IllegalArgumentException("factor must be 2..10");
        }
    }
}

