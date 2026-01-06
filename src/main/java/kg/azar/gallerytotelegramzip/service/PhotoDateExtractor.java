package kg.azar.gallerytotelegramzip.service;

import com.drew.imaging.ImageMetadataReader;
import com.drew.metadata.Metadata;
import com.drew.metadata.exif.ExifSubIFDDirectory;
import com.drew.metadata.xmp.XmpDirectory;
import kg.azar.gallerytotelegramzip.domain.DateSource;

import java.io.File;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.Optional;

public final class PhotoDateExtractor {
    private PhotoDateExtractor() {}

    public static Optional<ExtractedDate> extract(File file) {
        try {
            Metadata metadata = ImageMetadataReader.readMetadata(file);

            ExifSubIFDDirectory exif = metadata.getFirstDirectoryOfType(ExifSubIFDDirectory.class);
            if (exif != null) {
                Date dt = exif.getDateOriginal();
                if (dt != null) {
                    return Optional.of(new ExtractedDate(toLdt(dt), DateSource.EXIF));
                }
                dt = exif.getDateDigitized();
                if (dt != null) {
                    return Optional.of(new ExtractedDate(toLdt(dt), DateSource.EXIF));
                }
            }

            XmpDirectory xmp = metadata.getFirstDirectoryOfType(XmpDirectory.class);
            if (xmp != null) {
                // xmp:CreateDate usually
                var props = xmp.getXmpProperties();
                String val = props.get("xmp:CreateDate");
                if (val == null) {
                    val = props.get("photoshop:DateCreated");
                }
                if (val != null) {
                    Optional<LocalDateTime> parsed = XmpDateParser.tryParse(val);
                    if (parsed.isPresent()) {
                        return Optional.of(new ExtractedDate(parsed.get(), DateSource.XMP));
                    }
                }
            }

            return Optional.empty();
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private static LocalDateTime toLdt(Date date) {
        return LocalDateTime.ofInstant(date.toInstant(), ZoneId.systemDefault());
    }

    public record ExtractedDate(LocalDateTime dateTime, DateSource source) {}
}

