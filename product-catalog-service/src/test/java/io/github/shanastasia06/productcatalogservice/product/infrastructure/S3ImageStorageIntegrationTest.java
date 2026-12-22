package io.github.shanastasia06.productcatalogservice.product.infrastructure;

import io.github.shanastasia06.productcatalogservice.product.domain.ImageContentType;
import io.github.shanastasia06.productcatalogservice.product.domain.ImageKey;
import io.github.shanastasia06.productcatalogservice.product.domain.ProductId;
import io.github.shanastasia06.productcatalogservice.product.exception.ImageStorageUnavailableException;
import io.github.shanastasia06.productcatalogservice.product.service.PresignedUpload;
import io.github.shanastasia06.productcatalogservice.product.service.StoredObject;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.S3Client;

import java.net.ServerSocket;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.AssertionsForClassTypes.*;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class S3ImageStorageIntegrationTest {
    private static final String IMAGE_TAG = "4.58"; // same tag as in docker-compose
    private static final String ACCESS_KEY = "test-access-key";
    private static final String SECRET_KEY = "test-secret-key";
    private static final String BUCKET = "product-images";

    private static GenericContainer<?> seaweed;
    private static S3Client client;
    private static S3ImageStorage storage;

    private final HttpClient http = HttpClient.newHttpClient();

    @BeforeAll
    static void startSeaweed() throws InterruptedException {
        seaweed = new GenericContainer<>("chrislusf/seaweedfs:" + IMAGE_TAG)
                .withCommand("server", "-s3", "-dir=/data")
                .withEnv("AWS_ACCESS_KEY_ID", ACCESS_KEY)
                .withEnv("AWS_SECRET_ACCESS_KEY", SECRET_KEY)
                .withExposedPorts(8333);
        seaweed.start();

        String endpoint = "http://" + seaweed.getHost() + ":" + seaweed.getMappedPort(8333);
        S3Properties properties = propertiesFor(endpoint);
        client = S3Config.createClient(properties);
        storage = new S3ImageStorage(client, S3Config.createPresigner(properties), properties);

        // the server needs a few seconds: retry instead of trusting a port wait
        long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        while (true) {
            try {
                client.createBucket(b -> b.bucket(BUCKET));
                break;
            } catch (SdkException e) {
                if (System.nanoTime() > deadline) {
                    throw e;
                }
                Thread.sleep(500);
            }
        }
    }

    @AfterAll
    static void stopSeaweed() {
        if (client != null) {
            client.close();
        }
        if (seaweed != null) {
            seaweed.stop();
        }
    }

    @Test
    void validUpload_isStoredAndInspectable() throws Exception {
        ImageKey key = newKey();
        byte[] png = pngBytes(20);
        PresignedUpload upload = storage.prepareUpload(key, ImageContentType.PNG, png.length, Duration.ofMinutes(5));

        int status = put(upload, Map.of(), png);

        assertThat(status).isEqualTo(200);
        StoredObject stored = storage.inspect(key).orElseThrow();
        assertThat(stored.sizeBytes()).isEqualTo(20);
        assertThat(stored.contentType()).isEqualTo("image/png");
        assertThat(stored.header()).isEqualTo(Arrays.copyOf(png, 12));
        assertThat(ImageContentType.PNG.matches(stored.header())).isTrue();
    }

    @Test
    void upload_withDifferentContentType_isRejected() throws Exception {
        ImageKey key = newKey();
        byte[] png = pngBytes(20);
        PresignedUpload upload = storage.prepareUpload(key, ImageContentType.PNG, png.length, Duration.ofMinutes(5));

        int status = put(upload, Map.of("content-type", "image/jpeg"), png);

        assertThat(status).isEqualTo(403);
        assertThat(storage.inspect(key)).isEmpty();
    }

    @Test
    void upload_withDifferentLength_isRejected() throws Exception {
        ImageKey key = newKey();
        PresignedUpload upload = storage.prepareUpload(key, ImageContentType.PNG, 20, Duration.ofMinutes(5));

        int status = put(upload, Map.of(), pngBytes(21));

        assertThat(status).isIn(400, 403);
        assertThat(storage.inspect(key)).isEmpty();
    }

    @Test
    void upload_afterExpiry_isRejected() throws Exception {
        ImageKey key = newKey();
        byte[] png = pngBytes(20);
        PresignedUpload upload = storage.prepareUpload(key, ImageContentType.PNG, png.length, Duration.ofSeconds(1));

        Thread.sleep(2100);
        int status = put(upload, Map.of(), png);

        assertThat(status).isEqualTo(403);
        assertThat(storage.inspect(key)).isEmpty();
    }

    @Test
    void inspect_ofMissingKey_returnsEmpty() {
        assertThat(storage.inspect(newKey())).isEmpty();
    }

    @Test
    void delete_removesObject_andMissingKeyDoesNotThrow() throws Exception {
        ImageKey key = newKey();
        byte[] png = pngBytes(20);
        PresignedUpload upload = storage.prepareUpload(key, ImageContentType.PNG, png.length, Duration.ofMinutes(5));
        assertThat(put(upload, Map.of(), png)).isEqualTo(200);

        storage.delete(key);

        assertThat(storage.inspect(key)).isEmpty();
        assertThatCode(() -> storage.delete(key)).doesNotThrowAnyException();
    }

    @Test
    void unreachableStorage_inspectThrows_butPrepareUploadStillWorks() throws Exception {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }
        S3Properties dead = propertiesFor("http://localhost:" + closedPort);
        try (S3Client deadClient = S3Config.createClient(dead)) {
            S3ImageStorage deadStorage = new S3ImageStorage(deadClient, S3Config.createPresigner(dead), dead);
            ImageKey key = newKey();

            assertTimeoutPreemptively(Duration.ofSeconds(15), () ->
                    assertThatThrownBy(() -> deadStorage.inspect(key))
                            .isInstanceOf(ImageStorageUnavailableException.class));

            assertThatCode(() -> deadStorage.prepareUpload(key, ImageContentType.PNG, 20, Duration.ofMinutes(5)))
                    .doesNotThrowAnyException();
        }
    }

    private int put(PresignedUpload upload, Map<String, String> overrides, byte[] body) throws Exception {
        Map<String, String> headers = new LinkedHashMap<>(upload.requiredHeaders());
        headers.putAll(overrides);

        HttpRequest.Builder request = HttpRequest.newBuilder(upload.url())
                .PUT(HttpRequest.BodyPublishers.ofByteArray(body));
        headers.forEach((name, value) -> {
            // the HTTP client sets host and content-length itself, from the real body
            if (!"host".equalsIgnoreCase(name) && !"content-length".equalsIgnoreCase(name)) {
                request.header(name, value);
            }
        });
        return http.send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    private static ImageKey newKey() {
        return ImageKey.generate(ProductId.generate(), ImageContentType.PNG);
    }

    private static byte[] pngBytes(int length) {
        byte[] bytes = new byte[length]; // the rest stays as zero padding
        byte[] signature = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        System.arraycopy(signature, 0, bytes, 0, signature.length);
        return bytes;
    }


    private static S3Properties propertiesFor(String endpoint) {
        return new S3Properties(endpoint, endpoint, "us-east-1", ACCESS_KEY, SECRET_KEY, BUCKET);
    }
}