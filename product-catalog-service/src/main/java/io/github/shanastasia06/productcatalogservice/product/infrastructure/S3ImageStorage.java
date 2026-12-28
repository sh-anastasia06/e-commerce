package io.github.shanastasia06.productcatalogservice.product.infrastructure;

import io.github.shanastasia06.productcatalogservice.product.domain.ImageContentType;
import io.github.shanastasia06.productcatalogservice.product.domain.ImageKey;
import io.github.shanastasia06.productcatalogservice.product.exception.ImageStorageUnavailableException;
import io.github.shanastasia06.productcatalogservice.product.service.ImageStorage;
import io.github.shanastasia06.productcatalogservice.product.service.PresignedUpload;
import io.github.shanastasia06.productcatalogservice.product.service.StoredObject;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.net.URISyntaxException;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Component
class S3ImageStorage implements ImageStorage {

    private static final int HEADER_LENGTH = 12;

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final S3Properties properties;

    S3ImageStorage(S3Client s3Client, S3Presigner s3Presigner, S3Properties properties) {
        this.s3Client = s3Client;
        this.s3Presigner = s3Presigner;
        this.properties = properties;
    }

    /**
     * <p>Content type and length are signed into URL, S3 rejects upload that differs.
     * Build without host - the client sets it itself.</p>
     * <p>It is a local calculation that succeeds even if S3 is down.</p>
     */
    @Override
    public PresignedUpload prepareUpload(ImageKey key, ImageContentType type, long sizeBytes, Duration validFor) {
        try {
            var put = PutObjectRequest.builder()
                    .bucket(properties.bucket())
                    .key(key.value())
                    .contentType(type.mimeType())
                    .contentLength(sizeBytes)
                    .build();
            var presigned = s3Presigner.presignPutObject(
                    PutObjectPresignRequest.builder()
                            .signatureDuration(validFor)
                            .putObjectRequest(put)
                            .build());

            Map<String, String> requiredHeaders = new LinkedHashMap<>();
            presigned.signedHeaders().forEach((name, values) -> {
                if (!name.equalsIgnoreCase("host")) {
                    requiredHeaders.put(name, String.join(",", values));
                }
            });

            return new PresignedUpload(presigned.url().toURI(), requiredHeaders, presigned.expiration());
        } catch (SdkException | URISyntaxException e) {
            throw unavailable("prepare upload", key, e);
        }
    }

    @Override
    public Optional<StoredObject> inspect(ImageKey key) {
        try {
            // get size and type
            HeadObjectResponse head = s3Client.headObject(b -> b.bucket(properties.bucket()).key(key.value()));
            long size = head.contentLength() == null ? 0 : head.contentLength();
            byte[] header = size == 0 ? new byte[0] : readHeader(key);
            return Optional.of(new StoredObject(size, head.contentType(),  header));
        } catch (NoSuchKeyException e) {
            return Optional.empty();
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                return Optional.empty();
            }
            throw unavailable("inspect", key, e);
        } catch (SdkException e) {
            throw unavailable("inspect", key, e);
        }
    }

    @Override
    public void delete(ImageKey key) {
        try {
            s3Client.deleteObject(b -> b.bucket(properties.bucket()).key(key.value()));
        } catch (SdkException e) {
            throw unavailable("delete", key, e);
        }
    }

    /**
     * Reads only first 12 bytes.
     * Never download whole image.
     */
    private byte[] readHeader(ImageKey key) {
        return s3Client.getObjectAsBytes(b -> b
                        .bucket(properties.bucket())
                        .key(key.value())
                        .range("bytes=0-" + (HEADER_LENGTH - 1)))
                .asByteArray();
    }

    /**
     * no SDK message reaches API
     */
    private ImageStorageUnavailableException unavailable(String operation, ImageKey key, Exception cause) {
        log.warn("Image storage failed to {} {}", operation, key.value(), cause);
        return new ImageStorageUnavailableException("Image storage is unavailable", cause);
    }
}
