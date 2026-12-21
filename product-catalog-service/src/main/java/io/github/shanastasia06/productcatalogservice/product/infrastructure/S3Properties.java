package io.github.shanastasia06.productcatalogservice.product.infrastructure;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "catalog.s3")
@Validated
record S3Properties(
        @NotBlank String endpoint, // app, to upload, delete, etc.; used by S3Client
        @NotBlank String publicEndpoint, // user's browser, to open an image link; used by S3Presigner
        @NotBlank String region,
        @NotBlank String accessKey,
        @NotBlank String secretKey,
        @NotBlank String bucket) { }
