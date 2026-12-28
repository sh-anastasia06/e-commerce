package io.github.shanastasia06.productcatalogservice.product.service;

import io.github.shanastasia06.productcatalogservice.category.domain.CategoryId;
import io.github.shanastasia06.productcatalogservice.common.exception.ConcurrentUpdateException;
import io.github.shanastasia06.productcatalogservice.common.exception.DomainValidationException;
import io.github.shanastasia06.productcatalogservice.product.domain.*;
import io.github.shanastasia06.productcatalogservice.product.exception.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductImageServiceTest {

    private static final Duration TTL = Duration.ofMinutes(5);
    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private static final byte[] PNG_HEADER = HexFormat.of().parseHex("89504E470D0A1A0A0000000D");
    private static final byte[] JPEG_HEADER = HexFormat.of().parseHex("FFD8FFE000104A4649460001");


    @Mock ProductRepository repository;
    @Mock ImageStorage storage;
    @Mock ProductCache cache;

    private ProductImageService service;

    @BeforeEach
    void setUp() {
        service = new ProductImageService(repository, storage, cache,
                Clock.fixed(NOW, ZoneOffset.UTC), TTL);
    }

    @Test
    void requestUpload_returnsTicketAndAsksStorageForUploadOfThisProduct() {
        Product product = product(ProductStatus.DRAFT);
        PresignedUpload upload = new PresignedUpload(
                URI.create("http://localhost:8333/x"), Map.of("content-type", "image/png"), NOW.plusSeconds(300));
        when(repository.findById(product.getId())).thenReturn(Optional.of(product));
        when(storage.prepareUpload(any(), eq(ImageContentType.PNG), eq(1000L), eq(TTL))).thenReturn(upload);

        ImageUploadTicket ticket = service.requestUpload(
                product.getId().value(), "image/png", 1000);

        ArgumentCaptor<ImageKey> key = ArgumentCaptor.forClass(ImageKey.class);
        verify(storage).prepareUpload(key.capture(), eq(ImageContentType.PNG), eq(1000L), eq(TTL));
        assertTrue(key.getValue().belongsTo(product.getId()));
        assertEquals(key.getValue().imageId(), ticket.imageId());
        assertSame(upload, ticket.upload());
        verify(repository, never()).save(any());
        verifyNoInteractions(cache);
    }

    @Test
    void requestUpload_productNotFound() {
        ProductId id = ProductId.generate();
        when(repository.findById(id)).thenReturn(Optional.empty());

        assertThrows(ProductNotFoundException.class,
                () -> service.requestUpload(id.value(), "image/png", 1000));
        verifyNoInteractions(storage);
    }

    @Test
    void requestUpload_archivedProduct() {
        Product product = product(ProductStatus.ARCHIVED);
        when(repository.findById(product.getId())).thenReturn(Optional.of(product));

        assertThrows(InvalidProductStateException.class,
                () -> service.requestUpload(product.getId().value(), "image/png", 1000));
        verifyNoInteractions(storage);
    }

    @Test
    void requestUpload_productWithTenImages() {
        Product product = product(ProductStatus.DRAFT);
        for (int i = 0; i < Product.MAX_IMAGES; i++) {
            product.addImage(new ProductImage(
                    ImageKey.generate(product.getId(), ImageContentType.JPEG), ImageContentType.JPEG, 100), NOW);
        }
        when(repository.findById(product.getId())).thenReturn(Optional.of(product));

        assertThrows(ImageLimitExceededException.class,
                () -> service.requestUpload(product.getId().value(), "image/png", 1000));
        verifyNoInteractions(storage);
    }

    @Test
    void requestUpload_unsupportedContentType() {
        Product product = product(ProductStatus.DRAFT);
        when(repository.findById(product.getId())).thenReturn(Optional.of(product));

        assertThrows(DomainValidationException.class,
                () -> service.requestUpload(product.getId().value(), "image/gif", 1000));
        verifyNoInteractions(storage);
    }

    @ParameterizedTest
    @ValueSource(longs = {0, ProductImage.MAX_SIZE_BYTES + 1})
    void requestUpload_invalidSize(long size) {
        Product product = product(ProductStatus.DRAFT);
        when(repository.findById(product.getId())).thenReturn(Optional.of(product));

        assertThrows(DomainValidationException.class,
                () -> service.requestUpload(product.getId().value(), "image/png", size));
        verifyNoInteractions(storage);
    }

    @Test
    void confirmUpload_happyPath_savesImageWithStoredSizeAndTypeThenEvicts() {
        Product product = product(ProductStatus.DRAFT);
        ImageKey key = newKey(product);
        givenProduct(product);
        when(storage.inspect(key)).thenReturn(Optional.of(new StoredObject(2048, "image/png", PNG_HEADER)));

        ConfirmResult result = service.confirmUpload(product.getId().value(), key.imageId());

        assertTrue(result.created());
        ArgumentCaptor<Product> saved = ArgumentCaptor.forClass(Product.class);
        InOrder order = inOrder(repository, cache);
        order.verify(repository).save(saved.capture());
        order.verify(cache).evict(product.getId());
        ProductImage image = saved.getValue().getImages().get(0);
        assertEquals(key, image.key());
        assertEquals(2048, image.sizeBytes());
        assertEquals(ImageContentType.PNG, image.contentType());
        assertEquals(image, result.image());
        verify(storage, never()).delete(any());
    }

    @Test
    void confirmUpload_repeat_returnsExistingWithoutStorageOrSave() {
        Product product = product(ProductStatus.DRAFT);
        ProductImage existing = new ProductImage(newKey(product), ImageContentType.PNG, 2048);
        product.addImage(existing, NOW);
        givenProduct(product);

        ConfirmResult result = service.confirmUpload(product.getId().value(), existing.key().imageId());

        assertFalse(result.created());
        assertEquals(existing, result.image());
        verifyNoInteractions(storage);
        verify(repository, never()).save(any());
    }

    @Test
    void confirmUpload_nothingUploaded_throwsAndChangesNothing() {
        Product product = product(ProductStatus.DRAFT);
        ImageKey key = newKey(product);
        givenProduct(product);
        when(storage.inspect(key)).thenReturn(Optional.empty());

        assertThrows(ImageNotUploadedException.class,
                () -> service.confirmUpload(product.getId().value(), key.imageId()));

        verify(repository, never()).save(any());
        verify(storage, never()).delete(any());
        verifyNoInteractions(cache);
    }

    @ParameterizedTest
    @MethodSource("invalidStoredObjects")
    void confirmUpload_invalidStoredObject_deletesFileAndThrows(StoredObject stored) {
        Product product = product(ProductStatus.DRAFT);
        ImageKey key = newKey(product);
        givenProduct(product);
        when(storage.inspect(key)).thenReturn(Optional.of(stored));

        assertThrows(InvalidImageException.class,
                () -> service.confirmUpload(product.getId().value(), key.imageId()));

        verify(storage, times(1)).delete(key);
        verify(repository, never()).save(any());
        verifyNoInteractions(cache);
    }

    @Test
    void confirmUpload_failedDelete_stillThrowsInvalidImage() {
        Product product = product(ProductStatus.DRAFT);
        ImageKey key = newKey(product);
        givenProduct(product);
        when(storage.inspect(key)).thenReturn(Optional.of(new StoredObject(2048, "text/plain", PNG_HEADER)));
        doThrow(new ImageStorageUnavailableException("down", new RuntimeException()))
                .when(storage).delete(key);

        assertThrows(InvalidImageException.class,
                () -> service.confirmUpload(product.getId().value(), key.imageId()));
    }

    @Test
    void confirmUpload_concurrentUpdate_propagatesAndKeepsFile() {
        Product product = product(ProductStatus.DRAFT);
        ImageKey key = newKey(product);
        givenProduct(product);
        when(storage.inspect(key)).thenReturn(Optional.of(new StoredObject(2048, "image/png", PNG_HEADER)));
        when(repository.save(any())).thenThrow(ConcurrentUpdateException.class);

        assertThrows(ConcurrentUpdateException.class,
                () -> service.confirmUpload(product.getId().value(), key.imageId()));

        verify(storage, never()).delete(any());
        verifyNoInteractions(cache);
    }

    @Test
    void confirmUpload_archivedProduct_failsBeforeStorage() {
        Product product = product(ProductStatus.ARCHIVED);
        givenProduct(product);

        assertThrows(InvalidProductStateException.class,
                () -> service.confirmUpload(product.getId().value(), newKey(product).imageId()));

        verifyNoInteractions(storage);
    }

    @Test
    void confirmUpload_fullProduct_failsBeforeStorage() {
        Product product = product(ProductStatus.DRAFT);
        for (int i = 0; i < Product.MAX_IMAGES; i++) {
            product.addImage(new ProductImage(newKey(product), ImageContentType.PNG, 100), NOW);
        }
        givenProduct(product);

        assertThrows(ImageLimitExceededException.class,
                () -> service.confirmUpload(product.getId().value(), newKey(product).imageId()));

        verifyNoInteractions(storage);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "x", "../x.png", "123e4567-e89b-12d3-a456-426614174000.gif"})
    void confirmUpload_malformedImageId_failsBeforeAnyCall(String imageId) {
        assertThrows(DomainValidationException.class,
                () -> service.confirmUpload(ProductId.generate().value(), imageId));

        verifyNoInteractions(storage, repository);
    }

    @Test
    void removeImage_happyPath_savesThenEvictsThenDeletes() {
        Product product = product(ProductStatus.DRAFT);
        ImageKey key = newKey(product);
        product.addImage(new ProductImage(key, ImageContentType.PNG, 2048), NOW);
        givenProduct(product);

        service.removeImage(product.getId().value(), key.imageId());

        InOrder order = inOrder(repository, cache, storage);
        order.verify(repository).save(product);
        order.verify(cache).evict(product.getId());
        order.verify(storage).delete(key);
        assertTrue(product.getImages().isEmpty());
    }

    @Test
    void removeImage_storageDeleteFails_doesNotThrowAndStillSavedAndEvicted() {
        Product product = product(ProductStatus.DRAFT);
        ImageKey key = newKey(product);
        product.addImage(new ProductImage(key, ImageContentType.PNG, 2048), NOW);
        givenProduct(product);
        doThrow(new ImageStorageUnavailableException("down", new RuntimeException()))
                .when(storage).delete(key);

        assertDoesNotThrow(() -> service.removeImage(product.getId().value(), key.imageId()));

        verify(repository).save(product);
        verify(cache).evict(product.getId());
    }

    @Test
    void removeImage_productDoesNotHaveImage_throwsAndTouchesNothing() {
        Product product = product(ProductStatus.DRAFT);
        givenProduct(product);

        assertThrows(ProductImageNotFoundException.class,
                () -> service.removeImage(product.getId().value(), newKey(product).imageId()));

        verify(repository, never()).save(any());
        verifyNoInteractions(storage, cache);
    }

    @Test
    void removeImage_concurrentUpdate_propagatesAndKeepsFile() {
        Product product = product(ProductStatus.DRAFT);
        ImageKey key = newKey(product);
        product.addImage(new ProductImage(key, ImageContentType.PNG, 2048), NOW);
        givenProduct(product);
        when(repository.save(any())).thenThrow(ConcurrentUpdateException.class);

        assertThrows(ConcurrentUpdateException.class,
                () -> service.removeImage(product.getId().value(), key.imageId()));

        verifyNoInteractions(storage, cache);
    }

    @Test
    void removeImage_archivedProduct_throwsAndTouchesNothing() {
        Product product = product(ProductStatus.ARCHIVED);
        givenProduct(product);

        assertThrows(InvalidProductStateException.class,
                () -> service.removeImage(product.getId().value(), newKey(product).imageId()));

        verify(repository, never()).save(any());
        verifyNoInteractions(storage, cache);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "x", "../x.png", "123e4567-e89b-12d3-a456-426614174000.gif"})
    void removeImage_malformedImageId_failsBeforeAnyCall(String imageId) {
        assertThrows(DomainValidationException.class,
                () -> service.removeImage(ProductId.generate().value(), imageId));

        verifyNoInteractions(storage, repository);
    }

    private static Product product(ProductStatus status) {
        return Product.restore(ProductId.generate(), mock(Sku.class), mock(ProductName.class), null,
                mock(Money.class), mock(CategoryId.class), mock(Attributes.class),
                List.of(), status, NOW, NOW, 0L);
    }

    private static ImageKey newKey(Product product) {
        return ImageKey.generate(product.getId(), ImageContentType.PNG);
    }

    private void givenProduct(Product product) {
        when(repository.findById(product.getId())).thenReturn(Optional.of(product));
    }

    private static Stream<StoredObject> invalidStoredObjects() {
        return Stream.of(
                new StoredObject(2048, "text/plain", PNG_HEADER),
                new StoredObject(2048, "image/png", JPEG_HEADER),
                new StoredObject(ProductImage.MAX_SIZE_BYTES + 1, "image/png", PNG_HEADER)
        );
    }

    private static Product productWithImage(ImageKey key) {
        Product product = product(ProductStatus.DRAFT);
        product.addImage(new ProductImage(key, ImageContentType.PNG, 2048), NOW);
        return product;
    }
}