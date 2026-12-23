package io.github.shanastasia06.productcatalogservice.product.service;

import io.github.shanastasia06.productcatalogservice.common.exception.DomainValidationException;
import io.github.shanastasia06.productcatalogservice.product.domain.*;
import io.github.shanastasia06.productcatalogservice.product.exception.ImageNotUploadedException;
import io.github.shanastasia06.productcatalogservice.product.exception.ImageStorageUnavailableException;
import io.github.shanastasia06.productcatalogservice.product.exception.InvalidImageException;
import io.github.shanastasia06.productcatalogservice.product.exception.ProductNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
public class ProductImageService {

    private final ProductRepository productRepository;
    private final ImageStorage imageStorage;
    private final ProductCache cache;
    private final Clock clock;
    private final Duration uploadUrlTtl;

    public ProductImageService(ProductRepository productRepository,
                               ImageStorage imageStorage,
                               ProductCache cache,
                               Clock clock,
                               @Value("${catalog.images.upload-url-ttl}") Duration uploadUrlTtl) {
        if (uploadUrlTtl == null || uploadUrlTtl.isZero() || uploadUrlTtl.isNegative()) {
            throw new IllegalArgumentException("catalog.images.upload-url-ttl must be positive");
        }
        this.productRepository = productRepository;
        this.imageStorage = imageStorage;
        this.cache = cache;
        this.clock = clock;
        this.uploadUrlTtl = uploadUrlTtl;
    }

    /** Nothing is saved or evicted: this call does not change product */
    public ImageUploadTicket requestUpload(UUID productId, String contentType, long sizeBytes) {
        ProductId id = new ProductId(productId);
        Product product = findOrThrow(id);
        product.ensureCanAddImage();

        ImageContentType type = ImageContentType.fromMimeType(contentType);
        ImageKey key = ImageKey.generate(id, type);
        // only to validate: VO validates itself
        new ProductImage(key, type, sizeBytes);

        PresignedUpload upload = imageStorage.prepareUpload(key, type, sizeBytes, uploadUrlTtl);
        return new ImageUploadTicket(key.imageId(), upload);
    }

    public ConfirmResult confirmUpload(UUID productId, String imageId) {
        ProductId id = new ProductId(productId);
        ImageKey key = ImageKey.of(id, imageId);
        Product product = findOrThrow(id);

        Optional<ProductImage> existing = product.findImage(key);
        if (existing.isPresent()) {
            return new ConfirmResult(existing.get(), false);
        }

        // early check: avoids touching S3 for hopeless request
        product.ensureCanAddImage();

        StoredObject stored = imageStorage.inspect(key)
                .orElseThrow(() -> new ImageNotUploadedException("Image " + imageId + " has not been uploaded"));

        ProductImage image;
        try {
            image = validateStoredObject(key, stored);
        } catch (InvalidImageException e) {
            // delete invalid image and throw
            deleteQuietly(key);
            throw e;
        }

        product.addImage(image, clock.instant());
        productRepository.save(product);
        cache.evict(id);
        return new ConfirmResult(image, true);
    }

    public void removeImage(UUID productId, String imageId) {
        ProductId id = new ProductId(productId);
        ImageKey key = ImageKey.of(id, imageId);
        Product product = findOrThrow(id);

        // unreference first, delete after
        product.removeImage(key, clock.instant()); // not found / archived throws
        productRepository.save(product);
        cache.evict(id);

        try {
            imageStorage.delete(key);
        } catch (ImageStorageUnavailableException e) {
            log.warn("Image {} was removed from product {} but its file was not deleted: {}",
                    imageId, productId, e.getMessage());
        }
    }

    /** Load product from MongoDB, never from cache */
    private Product findOrThrow(ProductId id) {
        return productRepository.findById(id).orElseThrow(() -> new ProductNotFoundException(id));
    }

    private ProductImage validateStoredObject(ImageKey key, StoredObject stored) {
        ImageContentType type;
        try {
            type = ImageContentType.fromMimeType(stored.contentType());
        } catch (DomainValidationException e) {
            throw new InvalidImageException("Stored image has unsupported content type");
        }
        if (!type.matches(stored.header())) {
            throw new InvalidImageException("Image content does not match its declared type");
        }
        try {
            return new ProductImage(key, type, stored.sizeBytes());
        } catch (DomainValidationException e) {
            throw new InvalidImageException("Stored image has an invalid size: " + stored.sizeBytes());
        }
    }

    private void deleteQuietly(ImageKey key) {
        try {
            imageStorage.delete(key);
        } catch (RuntimeException e) {
            log.warn("Could not delete invalid image {}", key.value(), e);
        }
    }
}
