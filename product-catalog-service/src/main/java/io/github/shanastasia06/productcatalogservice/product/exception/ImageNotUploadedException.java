package io.github.shanastasia06.productcatalogservice.product.exception;

import io.github.shanastasia06.productcatalogservice.common.exception.DomainException;

public class ImageNotUploadedException extends DomainException {
    public ImageNotUploadedException(String message) {
        super(message);
    }
}
