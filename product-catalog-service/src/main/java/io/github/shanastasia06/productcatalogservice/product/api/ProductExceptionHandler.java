package io.github.shanastasia06.productcatalogservice.product.api;

import io.github.shanastasia06.productcatalogservice.common.api.ErrorCode;
import io.github.shanastasia06.productcatalogservice.common.api.ErrorResponse;
import io.github.shanastasia06.productcatalogservice.common.api.ErrorResponses;
import io.github.shanastasia06.productcatalogservice.product.domain.Product;
import io.github.shanastasia06.productcatalogservice.product.exception.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackages = "io.github.shanastasia06.productcatalogservice.product")
class ProductExceptionHandler {
    @ExceptionHandler(ProductNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleProductNotFoundException(ProductNotFoundException e) {
        return ErrorResponses.build(HttpStatus.NOT_FOUND, ErrorCode.PRODUCT_NOT_FOUND, e.getMessage(), null);
    }

    @ExceptionHandler(CategoryReferenceNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleCategoryReferenceNotFoundException(CategoryReferenceNotFoundException e) {
        return ErrorResponses.build(HttpStatus.UNPROCESSABLE_CONTENT, ErrorCode.CATEGORY_NOT_FOUND, e.getMessage(), null);
    }

    @ExceptionHandler(SkuAlreadyExistsException.class)
    public ResponseEntity<ErrorResponse> handleSkuAlreadyExistsException(SkuAlreadyExistsException e) {
        return ErrorResponses.build(HttpStatus.CONFLICT, ErrorCode.SKU_ALREADY_EXISTS, e.getMessage(), null);
    }

    @ExceptionHandler(InvalidProductStateException.class)
    public ResponseEntity<ErrorResponse> handleInvalidProductStateException(InvalidProductStateException e) {
        return ErrorResponses.build(HttpStatus.CONFLICT, ErrorCode.INVALID_PRODUCT_STATE, e.getMessage(), null);
    }
    @ExceptionHandler(ImageLimitExceededException.class)
    ResponseEntity<ErrorResponse> handleImageLimit(ImageLimitExceededException e) {
        return ErrorResponses.build(HttpStatus.CONFLICT, ErrorCode.IMAGE_LIMIT_EXCEEDED,
                "A product cannot have more than " + Product.MAX_IMAGES + " images", null);
    }

    @ExceptionHandler(ImageNotUploadedException.class)
    ResponseEntity<ErrorResponse> handleImageNotUploaded(ImageNotUploadedException e) {
        return ErrorResponses.build(HttpStatus.CONFLICT, ErrorCode.IMAGE_NOT_UPLOADED,
                "The image has not been uploaded yet", null);
    }

    @ExceptionHandler(InvalidImageException.class)
    ResponseEntity<ErrorResponse> handleInvalidImage(InvalidImageException e) {
        return ErrorResponses.build(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCode.INVALID_IMAGE,
                "The uploaded file is not a valid image of an allowed type and size", null);
    }

    @ExceptionHandler(ProductImageNotFoundException.class)
    ResponseEntity<ErrorResponse> handleImageNotFound(ProductImageNotFoundException e) {
        return ErrorResponses.build(HttpStatus.NOT_FOUND, ErrorCode.IMAGE_NOT_FOUND,
                "The product has no such image", null);
    }

    @ExceptionHandler(ImageStorageUnavailableException.class)
    ResponseEntity<ErrorResponse> handleStorageUnavailable(ImageStorageUnavailableException e) {
        return ErrorResponses.build(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.STORAGE_UNAVAILABLE,
                "Image storage is temporarily unavailable", null);
    }
}
