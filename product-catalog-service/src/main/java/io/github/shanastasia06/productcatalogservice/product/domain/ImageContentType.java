package io.github.shanastasia06.productcatalogservice.product.domain;

import io.github.shanastasia06.productcatalogservice.common.exception.DomainValidationException;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public enum ImageContentType {
    JPEG("image/jpeg", "jpg"),
    PNG("image/png", "png"),
    WEBP("image/webp", "webp");

    private final String mimeType;
    private final String extension;

    ImageContentType(String mimeType, String extension) {
        this.mimeType = mimeType;
        this.extension = extension;
    }

    public static ImageContentType fromMimeType(String mimeType) {
        return Arrays.stream(values())
                .filter(type -> type.mimeType.equals(mimeType))
                .findFirst()
                .orElseThrow(() -> new DomainValidationException("Unsupported image type: " + mimeType));
    }

    /**
     * Checks actual image type
     */
    public boolean matches(byte[] header) {
        if (header == null) {
            return false;
        }

        return switch (this) {
            case JPEG -> hasBytesAt(header, 0, 0xFF, 0xD8, 0xFF);
            case PNG -> hasBytesAt(header, 0, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A);
            case WEBP -> hasBytesAt(header, 0, 'R', 'I', 'F', 'F') && hasBytesAt(header, 8, 'W', 'E', 'B', 'P');
        };
    }

    public String mimeType() {
        return mimeType;
    }

    public String extension() {
        return extension;
    }

    private static boolean hasBytesAt(byte[] header, int offset, int... expected) {
        if (header.length < offset + expected.length) {
            return false;
        }
        for (int i = 0; i < expected.length; i++) {
            if (header[offset + i] != (byte) expected[i]) {
                return false;
            }
        }
        return true;
    }
}
