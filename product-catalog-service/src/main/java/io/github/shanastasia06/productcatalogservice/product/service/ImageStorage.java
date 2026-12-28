package io.github.shanastasia06.productcatalogservice.product.service;

import io.github.shanastasia06.productcatalogservice.product.domain.ImageContentType;
import io.github.shanastasia06.productcatalogservice.product.domain.ImageKey;
import io.github.shanastasia06.productcatalogservice.product.exception.ImageStorageUnavailableException;

import java.time.Duration;
import java.util.Optional;

/**
 * Storage for product image files
 *
 * <p>Unlike {@code ProductCache}, failures are not hidden:
 * methods throw {@link ImageStorageUnavailableException} when storage cannot be used</p>
 */
public interface ImageStorage {
    /** Creates a temporary URL for uploading exactly this type and size */
    PresignedUpload prepareUpload(ImageKey key, ImageContentType type, long sizeBytes, Duration validFor);

    /** Returns the stored object's details or empty if it does not exist */
    Optional<StoredObject> inspect(ImageKey key);

    /** Deletes the object. Deleting a missing object is not an error */
    void delete(ImageKey key);
}
