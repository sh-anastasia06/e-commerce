package io.github.shanastasia06.productcatalogservice.product.service;

import io.github.shanastasia06.productcatalogservice.product.domain.Product;
import io.github.shanastasia06.productcatalogservice.product.domain.ProductStatus;

public enum Audience {
    PUBLIC, ADMIN;

    public boolean canSee(Product product) {
        return switch (this) {
            case ADMIN -> true;
            case PUBLIC -> product.isPubliclyVisible();
        };
    }

    public ProductStatus statusFilter() {
        return switch (this) {
            case ADMIN -> null;
            case PUBLIC -> ProductStatus.ACTIVE;
        };
    }
}
