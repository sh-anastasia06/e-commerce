package io.github.shanastasia06.productcatalogservice.product.domain;

import io.github.shanastasia06.productcatalogservice.common.exception.DomainValidationException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProductImageTest {
    private final ImageKey key = ImageKey.generate(ProductId.generate(), ImageContentType.JPEG);

    @ParameterizedTest
    @ValueSource(longs = {1, ProductImage.MAX_SIZE_BYTES})
    void acceptsSizeWithinLimits(long size) {
        assertDoesNotThrow(() -> new ProductImage(key, ImageContentType.JPEG, size));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, ProductImage.MAX_SIZE_BYTES + 1})
    void rejectsSizeOutsideLimits(long size) {
        assertThrows(DomainValidationException.class,
                () -> new ProductImage(key, ImageContentType.JPEG, size));
    }
}
