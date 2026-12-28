package io.github.shanastasia06.productcatalogservice.product.api;

import java.time.Instant;
import java.util.Map;

public record ImageUploadResponse(
        String imageId,
        String uploadUrl,
        String method, // always PUT
        Map<String, String> headers,
        Instant expiresAt
) { }
