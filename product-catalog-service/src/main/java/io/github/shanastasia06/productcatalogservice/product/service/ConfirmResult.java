package io.github.shanastasia06.productcatalogservice.product.service;

import io.github.shanastasia06.productcatalogservice.product.domain.ProductImage;

public record ConfirmResult(ProductImage image, boolean created) { }
