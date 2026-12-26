package io.github.shanastasia06.productcatalogservice.product.api;

import io.github.shanastasia06.productcatalogservice.product.domain.ProductImage;
import io.github.shanastasia06.productcatalogservice.product.service.ImageUploadTicket;
import io.github.shanastasia06.productcatalogservice.product.service.PresignedUpload;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class ImageApiMapper {
    
    private final String publicBaseUrl;
    
    public ImageApiMapper(@Value("${catalog.images.public-base-url}") String publicBaseUrl) {
        if (publicBaseUrl == null || publicBaseUrl.isBlank()) {
            throw new IllegalArgumentException("catalog.images.public-base-url cannot be blank");
        }
        this.publicBaseUrl = stripTrailingSlashes(publicBaseUrl.strip());
    }

    public ImageResponse toResponse(ProductImage image) {
        return new ImageResponse(
                image.key().imageId(),
                publicBaseUrl + "/" + image.key().value(),
                image.contentType().mimeType(),
                image.sizeBytes()
        );
    }

    public ImageUploadResponse toUploadResponse(ImageUploadTicket ticket) {
        PresignedUpload upload = ticket.upload();
        return new ImageUploadResponse(
                ticket.imageId(),
                upload.url().toString(),
                "PUT",
                upload.requiredHeaders(),
                upload.expiresAt()
        );
    }

    private static String stripTrailingSlashes(String url) {
        String result = url;
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }
}
