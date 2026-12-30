package io.github.shanastasia06.productcatalogservice.product.infrastructure;

import io.github.shanastasia06.productcatalogservice.TestcontainersConfiguration;
import io.github.shanastasia06.productcatalogservice.category.domain.CategoryId;
import io.github.shanastasia06.productcatalogservice.common.configuration.MongoConfiguration;
import io.github.shanastasia06.productcatalogservice.product.domain.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.data.mongodb.test.autoconfigure.DataMongoTest;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.MongoTransactionManager;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Currency;
import java.util.UUID;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.AssertionsForInterfaceTypes.assertThat;

@DataMongoTest
@Import({
        TestcontainersConfiguration.class,
        MongoConfiguration.class,
        MongoProductRepository.class,
        MongoProductEventOutbox.class,
        ProductMapperImpl.class
})
@ImportAutoConfiguration(JacksonAutoConfiguration.class)
class MongoProductEventOutboxTest {
    private static final Instant NOW = Instant.parse("2026-12-29T10:00:00Z");

    @Autowired MongoProductEventOutbox outbox;
    @Autowired MongoProductRepository repository;
    @Autowired MongoTemplate mongoTemplate;
    @Autowired MongoTransactionManager transactionManager;
    @Autowired JsonMapper jsonMapper;

    @BeforeEach
    void cleanCollections() {
        mongoTemplate.remove(new Query(), OutboxDocument.class);
        mongoTemplate.remove(new Query(), ProductDocument.class);
    }

    @Test
    void recordChangedStoresPendingEntry() {
        var saved = repository.save(newProduct());

        outbox.recordChanged(saved, NOW);

        var entry = singleEntry();
        assertThat(entry.getTopic()).isEqualTo("product-changed");
        assertThat(entry.getKey()).isEqualTo(saved.getId().value().toString());
        assertThat(entry.getCreatedAt()).isEqualTo(NOW);
        assertThat(entry.getPublishedAt()).isNull();

        var json = jsonMapper.readTree(entry.getPayload());
        assertThat(json.get("schemaVersion").asInt()).isEqualTo(1);
        assertThat(UUID.fromString(json.get("eventId").asString())).isNotNull();
        assertThat(json.get("occurredAt").asString()).isEqualTo(NOW.toString());
        assertThat(json.get("productId").asString()).isEqualTo(saved.getId().value().toString());
        assertThat(json.get("sku").asString()).isEqualTo(saved.getSku().value());
        assertThat(json.get("name").asString()).isEqualTo(saved.getName().value());
        assertThat(json.get("price").get("amount").isString()).isTrue();
        assertThat(json.get("price").get("amount").asString()).isEqualTo(saved.getPrice().amount().toString());
        assertThat(json.get("price").get("currency").asString()).isEqualTo("USD");
        assertThat(json.get("categoryId").asString()).isEqualTo(saved.getCategoryId().value().toString());
        assertThat(json.get("status").asString()).isEqualTo(saved.getStatus().name());
        assertThat(json.get("version").asLong()).isEqualTo(saved.getVersion().longValue());
    }

    @Test
    void recordDeletedStoresTombstone() {
        var id = newProduct().getId();

        outbox.recordDeleted(id, NOW);

        var entry = singleEntry();
        assertThat(entry.getTopic()).isEqualTo("product-changed");
        assertThat(entry.getKey()).isEqualTo(id.value().toString());
        assertThat(entry.getPayload()).isNull();
        assertThat(entry.getPublishedAt()).isNull();
    }

    @Test
    void rollbackLeavesNoEntry() {
        var saved = repository.save(newProduct());
        var tx = new TransactionTemplate(transactionManager);

        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            outbox.recordChanged(saved, NOW);
            throw new IllegalStateException("boom");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(mongoTemplate.findAll(OutboxDocument.class)).isEmpty();
    }

    @Test
    void payloadFieldsMatchTheContractDocument() throws IOException {
        var markdown = Files.readString(Path.of("..", "docs", "events", "product-changed.md"));
        var matcher = Pattern.compile("```json\\s*(.*?)```", Pattern.DOTALL).matcher(markdown);
        assertThat(matcher.find()).as("JSON example in the contract").isTrue();
        var example = jsonMapper.readTree(matcher.group(1));

        outbox.recordChanged(repository.save(newProduct()), NOW);
        var actual = jsonMapper.readTree(singleEntry().getPayload());

        assertThat(actual.propertyNames())
                .containsExactlyInAnyOrderElementsOf(example.propertyNames());
        assertThat(actual.get("price").propertyNames())
                .containsExactlyInAnyOrderElementsOf(example.get("price").propertyNames());
    }

    private OutboxDocument singleEntry() {
        var entries = mongoTemplate.findAll(OutboxDocument.class);
        assertThat(entries).hasSize(1);
        return entries.getFirst();
    }

    private Product newProduct() {
        return Product.create(
                new Sku("SKU-123"),
                new ProductName("Test product"),
                "Test product description",
                new Money(new BigDecimal(100), Currency.getInstance("USD")),
                CategoryId.generate(),
                Attributes.empty(),
                NOW
        );
    }
}