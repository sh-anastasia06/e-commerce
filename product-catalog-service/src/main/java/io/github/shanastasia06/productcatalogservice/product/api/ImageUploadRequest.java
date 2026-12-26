package io.github.shanastasia06.productcatalogservice.product.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ImageUploadRequest(
        @NotBlank String contentType,
        @NotNull @Positive long sizeBytes
) { }
