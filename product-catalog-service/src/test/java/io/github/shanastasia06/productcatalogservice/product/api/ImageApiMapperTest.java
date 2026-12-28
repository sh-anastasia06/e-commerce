package io.github.shanastasia06.productcatalogservice.product.api;

import io.github.shanastasia06.productcatalogservice.product.domain.ImageContentType;
import io.github.shanastasia06.productcatalogservice.product.domain.ImageKey;
import io.github.shanastasia06.productcatalogservice.product.domain.ProductId;
import io.github.shanastasia06.productcatalogservice.product.domain.ProductImage;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class ImageApiMapperTest {
    @ParameterizedTest
    @ValueSource(strings = {
            "http://localhost:8333/product-images",
            "http://localhost:8333/product-images/",
            "http://localhost:8333/product-images//"})
    void buildsUrlWithoutDoubleSlash(String baseUrl) {
        ProductImage image = new ProductImage(
                ImageKey.generate(ProductId.generate(), ImageContentType.PNG), ImageContentType.PNG, 2048);

        ImageResponse response = new ImageApiMapper(baseUrl).toResponse(image);

        assertEquals("http://localhost:8333/product-images/" + image.key().value(), response.url());
        assertEquals(image.key().imageId(), response.imageId());
        assertEquals("image/png", response.contentType());
        assertEquals(2048, response.sizeBytes());
    }
}