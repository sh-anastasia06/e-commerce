package io.github.shanastasia06.productcatalogservice.product.domain;

import io.github.shanastasia06.productcatalogservice.common.exception.DomainValidationException;

public record ProductImage(
        ImageKey key,
        ImageContentType contentType,
        long sizeBytes
) {
    public static final long MAX_SIZE_BYTES = 5 * 1024 * 1024; // 5MB

    public ProductImage {
        if (key == null || contentType == null) {
            throw new DomainValidationException("Image key and content type are required");
        }

        if (sizeBytes <= 0 || sizeBytes > MAX_SIZE_BYTES) {
            throw new DomainValidationException("Image size must be between 1 byte and 5MB");
        }
    }
}
