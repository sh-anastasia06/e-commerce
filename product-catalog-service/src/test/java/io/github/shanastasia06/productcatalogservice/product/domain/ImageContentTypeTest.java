package io.github.shanastasia06.productcatalogservice.product.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ImageContentTypeTest {
    private static final byte[] JPEG_HEADER = hex("FFD8FFE000104A4649460001");
    private static final byte[] PNG_HEADER = hex("89504E470D0A1A0A0000000D");
    private static final byte[] WEBP_HEADER = hex("524946462400000057454250");

    @Test
    void matchesRealHeaders() {
        assertTrue(ImageContentType.JPEG.matches(JPEG_HEADER));
        assertTrue(ImageContentType.PNG.matches(PNG_HEADER));
        assertTrue(ImageContentType.WEBP.matches(WEBP_HEADER));
    }

    @Test
    void rejectsHeaderOfAnotherType() {
        assertFalse(ImageContentType.JPEG.matches(PNG_HEADER));
    }

    @Test
    void rejectsRiffFileThatIsNotWebp() {
        byte[] wavHeader = hex("524946462400000057415645");

        assertFalse(ImageContentType.WEBP.matches(wavHeader));
    }

    @ParameterizedTest
    @EnumSource(ImageContentType.class)
    void rejectsEmptyAndShortHeaders(ImageContentType type) {
        assertFalse(type.matches(new byte[0]));
        assertFalse(type.matches(new byte[] {(byte) 0xFF, (byte) 0xD8}));
    }

    private static byte[] hex(String value) {
        return HexFormat.of().parseHex(value);
    }
}
