package io.github.shanastasia06.productcatalogservice.product.api;

import com.jayway.jsonpath.JsonPath;
import io.github.shanastasia06.productcatalogservice.TestcontainersConfiguration;
import io.github.shanastasia06.productcatalogservice.product.domain.ImageContentType;
import io.github.shanastasia06.productcatalogservice.product.domain.ImageKey;
import io.github.shanastasia06.productcatalogservice.product.domain.ProductId;
import io.github.shanastasia06.productcatalogservice.product.exception.ImageStorageUnavailableException;
import io.github.shanastasia06.productcatalogservice.product.infrastructure.ProductDocument;
import io.github.shanastasia06.productcatalogservice.product.service.ImageStorage;
import io.github.shanastasia06.productcatalogservice.product.service.PresignedUpload;
import io.github.shanastasia06.productcatalogservice.product.service.StoredObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.net.URI;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ProductImageIntegrationTest {

    private static final String IMAGE_ID_PNG = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.png";

    @Autowired MockMvc mockMvc;
    @Autowired MongoTemplate mongoTemplate;
    @MockitoBean ImageStorage storage;

    @BeforeEach
    void setUp() {
        mongoTemplate.remove(new Query(), ProductDocument.class);

        when(storage.prepareUpload(any(), any(), anyLong(), any()))
                .thenReturn(new PresignedUpload(
                        URI.create("http://localhost:8333/product-images/x?sig=1"),
                        Map.of("content-type", "image/png"),
                        Instant.now().plusSeconds(300)));
        when(storage.inspect(any()))
                .thenReturn(Optional.of(new StoredObject(1000, "image/png", pngHeader())));
    }

    @Test
    void uploadUrl_asAdmin_returnsTicket() throws Exception {
        String productId = createProduct();

        mockMvc.perform(post("/api/v1/products/{id}/images/upload-url", productId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contentType\":\"image/png\",\"sizeBytes\":1000}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageId").value(matchesPattern(IMAGE_ID_PNG)))
                .andExpect(jsonPath("$.uploadUrl").value("http://localhost:8333/product-images/x?sig=1"))
                .andExpect(jsonPath("$.method").value("PUT"))
                .andExpect(jsonPath("$.headers['content-type']").value("image/png"));

        ArgumentCaptor<ImageKey> key = ArgumentCaptor.forClass(ImageKey.class);
        verify(storage).prepareUpload(key.capture(), eq(ImageContentType.PNG), eq(1000L), any());
        assertTrue(key.getValue().belongsTo(new ProductId(UUID.fromString(productId))));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"sizeBytes\":1000}",
            "{\"contentType\":\"image/png\",\"sizeBytes\":-5}",
            "{\"contentType\":\"image/gif\",\"sizeBytes\":1000}"})
    void uploadUrl_invalidBody_returns400AndNeverTouchesStorage(String body) throws Exception {
        String productId = createProduct();

        mockMvc.perform(post("/api/v1/products/{id}/images/upload-url", productId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(storage);
    }

    @Test
    void confirm_evictsCachedProductSoNewImageIsListed() throws Exception {
        String productId = createProduct();
        mockMvc.perform(post("/api/v1/products/{id}/activate", productId).with(admin()))
                .andExpect(status().isOk());

        // fills the cache, no images yet
        mockMvc.perform(get("/api/v1/products/{id}", productId).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.images").isEmpty());

        String imageId = requestImageId(productId);
        mockMvc.perform(post("/api/v1/products/{id}/images", productId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"imageId\":\"" + imageId + "\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/products/{id}", productId).with(admin()))
                .andExpect(jsonPath("$.images[0].imageId").value(imageId))
                .andExpect(jsonPath("$.images[0].url")
                        .value(org.hamcrest.Matchers.startsWith("http://localhost:8333/product-images/products/" + productId)));
    }

    @Test
    void confirm_twice_returns201ThenSameBodyWith200_andNeverDeletes() throws Exception {
        String productId = createProduct();
        String imageId = requestImageId(productId);

        String first = confirm(productId, imageId)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String second = confirm(productId, imageId)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertEquals(first, second);
        verify(storage, never()).delete(any());
    }

    @Test
    void confirm_nothingUploaded_returns409() throws Exception {
        String productId = createProduct();
        String imageId = requestImageId(productId);
        when(storage.inspect(any())).thenReturn(Optional.empty());

        confirm(productId, imageId)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IMAGE_NOT_UPLOADED"));

        verify(storage, never()).delete(any());
    }

    @Test
    void confirm_invalidContent_returns422AndDeletesFile() throws Exception {
        String productId = createProduct();
        String imageId = requestImageId(productId);
        when(storage.inspect(any()))
                .thenReturn(Optional.of(new StoredObject(1000, "image/png", new byte[12]))); // not png header

        confirm(productId, imageId)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INVALID_IMAGE"));

        verify(storage).delete(keyOf(productId, imageId));
    }

    @Test
    void delete_removesImage_thenSecondDeleteReturns404() throws Exception {
        String productId = createProduct();
        String imageId = requestImageId(productId);
        confirm(productId, imageId).andExpect(status().isCreated());

        mockMvc.perform(delete("/api/v1/products/{id}/images/{imageId}", productId, imageId).with(admin()))
                .andDo(print())
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/products/{id}", productId).with(admin()))
                .andExpect(jsonPath("$.images").isEmpty());
        verify(storage).delete(keyOf(productId, imageId));

        mockMvc.perform(delete("/api/v1/products/{id}/images/{imageId}", productId, imageId).with(admin()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("IMAGE_NOT_FOUND"));
    }

    @Test
    void confirm_storageDown_returns503WithoutInternalDetails() throws Exception {
        String productId = createProduct();
        String imageId = requestImageId(productId);
        when(storage.inspect(any())).thenThrow(
                new ImageStorageUnavailableException("secret internal detail", new RuntimeException("cause")));

        confirm(productId, imageId)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("STORAGE_UNAVAILABLE"))
                .andExpect(content().string(not(containsString("secret internal detail"))));
    }

    static Stream<Arguments> imageEndpoints() {
        String productId = UUID.randomUUID().toString();
        String imageId = UUID.randomUUID() + ".png";
        String base = "/api/v1/products/" + productId + "/images";
        return Stream.of(
                Arguments.of(HttpMethod.POST, base + "/upload-url", "{\"contentType\":\"image/png\",\"sizeBytes\":1000}"),
                Arguments.of(HttpMethod.POST, base, "{\"imageId\":\"" + imageId + "\"}"),
                Arguments.of(HttpMethod.DELETE, base + "/" + imageId, ""));
    }

    @ParameterizedTest
    @MethodSource("imageEndpoints")
    void imageEndpoints_anonymous_return401(HttpMethod method, String url, String body) throws Exception {
        mockMvc.perform(request(method, url).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(storage);
    }

    @ParameterizedTest
    @MethodSource("imageEndpoints")
    void imageEndpoints_userRole_return403(HttpMethod method, String url, String body) throws Exception {
        mockMvc.perform(request(method, url)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());

        verifyNoInteractions(storage);
    }

    private String requestImageId(String productId) throws Exception {
        String response = mockMvc.perform(post("/api/v1/products/{id}/images/upload-url", productId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contentType\":\"image/png\",\"sizeBytes\":1000}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.imageId");
    }

    private String createProduct() throws Exception {
        String categoryJson = mockMvc.perform(post("/api/v1/categories")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Audio\",\"slug\":\"audio-" + shortId().toLowerCase() + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String categoryId = JsonPath.read(categoryJson, "$.id");

        String productJson = mockMvc.perform(post("/api/v1/products")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sku":"IMG-%s","name":"Headphones",
                                 "price":{"amount":"10.00","currency":"USD"},
                                 "categoryId":"%s"}""".formatted(shortId(), categoryId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(productJson, "$.id");
    }

    private ResultActions confirm(String productId, String imageId) throws Exception {
        return mockMvc.perform(post("/api/v1/products/{id}/images", productId)
                .with(admin())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"imageId\":\"" + imageId + "\"}"));
    }

    private static ImageKey keyOf(String productId, String imageId) {
        return ImageKey.of(new ProductId(UUID.fromString(productId)), imageId);
    }

    private static String shortId() {
        return UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private static byte[] pngHeader() {
        byte[] header = new byte[12];   // signature + zero padding
        byte[] signature = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        System.arraycopy(signature, 0, header, 0, signature.length);
        return header;
    }

    private static RequestPostProcessor admin() {
        return jwt()
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }
}
