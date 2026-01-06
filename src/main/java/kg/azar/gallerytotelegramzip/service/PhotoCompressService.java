package kg.azar.gallerytotelegramzip.service;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

public final class PhotoCompressService {
    private PhotoCompressService() {}

    private static final List<String> SUPPORTED_READ_WRITE = List.of("jpg", "jpeg", "png");

    public static Path defaultTargetFor(Path sourceDir) {
        Path parent = sourceDir.getParent();
        if (parent == null) {
            parent = sourceDir.toAbsolutePath().getParent();
        }
        String name = sourceDir.getFileName() != null ? sourceDir.getFileName().toString() : "source";
        return parent.resolve(name + " compressed");
    }

    public static void compressFolder(Path sourceDir,
                                      CompressOptions options,
                                      java.util.function.BiConsumer<Double, String> progress,
                                      java.util.function.Consumer<String> log,
                                      java.util.function.BooleanSupplier canceled) throws IOException {

        if (!Files.isDirectory(sourceDir)) {
            throw new IOException("Source не папка: " + sourceDir);
        }

        Path targetDir = defaultTargetFor(sourceDir);
        Files.createDirectories(targetDir);

        List<Path> files = new ArrayList<>();
        try (var stream = Files.walk(sourceDir)) {
            stream.filter(Files::isRegularFile).forEach(files::add);
        }

        if (files.isEmpty()) {
            if (log != null) log.accept("Файлов не найдено");
            if (progress != null) progress.accept(1.0, "Готово");
            return;
        }

        int total = files.size();
        int done = 0;

        for (Path src : files) {
            if (canceled != null && canceled.getAsBoolean()) {
                if (log != null) log.accept("Отменено");
                return;
            }

            Path rel = sourceDir.relativize(src);
            Path dst = targetDir.resolve(rel);
            Files.createDirectories(dst.getParent());

            String ext = extension(src.getFileName().toString());

            if (SUPPORTED_READ_WRITE.contains(ext)) {
                try {
                    compressImage(src, dst, options.factor(), log);
                } catch (Exception e) {
                    // fallback copy
                    Files.copy(src, dst, StandardCopyOption.REPLACE_EXISTING);
                    if (log != null) log.accept("[copy] " + rel + " (compress failed: " + e.getMessage() + ")");
                }
            } else {
                // unsupported formats (heic etc) -> copy
                Files.copy(src, dst, StandardCopyOption.REPLACE_EXISTING);
                if (log != null && (done % 200 == 0)) {
                    log.accept("[copy] " + rel + " (unsupported: ." + ext + ")");
                }
            }

            done++;
            if (progress != null) {
                progress.accept(done / (double) total, "Обработка… " + done + "/" + total);
            }
        }

        if (log != null) log.accept("Готово. Папка: " + targetDir);
        if (progress != null) progress.accept(1.0, "Готово");
    }

    private static void compressImage(Path src, Path dst, int factor, java.util.function.Consumer<String> log) throws IOException {
        long original = Files.size(src);
        long targetBytes = Math.max(1024, original / (long) factor);

        BufferedImage input = ImageIO.read(src.toFile());
        if (input == null) {
            throw new IOException("ImageIO can't read");
        }

        // If png has alpha -> keep png (lossless-ish), else write jpeg
        boolean hasAlpha = input.getColorModel() != null && input.getColorModel().hasAlpha();
        String outExt = hasAlpha && extension(src.getFileName().toString()).equals("png") ? "png" : "jpg";
        Path out = outExt.equals("jpg") ? replaceWithJpg(dst) : dst;

        BufferedImage working = ensureRgb(input, !hasAlpha);

        byte[] best = null;

        if (outExt.equals("png")) {
            // PNG: we just write as is (won't guarantee factor)
            Files.copy(src, out, StandardCopyOption.REPLACE_EXISTING);
            if (log != null) log.accept("[png] " + src.getFileName() + " (alpha) -> copied");
            return;
        }

        // JPEG: try quality sweep then downscale if needed
        double[] qualities = new double[]{0.92, 0.85, 0.78, 0.70, 0.62, 0.55};

        for (double q : qualities) {
            byte[] bytes = encodeJpeg(working, q);
            if (best == null || bytes.length < best.length) {
                best = bytes;
            }
            if (bytes.length <= targetBytes) {
                best = bytes;
                break;
            }
        }

        // if still too large and factor is high -> downscale a bit
        if (best.length > targetBytes && factor >= 4) {
            double[] scales = new double[]{0.85, 0.75, 0.65};
            for (double s : scales) {
                BufferedImage scaled = scale(working, s);
                for (double q : qualities) {
                    byte[] bytes = encodeJpeg(scaled, q);
                    if (bytes.length < best.length) {
                        best = bytes;
                    }
                    if (bytes.length <= targetBytes) {
                        best = bytes;
                        break;
                    }
                }
                if (best.length <= targetBytes) break;
            }
        }

        Files.write(out, best);
    }

    private static byte[] encodeJpeg(BufferedImage image, double quality) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
        if (!writers.hasNext()) {
            throw new IOException("No JPEG writer");
        }
        ImageWriter writer = writers.next();

        ImageWriteParam param = writer.getDefaultWriteParam();
        if (param.canWriteCompressed()) {
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality((float) quality);
        }

        try (ImageOutputStream ios = ImageIO.createImageOutputStream(baos)) {
            writer.setOutput(ios);
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }

        return baos.toByteArray();
    }

    private static BufferedImage scale(BufferedImage src, double factor) {
        int w = Math.max(1, (int) Math.round(src.getWidth() * factor));
        int h = Math.max(1, (int) Math.round(src.getHeight() * factor));

        BufferedImage dst = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = dst.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return dst;
    }

    private static BufferedImage ensureRgb(BufferedImage src, boolean forceRgb) {
        if (!forceRgb) return src;
        if (src.getType() == BufferedImage.TYPE_INT_RGB) return src;
        BufferedImage rgb = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rgb.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, rgb.getWidth(), rgb.getHeight());
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return rgb;
    }

    private static String extension(String name) {
        int i = name.lastIndexOf('.');
        if (i < 0 || i == name.length() - 1) return "";
        return name.substring(i + 1).toLowerCase(Locale.ROOT);
    }

    private static Path replaceWithJpg(Path p) {
        String name = p.getFileName().toString();
        int i = name.lastIndexOf('.');
        String base = i > 0 ? name.substring(0, i) : name;
        return p.getParent().resolve(base + ".jpg");
    }
}
