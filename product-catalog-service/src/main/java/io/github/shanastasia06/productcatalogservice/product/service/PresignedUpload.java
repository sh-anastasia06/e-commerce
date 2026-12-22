package io.github.shanastasia06.productcatalogservice.product.service;

import java.net.URI;
import java.time.Instant;
import java.util.Map;

/**
 * Instructions for uploading file directly to storage
 *
 * @param url temporary signed URL that accepts a PUT request
 * @param requiredHeaders headers the client must send with exact values
 * @param expiresAt URL expiration time
 */
public record PresignedUpload(
        URI url,
        Map<String, String> requiredHeaders,
        Instant expiresAt
) { }
