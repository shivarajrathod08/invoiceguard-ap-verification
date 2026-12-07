package com.invoiceguard.extraction;

import com.invoiceguard.config.GlobalExceptionHandler.BadRequestException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;

public final class FileValidationUtils {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("pdf", "png", "jpg", "jpeg");

    public record ValidatedFile(
            String originalFilename,
            String canonicalMimeType,
            byte[] bytes,
            String sha256
    ) {}

    private FileValidationUtils() {}

    public static ValidatedFile validateAndRead(MultipartFile file, int maxUploadMb) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Uploaded file is empty or missing.");
        }
        long maxBytes = (long) maxUploadMb * 1024L * 1024L;
        if (file.getSize() > maxBytes) {
            throw new BadRequestException("File exceeds maximum upload limit of " + maxUploadMb + " MB.");
        }

        String rawName = file.getOriginalFilename();
        String safeName = sanitizeFilename(rawName);
        String ext = extractExtension(safeName);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new BadRequestException("Unsupported file format. Allowed formats: PDF, PNG, JPG, JPEG.");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BadRequestException("Unable to read uploaded file contents.");
        }
        if (bytes.length == 0) {
            throw new BadRequestException("Uploaded file contains 0 bytes.");
        }
        if (bytes.length > maxBytes) {
            throw new BadRequestException("File exceeds maximum upload limit of " + maxUploadMb + " MB.");
        }

        String detectedMime = detectAndVerifyContent(bytes, ext);
        String sha256 = sha256Hex(bytes);
        return new ValidatedFile(safeName, detectedMime, bytes, sha256);
    }

    private static String detectAndVerifyContent(byte[] bytes, String ext) {
        if ("pdf".equals(ext)) {
            if (!startsWithAscii(bytes, "%PDF-")) {
                throw new BadRequestException("File extension is .pdf, but content is not a valid PDF header.");
            }
            try (PDDocument doc = Loader.loadPDF(bytes)) {
                if (doc.getNumberOfPages() <= 0) {
                    throw new BadRequestException("PDF document contains no readable pages.");
                }
            } catch (InvalidPasswordException e) {
                throw new BadRequestException("Encrypted or password-protected PDF files are not supported. Please upload an unlocked PDF.");
            } catch (IOException e) {
                throw new BadRequestException("Malformed or unreadable PDF document: unable to parse PDF structure.");
            }
            return "application/pdf";
        }

        if ("png".equals(ext)) {
            if (bytes.length < 8
                    || (bytes[0] & 0xFF) != 0x89
                    || bytes[1] != 'P'
                    || bytes[2] != 'N'
                    || bytes[3] != 'G') {
                throw new BadRequestException("File extension is .png, but content is not a valid PNG image.");
            }
            verifyImageReadable(bytes, "PNG");
            return "image/png";
        }

        // jpg / jpeg
        if (bytes.length < 3
                || (bytes[0] & 0xFF) != 0xFF
                || (bytes[1] & 0xFF) != 0xD8
                || (bytes[2] & 0xFF) != 0xFF) {
            throw new BadRequestException("File extension is ." + ext + ", but content is not a valid JPEG image.");
        }
        verifyImageReadable(bytes, "JPEG");
        return "image/jpeg";
    }

    private static void verifyImageReadable(byte[] bytes, String label) {
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(bytes));
            if (img == null || img.getWidth() <= 0 || img.getHeight() <= 0) {
                throw new BadRequestException("Malformed or unreadable " + label + " image file.");
            }
        } catch (IOException e) {
            throw new BadRequestException("Malformed or unreadable " + label + " image file.");
        }
    }

    private static boolean startsWithAscii(byte[] bytes, String prefix) {
        if (bytes.length < prefix.length()) return false;
        for (int i = 0; i < prefix.length(); i++) {
            if (bytes[i] != (byte) prefix.charAt(i)) return false;
        }
        return true;
    }

    public static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }

    private static String sanitizeFilename(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            return "invoice.pdf";
        }
        String base = rawName.replace('\\', '/');
        int idx = base.lastIndexOf('/');
        if (idx >= 0) {
            base = base.substring(idx + 1);
        }
        base = base.replaceAll("[^a-zA-Z0-9._\\- ]", "_").trim();
        if (base.isEmpty()) {
            return "invoice.pdf";
        }
        return base.length() > 200 ? base.substring(base.length() - 200) : base;
    }

    private static String extractExtension(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return "";
        }
        return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
