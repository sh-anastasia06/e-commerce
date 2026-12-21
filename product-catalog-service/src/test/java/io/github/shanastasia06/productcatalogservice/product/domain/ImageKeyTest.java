package io.github.shanastasia06.productcatalogservice.product.domain;

import io.github.shanastasia06.productcatalogservice.common.exception.DomainValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class ImageKeyTest {
    private static final String ID = "123e4567-e89b-12d3-a456-426614174000";

    @Test
    void generatesValidKey() {
        ProductId productId = ProductId.generate();

        ImageKey key = ImageKey.generate(productId, ImageContentType.JPEG);

        assertTrue(key.value().startsWith("products/" + productId.value() + "/"));
        assertTrue(key.value().endsWith(".jpg"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "../x",
            "products/" + ID + "/../x",
            "products/" + ID + "/" + ID + ".gif",
            "products/" + ID + "/.jpg",
            "products/" + ID + ".jpg"
    })
    void rejectsMalformedKey(String value) {
        assertThrows(DomainValidationException.class, () -> new ImageKey(value));
    }

    @Test
    void knowsWhichProductItBelongsTo() {
        ProductId owner = ProductId.generate();
        ImageKey key = ImageKey.generate(owner, ImageContentType.PNG);

        assertTrue(key.belongsTo(owner));
        assertFalse(key.belongsTo(ProductId.generate()));
    }
}
