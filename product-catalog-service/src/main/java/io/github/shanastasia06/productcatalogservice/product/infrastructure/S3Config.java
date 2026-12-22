package io.github.shanastasia06.productcatalogservice.product.infrastructure;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URI;
import java.time.Duration;

@Configuration
class S3Config {
    /**
     * Sends the requests: upload, download, delete, check a bucket
     * Calls are synchronous
     */
    @Bean
    S3Client s3Client(S3Properties properties) {
        return createClient(properties);
    }

    /**
     * Creates temporary links
     * Uses publicEndpoint
     */
    @Bean
    S3Presigner s3Presigner(S3Properties properties) {
        return createPresigner(properties);
    }

    static S3Client createClient(S3Properties properties) {
        return S3Client.builder()
                .credentialsProvider(credentials(properties))
                .region(Region.of(properties.region()))
                .endpointOverride(URI.create(properties.endpoint())) // replace AWS address with our
                .serviceConfiguration(pathStyle()) // changes default url into path-style
                .overrideConfiguration(c -> c
                        .apiCallTimeout(Duration.ofSeconds(10))
                        .apiCallAttemptTimeout(Duration.ofSeconds(5)))
                .build();
    }

    static S3Presigner createPresigner(S3Properties properties) {
        return S3Presigner.builder()
                .credentialsProvider(credentials(properties))
                .region(Region.of(properties.region()))
                .endpointOverride(URI.create(properties.publicEndpoint()))
                .serviceConfiguration(pathStyle())
                .build();
    }


    private static StaticCredentialsProvider credentials(S3Properties properties) {
        return StaticCredentialsProvider.create(
                AwsBasicCredentials.create(properties.accessKey(), properties.secretKey())
        );
    }

    private static S3Configuration pathStyle() {
        return S3Configuration.builder()
                .pathStyleAccessEnabled(true)
                .build();
    }
}
