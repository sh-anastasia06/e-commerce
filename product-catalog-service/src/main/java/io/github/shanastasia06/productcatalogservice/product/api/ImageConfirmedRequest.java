package io.github.shanastasia06.productcatalogservice.product.api;

import jakarta.validation.constraints.NotBlank;

public record ImageConfirmedRequest(@NotBlank String imageId) { }
