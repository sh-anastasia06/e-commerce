package io.github.shanastasia06.productcatalogservice.product.domain;

import io.github.shanastasia06.productcatalogservice.common.exception.DomainValidationException;

import java.util.UUID;
import java.util.regex.Pattern;

public record ImageKey(String value) {
    private static final String UUID_REGEX =
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private static final Pattern FORMAT = Pattern.compile(
            "products/" + UUID_REGEX + "/" + UUID_REGEX + "\\.(jpg|png|webp)");

    public ImageKey {
        if (value == null || !FORMAT.matcher(value).matches()) {
            throw new DomainValidationException("Invalid image key: " + value);
        }
    }

    public static ImageKey generate(ProductId productId, ImageContentType type) {
        return new ImageKey("products/%s/%s.%s".formatted(
                productId.value(), UUID.randomUUID(), type.extension()));
    }

    public boolean belongsTo(ProductId productId) {
        return value.startsWith("products/" + productId.value() + "/");
    }
}
