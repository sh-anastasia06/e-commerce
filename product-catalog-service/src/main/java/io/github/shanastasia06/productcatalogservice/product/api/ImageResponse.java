package io.github.shanastasia06.productcatalogservice.product.api;

public record ImageResponse(
        String imageId,
        String url,
        String contentType,
        long sizeBytes
) { }
