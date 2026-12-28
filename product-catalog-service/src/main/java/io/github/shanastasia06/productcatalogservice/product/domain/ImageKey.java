package io.github.shanastasia06.productcatalogservice.product.domain;

import io.github.shanastasia06.productcatalogservice.common.exception.DomainValidationException;

import java.util.UUID;
import java.util.regex.Pattern;

public record ImageKey(String value) {
    private static final String UUID_REGEX =
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private static final String IMAGE_ID_REGEX = UUID_REGEX + "\\.(jpg|png|webp)";

    private static final Pattern IMAGE_ID_FORMAT = Pattern.compile(IMAGE_ID_REGEX);

    private static final Pattern FORMAT = Pattern.compile(
            "products/" + UUID_REGEX + "/" + IMAGE_ID_REGEX);

    public ImageKey {
        if (value == null || !FORMAT.matcher(value).matches()) {
            throw new DomainValidationException("Invalid image key: " + value);
        }
    }

    public static ImageKey generate(ProductId productId, ImageContentType type) {
        return new ImageKey("products/%s/%s.%s".formatted(
                productId.value(), UUID.randomUUID(), type.extension()));
    }

    /**
     * Client -> server communication (request)
     */
    public static ImageKey of(ProductId productId, String imageId) {
        if (imageId == null || !IMAGE_ID_FORMAT.matcher(imageId).matches()) {
            throw new DomainValidationException("Invalid image id: " + imageId);
        }
        return new ImageKey("products/%s/%s".formatted(productId.value(), imageId));
    }

    /**
     * Server -> client communication (response)
     */
    public String imageId() {
        return value.substring(value.lastIndexOf('/') + 1);
    }

    public boolean belongsTo(ProductId productId) {
        return value.startsWith("products/" + productId.value() + "/");
    }
}
