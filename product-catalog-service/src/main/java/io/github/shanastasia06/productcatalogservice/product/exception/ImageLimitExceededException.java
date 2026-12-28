package io.github.shanastasia06.productcatalogservice.product.exception;

import io.github.shanastasia06.productcatalogservice.common.exception.DomainException;

public class ImageLimitExceededException extends DomainException {
    public ImageLimitExceededException(String message) {
        super(message);
    }
}
