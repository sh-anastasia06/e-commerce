package io.github.shanastasia06.productcatalogservice.product.exception;

import io.github.shanastasia06.productcatalogservice.common.exception.DomainException;

public class InvalidImageException extends DomainException {
    public InvalidImageException(String message) {
        super(message);
    }
}
