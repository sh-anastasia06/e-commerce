package io.github.shanastasia06.productcatalogservice.product.service;

import io.github.shanastasia06.productcatalogservice.TestcontainersConfiguration;
import io.github.shanastasia06.productcatalogservice.category.domain.CategoryId;
import io.github.shanastasia06.productcatalogservice.common.exception.ConcurrentUpdateException;
import io.github.shanastasia06.productcatalogservice.product.domain.Product;
import io.github.shanastasia06.productcatalogservice.product.domain.ProductRepository;
import io.github.shanastasia06.productcatalogservice.product.domain.Sku;
import io.github.shanastasia06.productcatalogservice.product.infrastructure.OutboxDocument;
import io.github.shanastasia06.productcatalogservice.product.infrastructure.ProductDocument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;
import static org.assertj.core.api.AssertionsForInterfaceTypes.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ProductServiceOutboxIntegrationTest {
    @Autowired ProductService productService;
    @Autowired MongoTemplate mongoTemplate;

    @MockitoSpyBean ProductEventOutbox outbox;
    @MockitoSpyBean ProductRepository productRepository;
    @MockitoBean CategoryExistenceChecker categoryExistenceChecker;

    private final UUID categoryId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        mongoTemplate.remove(new Query(), OutboxDocument.class);
        mongoTemplate.remove(new Query(), ProductDocument.class);
        when(categoryExistenceChecker.exists(new CategoryId(categoryId))).thenReturn(true);
    }

    @Test
    void createStoresProductAndOutboxRow() {
        Product created = productService.create(command("SKU-100", "Name"));

        assertThat(productRepository.findById(created.getId())).isPresent();
        assertThat(rows()).singleElement().satisfies(row -> {
            assertThat(row.getKey()).isEqualTo(created.getId().value().toString());
            assertThat(row.getPayload()).isNotNull();
        });
    }

    @Test
    void outboxFailureRollsBackProduct() {
        doThrow(new IllegalStateException("boom")).when(outbox).recordChanged(any(), any());

        assertThatThrownBy(() -> productService.create(command("SKU-200", "Name")))
                .isInstanceOf(IllegalStateException.class);

        assertThat(productRepository.existsBySku(new Sku("SKU-200"))).isFalse();
        assertThat(rows()).isEmpty();
    }

    @Test
    void staleUpdateAddsNoOutboxRow() {
        Product created = productService.create(command("SKU-300", "Name"));
        UUID id = created.getId().value();
        Product stale = productRepository.findById(created.getId()).orElseThrow();

        productService.update(id, command("SKU-300", "First change"));
        assertThat(rows()).hasSize(2);

        // make the next update read the old version, as a concurrent request would
        doReturn(Optional.of(stale)).when(productRepository).findById(created.getId());

        assertThatThrownBy(() -> productService.update(id, command("SKU-300", "Second change")))
                .isInstanceOf(ConcurrentUpdateException.class);

        assertThat(rows()).hasSize(2);
    }

    @Test
    void deleteStoresTombstone() {
        Product created = productService.create(command("SKU-400", "Name"));

        productService.delete(created.getId().value());

        // ObjectIds from one JVM grow, so sorting by id gives insertion order
        var all = mongoTemplate.find(new Query().with(Sort.by("id")), OutboxDocument.class);
        assertThat(all).hasSize(2);
        assertThat(all.getLast().getKey()).isEqualTo(created.getId().value().toString());
        assertThat(all.getLast().getPayload()).isNull();
    }

    private List<OutboxDocument> rows() {
        return mongoTemplate.findAll(OutboxDocument.class);
    }

    private ProductCommand command(String sku, String name) {
        return new ProductCommand(sku, name, "Desc",
                new BigDecimal("19.90"), "USD", categoryId, Map.of());
    }
}
