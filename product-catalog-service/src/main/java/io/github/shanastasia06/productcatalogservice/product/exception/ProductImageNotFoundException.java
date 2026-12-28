package io.github.shanastasia06.productcatalogservice.product.exception;

import io.github.shanastasia06.productcatalogservice.common.exception.DomainException;

public class ProductImageNotFoundException extends DomainException {
    public ProductImageNotFoundException(String message) {
        super(message);
    }
}
